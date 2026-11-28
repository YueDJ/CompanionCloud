package xiaozhi.modules.tenant.entity;

import java.util.Date;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("sys_tenant_delete_artifact")
public class TenantDeleteArtifactEntity {
    public static final String PENDING = "pending";
    public static final String DELETED = "deleted";
    public static final String SKIPPED = "skipped";
    public static final String FAILED = "failed";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long jobId;
    private String resourceType;
    private String resourceId;
    private String tenantId;
    private String locator;
    private String status;
    private Integer attempts;
    private String lastError;
    private Date createdAt;
    private Date updatedAt;
}
