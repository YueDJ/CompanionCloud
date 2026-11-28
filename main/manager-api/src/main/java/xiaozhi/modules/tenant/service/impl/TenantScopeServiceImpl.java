package xiaozhi.modules.tenant.service.impl;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.redis.RedisUtils;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.platform.service.PlatformAdminService;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.entity.TenantMemberEntity;
import xiaozhi.modules.tenant.enums.TenantRole;
import xiaozhi.modules.tenant.service.TenantMembershipService;
import xiaozhi.modules.tenant.service.TenantScopeService;

@Service
public class TenantScopeServiceImpl implements TenantScopeService {
    private final RedisUtils redisUtils;
    private final TenantDao tenantDao;
    private final TenantMembershipService membershipService;
    private final PlatformAdminService platformAdminService;
    private final long scopeMinutes;

    public TenantScopeServiceImpl(RedisUtils redisUtils, TenantDao tenantDao,
            @Lazy TenantMembershipService membershipService, PlatformAdminService platformAdminService,
            @Value("${companion.tenant.scope-minutes:45}") long scopeMinutes) {
        this.redisUtils = redisUtils;
        this.tenantDao = tenantDao;
        this.membershipService = membershipService;
        this.platformAdminService = platformAdminService;
        this.scopeMinutes = Math.max(30, Math.min(60, scopeMinutes));
    }

    @Override
    public TenantScopeVO createMemberScope(String tenantId) {
        Long userId = requireUserId();
        TenantEntity tenant = requireActiveTenant(tenantId);
        TenantMemberEntity member = membershipService.requireActive(tenantId, userId);
        return saveScope(userId, tenant, TenantScopeVO.MEMBER_SCOPE, member.getRole(), member.getVersion());
    }

    @Override
    public TenantScopeVO createPlatformScope(String tenantId) {
        Long userId = requireUserId();
        platformAdminService.requirePlatformAdmin();
        TenantEntity tenant = requireActiveTenant(tenantId);
        return saveScope(userId, tenant, TenantScopeVO.PLATFORM_SCOPE,
                TenantRole.OWNER.value(), null);
    }

    @Override
    public TenantScopeVO requireCurrentScope() {
        String scopeId = TenantContext.getScopeId();
        if (StringUtils.isBlank(scopeId)) {
            throw new RenException(ErrorCode.TENANT_SCOPE_REQUIRED);
        }
        return resolveAndValidate(scopeId);
    }

