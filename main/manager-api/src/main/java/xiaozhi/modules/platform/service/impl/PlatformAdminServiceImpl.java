package xiaozhi.modules.platform.service.impl;

import static xiaozhi.modules.platform.entity.PlatformAdminEntity.ACTIVE;
import static xiaozhi.modules.platform.entity.PlatformAdminEntity.SUSPENDED;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Lazy;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.utils.UsernameUtils;
import xiaozhi.modules.platform.dao.PlatformAdminDao;
import xiaozhi.modules.platform.entity.PlatformAdminEntity;
import xiaozhi.modules.platform.service.PlatformAdminService;
import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.platform.vo.PlatformAdminVO;
import xiaozhi.modules.security.password.PasswordUtils;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.sys.dao.SysUserDao;
import xiaozhi.modules.sys.entity.SysUserEntity;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.modules.auth.vo.TenantScopeVO;

@Service
public class PlatformAdminServiceImpl implements PlatformAdminService {
    private static final Pattern STRONG_PASSWORD = Pattern.compile("^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z]).+$");

    private final PlatformAdminDao adminDao;
    private final SysUserDao userDao;
    private final PlatformAuditService auditService;
    private final TenantScopeService tenantScopeService;

    public PlatformAdminServiceImpl(PlatformAdminDao adminDao, SysUserDao userDao,
            PlatformAuditService auditService, @Lazy TenantScopeService tenantScopeService) {
        this.adminDao = adminDao;
        this.userDao = userDao;
        this.auditService = auditService;
        this.tenantScopeService = tenantScopeService;
    }

    @Override
    public boolean isActive(long userId) {
        PlatformAdminEntity admin = adminDao.selectOne(new LambdaQueryWrapper<PlatformAdminEntity>()
                .eq(PlatformAdminEntity::getUserId, userId)
                .eq(PlatformAdminEntity::getStatus, ACTIVE));
        if (admin == null) {
            return false;
        }
        SysUserEntity user = userDao.selectById(userId);
        return user != null && Integer.valueOf(1).equals(user.getStatus());
    }

    @Override
    public void requirePlatformAdmin() {
        Long userId = SecurityUser.getUserId();
        if (userId == null || !isActive(userId)) {
            throw new RenException(ErrorCode.PLATFORM_ADMIN_REQUIRED);
        }
    }

