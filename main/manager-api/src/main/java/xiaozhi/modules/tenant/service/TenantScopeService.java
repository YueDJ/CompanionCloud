package xiaozhi.modules.tenant.service;

import xiaozhi.modules.auth.vo.TenantScopeVO;

public interface TenantScopeService {
    TenantScopeVO createMemberScope(String tenantId);

    TenantScopeVO createPlatformScope(String tenantId);

    TenantScopeVO requireCurrentScope();

    TenantScopeVO resolveAndValidate(String scopeId);

    void logoutCurrentScope();

    void invalidateUserTenant(Long userId, String tenantId);

    void invalidateUser(Long userId);

    void invalidateUserScopeType(Long userId, String scopeType);

    void invalidateTenant(String tenantId);
}
