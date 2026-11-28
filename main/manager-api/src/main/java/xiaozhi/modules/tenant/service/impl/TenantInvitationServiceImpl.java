package xiaozhi.modules.tenant.service.impl;

import static xiaozhi.modules.tenant.entity.TenantInviteEntity.ACCEPTED;
import static xiaozhi.modules.tenant.entity.TenantInviteEntity.EXPIRED;
import static xiaozhi.modules.tenant.entity.TenantInviteEntity.PENDING;
import static xiaozhi.modules.tenant.entity.TenantInviteEntity.REVOKED;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.utils.UsernameUtils;
import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.security.password.PasswordUtils;
import xiaozhi.modules.security.service.SysUserTokenService;
import xiaozhi.modules.sys.dao.SysUserDao;
import xiaozhi.modules.sys.entity.SysUserEntity;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.dao.TenantInviteDao;
import xiaozhi.modules.tenant.dto.CreateTenantInviteDTO;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.entity.TenantInviteEntity;
import xiaozhi.modules.tenant.enums.TenantRole;
import xiaozhi.modules.tenant.service.TenantInvitationService;
import xiaozhi.modules.tenant.service.TenantMembershipService;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.modules.tenant.vo.InvitationCreatedVO;
import xiaozhi.modules.tenant.vo.InvitationInfoVO;
import xiaozhi.modules.tenant.vo.TenantInfoVO;
import xiaozhi.modules.tenant.vo.TenantInviteVO;

@Service
public class TenantInvitationServiceImpl implements TenantInvitationService {
    private static final Pattern STRONG_PASSWORD = Pattern.compile("^(?=.*[0-9])(?=.*[a-z])(?=.*[A-Z]).+$");
    private static final long INVITE_HOURS = 72;

    private final TenantInviteDao inviteDao;
    private final TenantDao tenantDao;
    private final SysUserDao userDao;
    private final TenantMembershipService membershipService;
    private final TenantScopeService scopeService;
    private final SysUserTokenService tokenService;
    private final PlatformAuditService auditService;
    private final SecureRandom secureRandom = new SecureRandom();

