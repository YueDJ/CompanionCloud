package xiaozhi.modules.tenant.vo;

import java.util.Date;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "当前租户信息")
public class TenantInfoVO {
    private String id;
    private String name;
    private String code;
    private Long ownerUserId;
    private Integer status;
    private String currentUserRole;
    private String scopeType;
    private Boolean platformMode;
    private Date deleteAfter;
    private Integer maxDevices;
    private Integer maxAgents;
    private Date createDate;
}
