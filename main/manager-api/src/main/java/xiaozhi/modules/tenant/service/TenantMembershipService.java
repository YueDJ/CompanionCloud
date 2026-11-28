package xiaozhi.modules.tenant.service;

import java.util.List;

import xiaozhi.modules.tenant.entity.TenantMemberEntity;

public interface TenantMembershipService {
    TenantMemberEntity requireActive(String tenantId, Long userId);

    TenantMemberEntity findActive(String tenantId, Long userId);

    List<TenantMemberEntity> listActiveForUser(Long userId);

    List<TenantMemberEntity> listActiveForTenant(String tenantId);

    TenantMemberEntity addOrReactivate(String tenantId, Long userId, String role, Long actorUserId);

    void changeRole(String tenantId, Long userId, String role, Long actorUserId);

    void remove(String tenantId, Long userId, Long actorUserId);

    void transferOwner(String tenantId, Long oldOwnerUserId, Long newOwnerUserId, Long actorUserId);
}
