package xiaozhi.modules.tenant.vo;

public record TenantQuotaSnapshot(
        String tenantId,
        int maxDevices,
        long deviceCount,
        int maxAgents,
        long agentCount) {
}
