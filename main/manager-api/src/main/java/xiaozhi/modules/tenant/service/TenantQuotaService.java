package xiaozhi.modules.tenant.service;

import xiaozhi.modules.tenant.vo.TenantQuotaSnapshot;

public interface TenantQuotaService {
    TenantQuotaSnapshot lockAndSnapshot(String tenantId);

    void requireAgentCapacity(String tenantId);

    void requireDeviceCapacity(String tenantId);

    TenantQuotaSnapshot updateLimits(String tenantId, int maxDevices, int maxAgents);
}
