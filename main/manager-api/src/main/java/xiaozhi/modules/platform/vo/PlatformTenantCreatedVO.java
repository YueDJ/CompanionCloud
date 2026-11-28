package xiaozhi.modules.platform.vo;

import xiaozhi.modules.tenant.vo.InvitationCreatedVO;
import lombok.Data;

@Data
public class PlatformTenantCreatedVO {
    private PlatformTenantVO tenant;
    private InvitationCreatedVO ownerInvitation;
}
