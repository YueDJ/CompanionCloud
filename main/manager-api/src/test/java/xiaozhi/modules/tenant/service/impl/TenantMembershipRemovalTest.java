package xiaozhi.modules.tenant.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.modules.tenant.dao.TenantMemberDao;
import xiaozhi.modules.tenant.entity.TenantMemberEntity;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.testsupport.RenExceptionTestSupport;

class TenantMembershipRemovalTest {

    @Test
    void removingMemberInvalidatesOnlyThatTenantScope() {
        TenantMemberDao memberDao = mock(TenantMemberDao.class);
        TenantScopeService scopeService = mock(TenantScopeService.class);
        TenantMemberEntity member = member("admin");
        when(memberDao.selectOne(any())).thenReturn(member);
        TenantMembershipServiceImpl service = new TenantMembershipServiceImpl(memberDao, scopeService);

        service.remove("tenant-a", 42L, 7L);

        assertEquals(TenantMemberEntity.REMOVED, member.getStatus());
        verify(scopeService).invalidateUserTenant(42L, "tenant-a");
    }

    @Test
    void ownerCannotBeRemovedThroughOrdinaryFlow() {
        RenExceptionTestSupport.installMessageSource();
        TenantMemberDao memberDao = mock(TenantMemberDao.class);
        TenantScopeService scopeService = mock(TenantScopeService.class);
        when(memberDao.selectOne(any())).thenReturn(member("owner"));
        TenantMembershipServiceImpl service = new TenantMembershipServiceImpl(memberDao, scopeService);

        RenException exception = assertThrows(RenException.class,
                () -> service.remove("tenant-a", 42L, 7L));

        assertEquals(ErrorCode.TENANT_OWNER_PROTECTED, exception.getCode());
        verify(scopeService, never()).invalidateUserTenant(42L, "tenant-a");
    }

    private TenantMemberEntity member(String role) {
        TenantMemberEntity member = new TenantMemberEntity();
        member.setTenantId("tenant-a");
        member.setUserId(42L);
        member.setRole(role);
        member.setStatus(TenantMemberEntity.ACTIVE);
        member.setVersion(1);
        return member;
    }
}
