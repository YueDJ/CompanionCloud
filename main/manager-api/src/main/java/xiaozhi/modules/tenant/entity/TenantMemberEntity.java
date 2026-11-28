package xiaozhi.modules.tenant.entity;

import java.util.Date;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("sys_tenant_member")
public class TenantMemberEntity {
    public static final String ACTIVE = "active";
    public static final String REMOVED = "removed";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private String tenantId;
    private Long userId;
    private String role;
    private String status;
    private Integer version;
    private Date joinedAt;
    private Date removedAt;
    private Long removedBy;
    private Date createdAt;
    private Date updatedAt;
}
