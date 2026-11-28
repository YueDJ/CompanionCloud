package xiaozhi.modules.platform.service;

import java.util.List;

import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.platform.dto.CreatePlatformTenantDTO;
import xiaozhi.modules.platform.dto.UpdateTenantQuotaDTO;
import xiaozhi.modules.platform.vo.PlatformOverviewVO;
import xiaozhi.modules.platform.vo.PlatformTenantCreatedVO;
import xiaozhi.modules.platform.vo.PlatformTenantVO;
import xiaozhi.modules.tenant.vo.InvitationCreatedVO;

public interface PlatformTenantService {
    PlatformOverviewVO overview();

    List<PlatformTenantVO> listTenants(String keyword, Integer status);

    PlatformTenantVO detail(String tenantId);

    PlatformTenantCreatedVO create(CreatePlatformTenantDTO dto);

    PlatformTenantVO updateQuotas(String tenantId, UpdateTenantQuotaDTO dto);

    TenantScopeVO enter(String tenantId);

    void transferOwner(String tenantId, String targetUsername);

    InvitationCreatedVO inviteOwner(String tenantId, String targetUsername);

    void suspend(String tenantId);

    void restore(String tenantId);
}