    @Override
    public TenantScopeVO resolveAndValidate(String scopeId) {
        if (StringUtils.isBlank(scopeId)) {
            throw new RenException(ErrorCode.TENANT_SCOPE_REQUIRED);
        }
        Object value = redisUtils.get(scopeKey(scopeId));
        if (!(value instanceof TenantScopeVO scope)) {
            throw staleScope();
        }
        Long userId = requireUserId();
        if (!userId.equals(scope.getUserId()) || scope.getExpiresAt() == null
                || !scope.getExpiresAt().after(new Date())) {
            throw staleScope();
        }
        TenantEntity tenant = tenantDao.selectById(scope.getTenantId());
        if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())) {
            throw staleScope();
        }
        if (TenantScopeVO.MEMBER_SCOPE.equals(scope.getScopeType())) {
            TenantMemberEntity member = membershipService.findActive(scope.getTenantId(), userId);
            if (member == null || !member.getRole().equals(scope.getRole())
                    || !member.getVersion().equals(scope.getMembershipVersion())) {
                throw staleScope();
            }
        } else if (TenantScopeVO.PLATFORM_SCOPE.equals(scope.getScopeType())) {
            if (!platformAdminService.isActive(userId)) {
                throw staleScope();
            }
        } else {
            throw staleScope();
        }
        return scope;
    }

    @Override
    public void logoutCurrentScope() {
        String scopeId = TenantContext.getScopeId();
        if (StringUtils.isBlank(scopeId)) {
            return;
        }
        Object stored = redisUtils.get(scopeKey(scopeId));
        redisUtils.delete(scopeKey(scopeId));
        Long userId = requireUserId();
        redisUtils.hDel(userIndexKey(userId), scopeId);
        if (stored instanceof TenantScopeVO scope) {
            redisUtils.hDel(tenantIndexKey(scope.getTenantId()), scopeId);
        }
        TenantContext.clear();
    }

    @Override
    public void invalidateUserTenant(Long userId, String tenantId) {
        Map<String, Object> scopes = redisUtils.hGetAll(userIndexKey(userId));
        for (Map.Entry<String, Object> entry : scopes.entrySet()) {
            Object value = redisUtils.get(scopeKey(entry.getKey()));
            if (value instanceof TenantScopeVO scope && tenantId.equals(scope.getTenantId())) {
                redisUtils.delete(scopeKey(entry.getKey()));
                redisUtils.hDel(userIndexKey(userId), entry.getKey());
                redisUtils.hDel(tenantIndexKey(tenantId), entry.getKey());
            } else if (value == null) {
                redisUtils.hDel(userIndexKey(userId), entry.getKey());
            }
        }
    }

    @Override
    public void invalidateUser(Long userId) {
        invalidateUserMatching(userId, scope -> true);
    }

    @Override
    public void invalidateUserScopeType(Long userId, String scopeType) {
        invalidateUserMatching(userId, scope -> scopeType.equals(scope.getScopeType()));
    }

    @Override
    public void invalidateTenant(String tenantId) {
        Map<String, Object> scopes = redisUtils.hGetAll(tenantIndexKey(tenantId));
        for (Map.Entry<String, Object> entry : scopes.entrySet()) {
            Object value = redisUtils.get(scopeKey(entry.getKey()));
            redisUtils.delete(scopeKey(entry.getKey()));
            if (value instanceof TenantScopeVO scope) {
                redisUtils.hDel(userIndexKey(scope.getUserId()), entry.getKey());
            }
        }
        redisUtils.delete(tenantIndexKey(tenantId));
    }

    private void invalidateUserMatching(Long userId,
            java.util.function.Predicate<TenantScopeVO> predicate) {
        Map<String, Object> scopes = redisUtils.hGetAll(userIndexKey(userId));
        for (Map.Entry<String, Object> entry : scopes.entrySet()) {
            Object value = redisUtils.get(scopeKey(entry.getKey()));
            if (value instanceof TenantScopeVO scope && predicate.test(scope)) {
                redisUtils.delete(scopeKey(entry.getKey()));
                redisUtils.hDel(userIndexKey(userId), entry.getKey());
                redisUtils.hDel(tenantIndexKey(scope.getTenantId()), entry.getKey());
            } else if (value == null) {
                redisUtils.hDel(userIndexKey(userId), entry.getKey());
            }
        }
    }

    private TenantScopeVO saveScope(Long userId, TenantEntity tenant, String scopeType,
            String role, Integer version) {
        Instant now = Instant.now();
        TenantScopeVO scope = new TenantScopeVO();
        scope.setScopeId(UUID.randomUUID().toString().replace("-", ""));
        scope.setUserId(userId);
        scope.setTenantId(tenant.getId());
        scope.setTenantName(tenant.getName());
        scope.setScopeType(scopeType);
        scope.setRole(role);
        scope.setMembershipVersion(version);
        scope.setCreatedAt(Date.from(now));
        scope.setExpiresAt(Date.from(now.plus(Duration.ofMinutes(scopeMinutes))));

        long ttl = scopeMinutes * 60;
        redisUtils.set(scopeKey(scope.getScopeId()), scope, ttl);
        Map<String, Object> userScopes = new HashMap<>();
        userScopes.put(scope.getScopeId(), scope.getTenantId());
        redisUtils.hMSet(userIndexKey(userId), userScopes, ttl);
        Map<String, Object> tenantScopes = new HashMap<>();
        tenantScopes.put(scope.getScopeId(), userId);
        redisUtils.hMSet(tenantIndexKey(tenant.getId()), tenantScopes, ttl);
        TenantContext.setScope(scope);
        return scope;
    }

    private TenantEntity requireActiveTenant(String tenantId) {
        TenantEntity tenant = tenantDao.selectById(tenantId);
        if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        return tenant;
    }

    private Long requireUserId() {
        Long userId = SecurityUser.getUserId();
        if (userId == null) {
            throw new RenException(ErrorCode.UNAUTHORIZED);
        }
        return userId;
    }

    private RenException staleScope() {
        return new RenException(ErrorCode.TENANT_SCOPE_INVALID);
    }

    private String scopeKey(String scopeId) {
        return "auth:tenant-scope:" + scopeId;
    }

    private String userIndexKey(Long userId) {
        return "auth:tenant-scope:user:" + userId;
    }

    private String tenantIndexKey(String tenantId) {
        return "auth:tenant-scope:tenant:" + tenantId;
    }
}
