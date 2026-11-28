package xiaozhi.modules.tenant.vo;

import java.util.Date;

import lombok.Data;

@Data
public class InvitationInfoVO {
    private String tenantName;
    private String role;
    private String target;
    private String status;
    private Date expiresAt;
    private boolean existingAccount;
}
