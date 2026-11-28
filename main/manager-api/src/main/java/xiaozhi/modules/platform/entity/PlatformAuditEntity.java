package xiaozhi.modules.platform.entity;

import java.util.Date;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("sys_platform_audit")
public class PlatformAuditEntity {
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long actorUserId;
    private String actorUsername;
    private String actorPlatformRole;
    private String tenantId;
    private String tenantName;
    private String action;
    private String result;
    private String requestId;
    private String requestMethod;
    private String requestPath;
    private String clientIp;
    private String detailsJson;
    private Date createdAt;
}
