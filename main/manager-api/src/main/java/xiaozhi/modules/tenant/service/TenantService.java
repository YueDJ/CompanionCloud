package xiaozhi.modules.tenant.service;

import java.util.List;

import xiaozhi.common.service.BaseService;
import xiaozhi.modules.tenant.dto.TenantCreateMemberDTO;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.vo.TenantInfoVO;
import xiaozhi.modules.tenant.vo.TenantMemberVO;

public interface TenantService extends BaseService<TenantEntity> {
    String createPersonalTenant(Long userId, String username);

    TenantInfoVO getCurrentTenant();

    List<TenantMemberVO> listMembers();

    Long createMember(TenantCreateMemberDTO dto);

    void updateMemberRole(Long userId, String role);
}