    @Override
    public List<PlatformAdminVO> listAdmins() {
        requirePlatformAdmin();
        return adminDao.selectList(new LambdaQueryWrapper<PlatformAdminEntity>()
                .orderByDesc(PlatformAdminEntity::getStatus)
                .orderByAsc(PlatformAdminEntity::getGrantedAt))
                .stream().map(admin -> toVO(admin, userDao.selectById(admin.getUserId()))).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PlatformAdminVO grant(String username) {
        requirePlatformAdmin();
        String normalizedUsername = UsernameUtils.normalize(username);
        SysUserEntity user = userDao.selectOne(new LambdaQueryWrapper<SysUserEntity>()
                .apply("LOWER(username) = {0}", normalizedUsername));
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new RenException(ErrorCode.RESOURCE_NOT_FOUND, "平台管理员目标账号不存在或已停用");
        }
        PlatformAdminEntity admin = adminDao.selectOne(new LambdaQueryWrapper<PlatformAdminEntity>()
                .eq(PlatformAdminEntity::getUserId, user.getId()));
        Date now = new Date();
        if (admin == null) {
            admin = new PlatformAdminEntity();
            admin.setUserId(user.getId());
            admin.setStatus(ACTIVE);
            admin.setGrantedBy(SecurityUser.getUserId());
            admin.setGrantedAt(now);
            admin.setUpdatedAt(now);
            adminDao.insert(admin);
        } else {
            admin.setStatus(ACTIVE);
            admin.setGrantedBy(SecurityUser.getUserId());
            admin.setGrantedAt(now);
            admin.setUpdatedAt(now);
            adminDao.updateById(admin);
        }
        user.setSuperAdmin(1);
        userDao.updateById(user);
        auditService.requireRecord("PLATFORM_ADMIN_GRANT", null, "success",
                Map.of("userId", user.getId(), "username", user.getUsername()));
        return toVO(admin, user);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revoke(long userId) {
        requirePlatformAdmin();
        PlatformAdminEntity admin = requireAdminRow(userId);
        if (ACTIVE.equals(admin.getStatus()) && wouldRemoveLastActiveAdmin(userId)) {
            throw new RenException(ErrorCode.LAST_PLATFORM_ADMIN_PROTECTED);
        }
        admin.setStatus(SUSPENDED);
        admin.setUpdatedAt(new Date());
        adminDao.updateById(admin);
        tenantScopeService.invalidateUserScopeType(userId, TenantScopeVO.PLATFORM_SCOPE);
        SysUserEntity user = userDao.selectById(userId);
        if (user != null) {
            user.setSuperAdmin(0);
            userDao.updateById(user);
        }
        auditService.requireRecord("PLATFORM_ADMIN_REVOKE", null, "success", Map.of("userId", userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restore(long userId) {
        requirePlatformAdmin();
        PlatformAdminEntity admin = requireAdminRow(userId);
        SysUserEntity user = userDao.selectById(userId);
        if (user == null || !Integer.valueOf(1).equals(user.getStatus())) {
            throw new RenException(ErrorCode.RESOURCE_NOT_FOUND, "目标账号不存在或已停用");
        }
        admin.setStatus(ACTIVE);
        admin.setGrantedBy(SecurityUser.getUserId());
        admin.setGrantedAt(new Date());
        admin.setUpdatedAt(new Date());
        adminDao.updateById(admin);
        user.setSuperAdmin(1);
        userDao.updateById(user);
        auditService.requireRecord("PLATFORM_ADMIN_RESTORE", null, "success", Map.of("userId", userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean wouldRemoveLastActiveAdmin(long userId) {
        List<PlatformAdminEntity> activeAdmins = adminDao.selectList(
                new LambdaQueryWrapper<PlatformAdminEntity>()
                        .eq(PlatformAdminEntity::getStatus, ACTIVE)
                        .last("FOR UPDATE"));
        List<PlatformAdminEntity> effectiveAdmins = activeAdmins.stream()
                .filter(admin -> {
                    SysUserEntity user = userDao.selectById(admin.getUserId());
                    return user != null && Integer.valueOf(1).equals(user.getStatus());
                })
                .toList();
        return effectiveAdmins.size() <= 1 && effectiveAdmins.stream()
                .anyMatch(admin -> admin.getUserId().equals(userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void initializeFirstAdmin(String username, String password, Long deployActorId) {
        if (StringUtils.isAnyBlank(username, password) || !STRONG_PASSWORD.matcher(password).matches()) {
            throw new RenException(ErrorCode.PASSWORD_WEAK_ERROR);
        }
        String normalizedUsername = UsernameUtils.normalize(username);
        SysUserEntity user = userDao.selectOne(new LambdaQueryWrapper<SysUserEntity>()
                .apply("LOWER(username) = {0}", normalizedUsername));
        Date now = new Date();
        if (user == null) {
            user = new SysUserEntity();
            user.setUsername(normalizedUsername);
            user.setPassword(PasswordUtils.encode(password));
            user.setStatus(1);
            user.setSuperAdmin(1);
            user.setCreateDate(now);
            user.setCreator(deployActorId);
            userDao.insert(user);
        } else if (!PasswordUtils.matches(password, user.getPassword())) {
            throw new RenException(ErrorCode.ACCOUNT_PASSWORD_ERROR, "已有账号凭据校验失败");
        } else if (!Integer.valueOf(1).equals(user.getStatus())) {
            throw new RenException(ErrorCode.ACCOUNT_DISABLE);
        }
        PlatformAdminEntity admin = adminDao.selectOne(new LambdaQueryWrapper<PlatformAdminEntity>()
                .eq(PlatformAdminEntity::getUserId, user.getId()));
        if (admin == null) {
            admin = new PlatformAdminEntity();
            admin.setUserId(user.getId());
            admin.setStatus(ACTIVE);
            admin.setGrantedBy(deployActorId);
            admin.setGrantedAt(now);
            admin.setUpdatedAt(now);
            adminDao.insert(admin);
        } else {
            admin.setStatus(ACTIVE);
            admin.setGrantedBy(deployActorId);
            admin.setGrantedAt(now);
            admin.setUpdatedAt(now);
            adminDao.updateById(admin);
        }
        user.setSuperAdmin(1);
        userDao.updateById(user);
        auditService.record("PLATFORM_BOOTSTRAP", user.getId(), user.getUsername(),
                "deployment", null, "success", Map.of("method", "controlled-bootstrap"));
    }

    private PlatformAdminEntity requireAdminRow(long userId) {
        PlatformAdminEntity admin = adminDao.selectOne(new LambdaQueryWrapper<PlatformAdminEntity>()
                .eq(PlatformAdminEntity::getUserId, userId));
        if (admin == null) {
            throw new RenException(ErrorCode.RESOURCE_NOT_FOUND, "平台管理员记录不存在");
        }
        return admin;
    }

    private PlatformAdminVO toVO(PlatformAdminEntity admin, SysUserEntity user) {
        PlatformAdminVO vo = new PlatformAdminVO();
        vo.setId(admin.getId());
        vo.setUserId(admin.getUserId());
        vo.setUsername(user == null ? null : user.getUsername());
        vo.setStatus(admin.getStatus());
        vo.setGrantedBy(admin.getGrantedBy());
        vo.setGrantedAt(admin.getGrantedAt());
        vo.setAccountStatus(user == null ? null : user.getStatus());
        return vo;
    }
}
