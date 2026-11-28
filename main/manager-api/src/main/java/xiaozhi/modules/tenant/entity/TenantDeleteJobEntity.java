package xiaozhi.modules.tenant.entity;

import java.util.Date;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("sys_tenant_delete_job")
public class TenantDeleteJobEntity {
    public static final String PENDING = "pending";
    public static final String RUNNING = "running";
    public static final String RETRY = "retry";
    public static final String COMPLETED = "completed";
    public static final String FAILED = "failed";
    public static final String REJECTED = "rejected";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String tenantId;
    private String status;
    private String currentStep;
    private String resourceCounts;
    private String lastError;
    private Integer retryCount;
    private Date nextRetryAt;
    private Date createdAt;
    private Date updatedAt;
}
