package xiaozhi.modules.tenant.vo;

import java.util.Date;

import lombok.Data;

@Data
public class InvitationCreatedVO {
    private Long inviteId;
    private String invitePath;
    private String token;
    private Date expiresAt;
}