    public TenantInvitationServiceImpl(TenantInviteDao inviteDao, TenantDao tenantDao,
            SysUserDao userDao, TenantMembershipService membershipService,
            TenantScopeService scopeService, SysUserTokenService tokenService,
            PlatformAuditService auditService) {
        this.inviteDao = inviteDao;
        this.tenantDao = tenantDao;
        this.userDao = userDao;
        this.membershipService = membershipService;
        this.scopeService = scopeService;
        this.tokenService = tokenService;
        this.auditService = auditService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InvitationCreatedVO create(String tenantId, CreateTenantInviteDTO dto, Long actorUserId) {
        TenantRole role = TenantRole.from(dto.getRole());
        if (role == TenantRole.OWNER) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }
        return issue(tenantId, dto.getTargetType(), dto.getTarget(), role, actorUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InvitationCreatedVO createOwnerInvite(String tenantId, String username, Long actorUserId) {
        return issue(tenantId, "username", username, TenantRole.OWNER, actorUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InvitationCreatedVO resend(String tenantId, Long inviteId, Long actorUserId) {
        TenantInviteEntity previous = inviteDao.selectOne(new LambdaQueryWrapper<TenantInviteEntity>()
                .eq(TenantInviteEntity::getId, inviteId)
                .eq(TenantInviteEntity::getTenantId, tenantId));
        if (previous == null) {
            throw new RenException(ErrorCode.RESOURCE_NOT_FOUND, "邀请不存在");
        }
        if (ACCEPTED.equals(previous.getStatus())) {
            throw new RenException(ErrorCode.TENANT_MEMBER_EXISTS);
        }
        TenantRole role = TenantRole.from(previous.getRole());
        if (role == TenantRole.OWNER) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }
        return issue(tenantId, previous.getTargetType(), previous.getTarget(), role, actorUserId);
    }

    @Override
    public InvitationInfoVO getInfo(String rawToken) {
        TenantInviteEntity invite = requireValidInvite(rawToken);
        TenantEntity tenant = tenantDao.selectById(invite.getTenantId());
        if (tenant == null) {
            throw new RenException(ErrorCode.TENANT_NOT_FOUND);
        }
        InvitationInfoVO info = new InvitationInfoVO();
        info.setTenantName(tenant.getName());
        info.setRole(invite.getRole());
        info.setTarget(invite.getTarget());
        info.setStatus(invite.getStatus());
        info.setExpiresAt(invite.getExpiresAt());
        info.setExistingAccount(userDao.selectCount(new LambdaQueryWrapper<SysUserEntity>()
                .apply("LOWER(username) = {0}", UsernameUtils.normalize(invite.getTarget()))) > 0);
        return info;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TenantInfoVO accept(String rawToken, String bearerToken, String username, String password) {
        TenantInviteEntity pendingInvite = requireValidInvite(rawToken);
        TenantEntity tenant = lockTenant(pendingInvite.getTenantId());
        if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_NOT_FOUND);
        }
        TenantInviteEntity invite = requireLockedValidInvite(pendingInvite.getId(), rawToken);
        String normalizedUsername = normalizeTarget("username", username);
        if (!normalizeTarget(invite.getTargetType(), invite.getTarget()).equals(normalizedUsername)) {
            throw new RenException(ErrorCode.INVITATION_TARGET_MISMATCH);
        }

        SysUserEntity user = findUserByUsername(normalizedUsername);
        if (user != null) {
            if (!Integer.valueOf(1).equals(user.getStatus())) {
                throw new RenException(ErrorCode.ACCOUNT_DISABLE);
            }
            var loggedInUser = StringUtils.isBlank(bearerToken)
                    ? null
                    : tokenService.getUserByToken(bearerToken);
            String tokenUsername = loggedInUser == null ? null : loggedInUser.getUsername();
            if (tokenUsername != null) {
                tokenUsername = UsernameUtils.normalize(tokenUsername);
            }
            if (!normalizedUsername.equals(tokenUsername)) {
                throw new RenException(ErrorCode.INVITATION_TARGET_MISMATCH,
                        "已有账号必须先登录并验证邀请目标");
            }
        } else {
            if (StringUtils.isBlank(password) || password.length() < 8
                    || !STRONG_PASSWORD.matcher(password).matches()) {
                throw new RenException(ErrorCode.PASSWORD_WEAK_ERROR);
            }
            user = new SysUserEntity();
            user.setUsername(normalizedUsername);
            user.setPassword(PasswordUtils.encode(password));
            user.setStatus(1);
            user.setSuperAdmin(0);
            user.setTenantId(tenant.getId());
            user.setTenantRole(invite.getRole());
            user.setCreateDate(new Date());
            user.setCreator(invite.getInvitedBy());
            userDao.insert(user);
        }

        if (TenantRole.OWNER.value().equals(invite.getRole())) {
            List<Long> activeOwners = membershipService.listActiveForTenant(tenant.getId()).stream()
                    .filter(member -> TenantRole.OWNER.value().equals(member.getRole()))
                    .map(member -> member.getUserId())
                    .toList();
            if ((tenant.getOwnerUserId() == null && !activeOwners.isEmpty())
                    || (tenant.getOwnerUserId() != null
                            && (activeOwners.size() != 1
                                    || !tenant.getOwnerUserId().equals(activeOwners.get(0))))) {
                throw new RenException(ErrorCode.TENANT_OWNER_CONFLICT);
            }
        }
        membershipService.addOrReactivate(tenant.getId(), user.getId(), invite.getRole(), invite.getInvitedBy());
        if (TenantRole.OWNER.value().equals(invite.getRole())) {
            if (tenant.getOwnerUserId() != null && !tenant.getOwnerUserId().equals(user.getId())) {
                throw new RenException(ErrorCode.TENANT_OWNER_CONFLICT);
            }
            tenant.setOwnerUserId(user.getId());
            tenant.setUpdater(String.valueOf(user.getId()));
            tenant.setUpdateDate(new Date());
            tenantDao.updateById(tenant);
        }
        if (StringUtils.isBlank(user.getTenantId())) {
            user.setTenantId(tenant.getId());
            user.setTenantRole(invite.getRole());
            userDao.updateById(user);
        }

        invite.setStatus(ACCEPTED);
        invite.setAcceptedAt(new Date());
        invite.setUpdatedAt(new Date());
        inviteDao.updateById(invite);
        scopeService.invalidateUserTenant(user.getId(), tenant.getId());
        auditService.record("INVITATION_ACCEPT", user.getId(), user.getUsername(), invite.getRole(),
                tenant.getId(), "success", Map.of("inviteId", invite.getId(), "role", invite.getRole()));

        TenantInfoVO vo = new TenantInfoVO();
        vo.setId(tenant.getId());
        vo.setName(tenant.getName());
        vo.setCode(tenant.getCode());
        vo.setStatus(tenant.getStatus());
        vo.setCurrentUserRole(invite.getRole());
        vo.setOwnerUserId(tenant.getOwnerUserId());
        vo.setMaxDevices(tenant.getMaxDevices());
        vo.setMaxAgents(tenant.getMaxAgents());
        vo.setCreateDate(tenant.getCreateDate());
        return vo;
    }

    @Override
    public List<TenantInviteVO> list(String tenantId) {
        return inviteDao.selectList(new LambdaQueryWrapper<TenantInviteEntity>()
                .eq(TenantInviteEntity::getTenantId, tenantId)
                .orderByDesc(TenantInviteEntity::getCreatedAt))
                .stream().map(invite -> {
                    TenantInviteVO vo = new TenantInviteVO();
                    vo.setId(invite.getId());
                    vo.setTargetType(invite.getTargetType());
                    vo.setTarget(invite.getTarget());
                    vo.setRole(invite.getRole());
                    vo.setStatus(effectiveStatus(invite));
                    vo.setExpiresAt(invite.getExpiresAt());
                    vo.setCreatedAt(invite.getCreatedAt());
                    return vo;
                }).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revoke(String tenantId, Long inviteId, Long actorUserId) {
        TenantInviteEntity invite = inviteDao.selectOne(new LambdaQueryWrapper<TenantInviteEntity>()
                .eq(TenantInviteEntity::getId, inviteId)
                .eq(TenantInviteEntity::getTenantId, tenantId));
        if (invite == null) {
            throw new RenException(ErrorCode.RESOURCE_NOT_FOUND, "邀请不存在");
        }
        if (PENDING.equals(invite.getStatus())) {
            invite.setStatus(REVOKED);
            invite.setUpdatedAt(new Date());
            inviteDao.updateById(invite);
        }
    }

    private InvitationCreatedVO issue(String tenantId, String targetType, String target,
            TenantRole role, Long actorUserId) {
        TenantEntity tenant = lockTenant(tenantId);
        if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        String normalizedType = StringUtils.defaultIfBlank(targetType, "username").toLowerCase(Locale.ROOT);
        String normalizedTarget = normalizeTarget(normalizedType, target);
        if (role == TenantRole.OWNER && tenant.getOwnerUserId() != null) {
            throw new RenException(ErrorCode.TENANT_OWNER_CONFLICT);
        }
        if ("username".equals(normalizedType)) {
            SysUserEntity existingUser = findUserByUsername(normalizedTarget);
            if (role == TenantRole.OWNER && existingUser != null
                    && !Integer.valueOf(1).equals(existingUser.getStatus())) {
                throw new RenException(ErrorCode.ACCOUNT_DISABLE);
            }
            if (existingUser != null && role != TenantRole.OWNER
                    && membershipService.findActive(tenantId, existingUser.getId()) != null) {
                throw new RenException(ErrorCode.TENANT_MEMBER_EXISTS);
            }
        }
        LambdaQueryWrapper<TenantInviteEntity> pendingQuery = new LambdaQueryWrapper<TenantInviteEntity>()
                .eq(TenantInviteEntity::getTenantId, tenantId)
                .eq(TenantInviteEntity::getStatus, PENDING);
        if (role == TenantRole.OWNER) {
            pendingQuery.eq(TenantInviteEntity::getRole, TenantRole.OWNER.value());
        } else {
            pendingQuery.eq(TenantInviteEntity::getTargetType, normalizedType)
                    .eq(TenantInviteEntity::getTarget, normalizedTarget);
        }
        List<TenantInviteEntity> pending = inviteDao.selectList(pendingQuery);
        for (TenantInviteEntity old : pending) {
            old.setStatus(REVOKED);
            old.setUpdatedAt(new Date());
            inviteDao.updateById(old);
        }

        byte[] tokenBytes = new byte[32];
        secureRandom.nextBytes(tokenBytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);
        Date now = new Date();
        TenantInviteEntity invite = new TenantInviteEntity();
        invite.setTenantId(tenantId);
        invite.setInvitedBy(actorUserId);
        invite.setTargetType(normalizedType);
        invite.setTarget(normalizedTarget);
        invite.setRole(role.value());
        invite.setTokenHash(sha256(rawToken));
        invite.setStatus(PENDING);
        invite.setExpiresAt(Date.from(Instant.now().plus(INVITE_HOURS, ChronoUnit.HOURS)));
        invite.setCreatedAt(now);
        invite.setUpdatedAt(now);
        inviteDao.insert(invite);

        InvitationCreatedVO vo = new InvitationCreatedVO();
        vo.setInviteId(invite.getId());
        vo.setToken(rawToken);
        vo.setInvitePath("/invite/" + rawToken);
        vo.setExpiresAt(invite.getExpiresAt());
        return vo;
    }

    private TenantInviteEntity requireValidInvite(String rawToken) {
        if (StringUtils.isBlank(rawToken)) {
            throw new RenException(ErrorCode.INVITATION_INVALID);
        }
        TenantInviteEntity invite = inviteDao.selectOne(new LambdaQueryWrapper<TenantInviteEntity>()
                .eq(TenantInviteEntity::getTokenHash, sha256(rawToken)));
        if (invite == null || !PENDING.equals(effectiveStatus(invite))
                || invite.getExpiresAt() == null || !invite.getExpiresAt().after(new Date())) {
            throw new RenException(ErrorCode.INVITATION_INVALID);
        }
        return invite;
    }

    private TenantInviteEntity requireLockedValidInvite(Long inviteId, String rawToken) {
        TenantInviteEntity invite = inviteDao.selectOne(new LambdaQueryWrapper<TenantInviteEntity>()
                .eq(TenantInviteEntity::getId, inviteId)
                .eq(TenantInviteEntity::getTokenHash, sha256(rawToken))
                .eq(TenantInviteEntity::getStatus, PENDING)
                .last("FOR UPDATE"));
        if (invite == null || invite.getExpiresAt() == null
                || !invite.getExpiresAt().after(new Date())) {
            throw new RenException(ErrorCode.INVITATION_INVALID);
        }
        return invite;
    }

    private TenantEntity lockTenant(String tenantId) {
        return tenantDao.selectOne(new LambdaQueryWrapper<TenantEntity>()
                .eq(TenantEntity::getId, tenantId)
                .last("FOR UPDATE"));
    }

    private SysUserEntity findUserByUsername(String normalizedUsername) {
        return userDao.selectOne(new LambdaQueryWrapper<SysUserEntity>()
                .apply("LOWER(username) = {0}", normalizedUsername));
    }

    private String effectiveStatus(TenantInviteEntity invite) {
        if (PENDING.equals(invite.getStatus()) && invite.getExpiresAt() != null
                && !invite.getExpiresAt().after(new Date())) {
            return EXPIRED;
        }
        return invite.getStatus();
    }

    private String normalizeTarget(String type, String target) {
        if (StringUtils.isBlank(target)) {
            throw new RenException(ErrorCode.PARAM_VALUE_NULL);
        }
        String trimmed = target.trim();
        if ("email".equals(type) || "username".equals(type)) {
            return UsernameUtils.normalize(trimmed);
        }
        return trimmed.replace(" ", "");
    }

    private String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 unavailable", exception);
        }
    }
}
