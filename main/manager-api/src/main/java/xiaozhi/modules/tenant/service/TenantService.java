package xiaozhi.modules.tenant.service;

import java.util.List;

import xiaozhi.common.service.BaseService;
import xiaozhi.modules.tenant.dto.CreateTenantInviteDTO;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.vo.InvitationCreatedVO;
import xiaozhi.modules.tenant.vo.TenantInfoVO;
import xiaozhi.modules.tenant.vo.TenantInviteVO;
import xiaozhi.modules.tenant.vo.TenantMemberVO;

public interface TenantService extends BaseService<TenantEntity> {
    String createPersonalTenant(Long userId, String username);

    TenantInfoVO getCurrentTenant();

    List<TenantMemberVO> listMembers();

    void updateMemberRole(Long userId, String role);

    void removeMember(Long userId);

    InvitationCreatedVO invite(CreateTenantInviteDTO dto);

    InvitationCreatedVO resendInvite(Long inviteId);

    List<TenantInviteVO> listInvites();

    void revokeInvite(Long inviteId);
}
