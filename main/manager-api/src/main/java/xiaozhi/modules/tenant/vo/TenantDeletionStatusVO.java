package xiaozhi.modules.tenant.vo;

import java.util.Date;

import lombok.Data;

@Data
public class TenantDeletionStatusVO {
    private String tenantId;
    private Integer tenantStatus;
    private Long jobId;
    private String jobStatus;
    private String currentStep;
    private String resourceCounts;
    private String lastError;
    private Integer retryCount;
    private Date nextRetryAt;
    private Date deleteAfter;
    private Date deleteCompletedAt;
}
