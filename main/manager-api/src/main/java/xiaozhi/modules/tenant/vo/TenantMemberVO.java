package xiaozhi.modules.tenant.vo;

import java.util.Date;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "租户成员")
public class TenantMemberVO {
    private Long id;
    private String username;
    private String tenantRole;
    private Integer status;
    private Date joinedAt;
    private Date createDate;
}
