package xiaozhi.modules.tenant.service;

import java.util.List;

import xiaozhi.modules.tenant.entity.TenantDeleteJobEntity;
import xiaozhi.modules.tenant.vo.TenantDeletionStatusVO;

public interface TenantDeletionService {
    TenantDeletionStatusVO requestCurrentTenantDeletion(String reason);

    TenantDeletionStatusVO cancelCurrentTenantDeletion();

    TenantDeletionStatusVO currentDeletionStatus();

    void approve(String tenantId);

    void reject(String tenantId, String reason);

    void platformRequest(String tenantId);

    void retry(Long jobId);

    List<TenantDeleteJobEntity> listJobs();

    void processDueJobs();
}
