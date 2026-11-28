package xiaozhi.modules.tenant.vo;

import java.util.Date;

import lombok.Data;

@Data
public class TenantInviteVO {
    private Long id;
    private String targetType;
    private String target;
    private String role;
    private String status;
    private Date expiresAt;
    private Date createdAt;
}
