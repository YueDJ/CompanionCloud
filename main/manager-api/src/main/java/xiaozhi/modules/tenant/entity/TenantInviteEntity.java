package xiaozhi.modules.tenant.entity;

import java.util.Date;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("sys_tenant_invite")
public class TenantInviteEntity {
    public static final String PENDING = "pending";
    public static final String ACCEPTED = "accepted";
    public static final String EXPIRED = "expired";
    public static final String REVOKED = "revoked";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String tenantId;
    private Long invitedBy;
    private String targetType;
    private String target;
    private String role;
    private String tokenHash;
    private String status;
    private Date expiresAt;
    private Date acceptedAt;
    private Date createdAt;
    private Date updatedAt;
}
