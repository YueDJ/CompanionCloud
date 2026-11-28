package xiaozhi.modules.tenant.service;

import java.util.List;

import xiaozhi.modules.tenant.dto.CreateTenantInviteDTO;
import xiaozhi.modules.tenant.vo.InvitationCreatedVO;
import xiaozhi.modules.tenant.vo.InvitationInfoVO;
import xiaozhi.modules.tenant.vo.TenantInviteVO;
import xiaozhi.modules.tenant.vo.TenantInfoVO;

public interface TenantInvitationService {
    InvitationCreatedVO create(String tenantId, CreateTenantInviteDTO dto, Long actorUserId);

    InvitationCreatedVO createOwnerInvite(String tenantId, String username, Long actorUserId);

    InvitationCreatedVO resend(String tenantId, Long inviteId, Long actorUserId);

    InvitationInfoVO getInfo(String token);

    TenantInfoVO accept(String token, String bearerToken, String username, String password);

    List<TenantInviteVO> list(String tenantId);

    void revoke(String tenantId, Long inviteId, Long actorUserId);
}
