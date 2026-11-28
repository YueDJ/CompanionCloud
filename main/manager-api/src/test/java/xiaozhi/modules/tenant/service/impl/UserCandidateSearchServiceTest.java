package xiaozhi.modules.tenant.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.platform.service.PlatformAdminService;
import xiaozhi.modules.tenant.dao.UserCandidateDao;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.modules.tenant.vo.UserCandidateSearchVO;
import xiaozhi.modules.tenant.vo.UserCandidateVO;
import xiaozhi.testsupport.RenExceptionTestSupport;

class UserCandidateSearchServiceTest {

    @Test
    void platformAdministratorSearchesSystemAndExactMatchComesFirst() {
        UserCandidateDao candidateDao = mock(UserCandidateDao.class);
        TenantScopeService scopeService = mock(TenantScopeService.class);
        PlatformAdminService platformAdminService = mock(PlatformAdminService.class);
        when(platformAdminService.isActive(7L)).thenReturn(true);
        when(candidateDao.searchSystem("alice", null, 20)).thenReturn(List.of(
                candidate(12L, "Alice", 1, null),
                candidate(11L, "alice-admin", 1, null)));
        UserCandidateSearchServiceImpl service = new UserCandidateSearchServiceImpl(
                candidateDao, scopeService, platformAdminService);

        UserCandidateSearchVO result = service.search(7L, " alice ", null);

        assertEquals(UserCandidateSearchServiceImpl.SYSTEM, result.getScope());
        assertEquals(2, result.getItems().size());
        assertEquals("Alice", result.getItems().get(0).getUsername());
        verify(scopeService, never()).resolveAndValidate(any());
    }

    @Test
    void ownerOnlySearchesActiveMembersOfValidatedCurrentTenant() {
        UserCandidateDao candidateDao = mock(UserCandidateDao.class);
        TenantScopeService scopeService = mock(TenantScopeService.class);
        PlatformAdminService platformAdminService = mock(PlatformAdminService.class);
        TenantScopeVO scope = ownerScope("tenant-a");
        when(scopeService.resolveAndValidate("scope-a")).thenReturn(scope);
        when(platformAdminService.isActive(8L)).thenReturn(false);
        when(candidateDao.searchCurrentTenant("tenant-a", "ali", 20)).thenReturn(List.of(
                candidate(21L, "alice", 1, "admin"),
                candidate(22L, "alina", 1, "member")));
        UserCandidateSearchServiceImpl service = new UserCandidateSearchServiceImpl(
                candidateDao, scopeService, platformAdminService);

        UserCandidateSearchVO result = service.search(8L, "ali", "scope-a");

        assertEquals(UserCandidateSearchServiceImpl.CURRENT_TENANT, result.getScope());
        assertEquals(2, result.getItems().size());
        assertEquals("admin", result.getItems().get(0).getTenantRole());
        verify(candidateDao, never()).searchSystem(any(), any(), anyInt());
    }

    @Test
    void tenantAdminCannotSearchCandidates() {
        RenExceptionTestSupport.installMessageSource();
        TenantScopeVO scope = ownerScope("tenant-a");
        scope.setRole("admin");
        TenantScopeService scopeService = mock(TenantScopeService.class);
        when(scopeService.resolveAndValidate("scope-a")).thenReturn(scope);
        UserCandidateSearchServiceImpl service = new UserCandidateSearchServiceImpl(
                mock(UserCandidateDao.class), scopeService, mock(PlatformAdminService.class));

        RenException error = assertThrows(RenException.class,
                () -> service.search(9L, "alice", "scope-a"));

        assertEquals(ErrorCode.NO_PERMISSION, error.getCode());
    }

    @Test
    void invalidScopeIsRejectedEvenForSystemAdministrator() {
        RenExceptionTestSupport.installMessageSource();
        TenantScopeService scopeService = mock(TenantScopeService.class);
        PlatformAdminService platformAdminService = mock(PlatformAdminService.class);
        RenException stale = new RenException(ErrorCode.TENANT_SCOPE_INVALID);
        when(platformAdminService.isActive(7L)).thenReturn(true);
        doThrow(stale).when(scopeService).resolveAndValidate("stale");
        UserCandidateSearchServiceImpl service = new UserCandidateSearchServiceImpl(
                mock(UserCandidateDao.class), scopeService, platformAdminService);

        RenException error = assertThrows(RenException.class,
                () -> service.search(7L, "alice", "stale"));

        assertEquals(ErrorCode.TENANT_SCOPE_INVALID, error.getCode());
    }

    @Test
    void emptyKeywordReturnsNoRowsWithoutQueryingUsers() {
        UserCandidateDao candidateDao = mock(UserCandidateDao.class);
        PlatformAdminService platformAdminService = mock(PlatformAdminService.class);
        when(platformAdminService.isActive(7L)).thenReturn(true);
        UserCandidateSearchServiceImpl service = new UserCandidateSearchServiceImpl(
                candidateDao, mock(TenantScopeService.class), platformAdminService);

        UserCandidateSearchVO result = service.search(7L, "   ", null);

        assertEquals(List.of(), result.getItems());
        verify(candidateDao, never()).searchSystem(any(), any(), anyInt());
        verify(candidateDao, never()).searchCurrentTenant(any(), any(), anyInt());
    }

    @Test
    void platformSearchUsesValidatedCurrentTenantOnlyForMembershipProjection() {
        UserCandidateDao candidateDao = mock(UserCandidateDao.class);
        TenantScopeService scopeService = mock(TenantScopeService.class);
        PlatformAdminService platformAdminService = mock(PlatformAdminService.class);
        TenantScopeVO scope = ownerScope("tenant-a");
        scope.setScopeType(TenantScopeVO.PLATFORM_SCOPE);
        when(scopeService.resolveAndValidate("platform-scope")).thenReturn(scope);
        when(platformAdminService.isActive(7L)).thenReturn(true);
        when(candidateDao.searchSystem("ali", "tenant-a", 20))
                .thenReturn(List.of(candidate(21L, "alice", 1, "admin")));
        UserCandidateSearchServiceImpl service = new UserCandidateSearchServiceImpl(
                candidateDao, scopeService, platformAdminService);

        UserCandidateSearchVO result = service.search(7L, "ali", "platform-scope");

        assertEquals(UserCandidateSearchServiceImpl.SYSTEM, result.getScope());
        assertEquals("admin", result.getItems().get(0).getTenantRole());
        verify(candidateDao).searchSystem("ali", "tenant-a", 20);
    }

    private TenantScopeVO ownerScope(String tenantId) {
        TenantScopeVO scope = new TenantScopeVO();
        scope.setScopeId("scope-a");
        scope.setTenantId(tenantId);
        scope.setScopeType(TenantScopeVO.MEMBER_SCOPE);
        scope.setRole("owner");
        return scope;
    }

    private UserCandidateVO candidate(Long userId, String username, Integer status,
            String tenantRole) {
        UserCandidateVO candidate = new UserCandidateVO();
        candidate.setUserId(userId);
        candidate.setUsername(username);
        candidate.setAccountStatus(status);
        candidate.setTenantRole(tenantRole);
        return candidate;
    }
}
