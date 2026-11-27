package xiaozhi.modules.tenant.service.impl;

import static xiaozhi.modules.tenant.enums.TenantRole.ADMIN;
import static xiaozhi.modules.tenant.enums.TenantRole.MEMBER;
import static xiaozhi.modules.tenant.enums.TenantRole.OWNER;

import java.util.Date;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.service.impl.BaseServiceImpl;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.common.utils.ConvertUtils;
import xiaozhi.modules.security.password.PasswordUtils;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.sys.dao.SysUserDao;
import xiaozhi.modules.sys.entity.SysUserEntity;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.dto.TenantCreateMemberDTO;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.enums.TenantRole;
import xiaozhi.modules.tenant.service.TenantAccessGuard;
import xiaozhi.modules.tenant.service.TenantService;
import xiaozhi.modules.tenant.vo.TenantInfoVO;
import xiaozhi.modules.tenant.vo.TenantMemberVO;

@Service
public class TenantServiceImpl extends BaseServiceImpl<TenantDao, TenantEntity> implements TenantService {
    private static final Pattern STRONG_PASSWORD = Pattern.compile("^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z]).+$");

    private final TenantDao tenantDao;
    private final SysUserDao sysUserDao;
    private final TenantAccessGuard accessGuard;

    public TenantServiceImpl(TenantDao tenantDao, SysUserDao sysUserDao, TenantAccessGuard accessGuard) {
        this.tenantDao = tenantDao;
        this.sysUserDao = sysUserDao;
        this.accessGuard = accessGuard;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String createPersonalTenant(Long userId, String username) {
        String tenantId = UUID.randomUUID().toString().replace("-", "");
        TenantEntity tenant = new TenantEntity();
        tenant.setId(tenantId);
        tenant.setName((StringUtils.defaultIfBlank(username, "用户") + "的空间"));
        tenant.setCode("personal-" + userId);
        tenant.setStatus(1);
        tenant.setMaxDevices(100);
        tenant.setMaxAgents(100);
        tenant.setCreator(String.valueOf(userId));
        tenant.setCreateDate(new Date());
        tenant.setUpdater(String.valueOf(userId));
        tenant.setUpdateDate(new Date());
        tenantDao.insert(tenant);
        return tenantId;
    }

    @Override
    public TenantInfoVO getCurrentTenant() {
        String tenantId = accessGuard.requireMember();
        TenantEntity tenant = tenantDao.selectById(tenantId);
        if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_NOT_FOUND);
        }
        TenantInfoVO vo = ConvertUtils.sourceToTarget(tenant, TenantInfoVO.class);
        vo.setCurrentUserRole(SecurityUser.getTenantRole());
        return vo;
    }

    @Override
    public List<TenantMemberVO> listMembers() {
        String tenantId = accessGuard.requireMember();
        List<SysUserEntity> members = sysUserDao.selectList(new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getTenantId, tenantId)
                .orderByAsc(SysUserEntity::getId));
        return members.stream().map(member -> {
            TenantMemberVO vo = new TenantMemberVO();
            vo.setId(member.getId());
            vo.setUsername(member.getUsername());
            vo.setTenantRole(member.getTenantRole());
            vo.setStatus(member.getStatus());
            vo.setCreateDate(member.getCreateDate());
            return vo;
        }).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMember(TenantCreateMemberDTO dto) {
        String tenantId = TenantContext.requireTenantId();
        accessGuard.requireMemberManager();
        Long existing = sysUserDao.selectCount(new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getUsername, dto.getUsername()));
        if (existing > 0) {
            throw new RenException(ErrorCode.TENANT_MEMBER_EXISTS);
        }
        TenantRole role = parseAssignableRole(dto.getRole());
        if (!STRONG_PASSWORD.matcher(dto.getPassword()).matches()) {
            throw new RenException(ErrorCode.PASSWORD_WEAK_ERROR);
        }
        SysUserEntity member = new SysUserEntity();
        member.setUsername(dto.getUsername());
        member.setPassword(PasswordUtils.encode(dto.getPassword()));
        member.setSuperAdmin(0);
        member.setStatus(1);
        member.setTenantId(tenantId);
        member.setTenantRole(role.value());
        member.setCreateDate(new Date());
        member.setCreator(SecurityUser.getUserId());
        sysUserDao.insert(member);
        return member.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMemberRole(Long userId, String role) {
        String tenantId = TenantContext.requireTenantId();
        accessGuard.requireMemberManager();
        SysUserEntity member = sysUserDao.selectOne(new LambdaQueryWrapper<SysUserEntity>()
                .eq(SysUserEntity::getId, userId)
                .eq(SysUserEntity::getTenantId, tenantId));
        if (member == null) {
            throw new RenException(ErrorCode.TENANT_MEMBER_NOT_FOUND);
        }
        if (OWNER.value().equals(member.getTenantRole())) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }
        member.setTenantRole(parseAssignableRole(role).value());
        member.setUpdater(SecurityUser.getUserId());
        member.setUpdateDate(new Date());
        sysUserDao.updateById(member);
    }

    private TenantRole parseAssignableRole(String role) {
        try {
            TenantRole parsed = TenantRole.from(role);
            if (parsed == MEMBER || parsed == ADMIN) {
                return parsed;
            }
        } catch (IllegalArgumentException ignored) {
        }
        throw new RenException(ErrorCode.TENANT_ROLE_INVALID);
    }
}
