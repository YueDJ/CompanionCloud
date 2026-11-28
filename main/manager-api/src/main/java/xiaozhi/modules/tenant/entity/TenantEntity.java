package xiaozhi.modules.tenant.entity;

import java.util.Date;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@TableName("sys_tenant")
@Schema(description = "业务租户")
public class TenantEntity {
    @TableId
    private String id;
    private String name;
    private String code;
    private Long ownerUserId;
    private Integer status;
    private Integer maxDevices;
    private Integer maxAgents;
    private String creator;
    private Date createDate;
    private String updater;
    private Date updateDate;
    private Date deleteRequestedAt;
    private Long deleteRequestedBy;
    private Date deleteApprovedAt;
    private Long deleteApprovedBy;
    private Date deleteAfter;
    private Date deleteCompletedAt;
}
