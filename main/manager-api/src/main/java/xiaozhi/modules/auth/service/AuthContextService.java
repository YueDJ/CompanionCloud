package xiaozhi.modules.auth.service;

import xiaozhi.modules.auth.vo.AuthContextVO;
import xiaozhi.modules.auth.vo.TenantScopeVO;

public interface AuthContextService {
    AuthContextVO getContext();

    TenantScopeVO selectTenant(String tenantId);

    void logoutScope();
}
