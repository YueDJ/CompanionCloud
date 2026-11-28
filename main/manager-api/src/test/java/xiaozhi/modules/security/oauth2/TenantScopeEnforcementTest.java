package xiaozhi.modules.security.oauth2;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import org.apache.shiro.subject.Subject;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.tenant.service.TenantAccessGuard;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.testsupport.RenExceptionTestSupport;

class TenantScopeEnforcementTest {

    @Test
    void contentAndTenantApisRequireScopeButPlatformLifecycleDoesNot() {
        Oauth2Filter filter = new Oauth2Filter(mock(TenantScopeService.class));

        assertTrue(filter.requiresTenantScope("/agent/list"));
        assertTrue(filter.requiresTenantScope("/tenant/current"));
        assertTrue(filter.requiresTenantScope("/models/space-catalog"));
        assertFalse(filter.requiresTenantScope("/platform/models/list"));
        assertFalse(filter.requiresTenantScope("/platform/ttsVoice"));
        assertFalse(filter.requiresTenantScope("/platform/overview"));
        assertFalse(filter.requiresTenantScope("/auth/context"));
        assertFalse(filter.requiresTenantScope("/user/info"));
    }

    @Test
    void servletContextPathIsRemovedBeforeScopeClassification() {
        Oauth2Filter filter = new Oauth2Filter(mock(TenantScopeService.class));
        MockHttpServletRequest authRequest = new MockHttpServletRequest("GET", "/xiaozhi/auth/context");
        authRequest.setContextPath("/xiaozhi");
        MockHttpServletRequest contentRequest = new MockHttpServletRequest("GET", "/xiaozhi/agent/list");
        contentRequest.setContextPath("/xiaozhi");

        assertFalse(filter.requiresTenantScope(authRequest));
        assertTrue(filter.requiresTenantScope(contentRequest));
    }

    @Test
    void platformScopeGrantsMemberAdministrationWhileOwnerRemainsProtected() {
        TenantScopeService scopeService = mock(TenantScopeService.class);
        TenantScopeVO scope = new TenantScopeVO();
        scope.setScopeType(TenantScopeVO.PLATFORM_SCOPE);
        scope.setTenantId("tenant-a");
        when(scopeService.requireCurrentScope()).thenReturn(scope);
        assertTrue(TenantAccessGuard.canManageMembers(scope));
        TenantScopeVO owner = new TenantScopeVO();
        owner.setScopeType(TenantScopeVO.MEMBER_SCOPE);
        owner.setRole("owner");
        assertTrue(TenantAccessGuard.canManageMembers(owner));
    }

    @Test
    void guardEnforcesOwnerAdminMemberAndPlatformMatrix() {
        RenExceptionTestSupport.installMessageSource();
        assertMatrix("owner", TenantScopeVO.MEMBER_SCOPE, true, true);
        assertMatrix("admin", TenantScopeVO.MEMBER_SCOPE, true, false);
        assertMatrix("member", TenantScopeVO.MEMBER_SCOPE, false, false);
        assertMatrix("owner", TenantScopeVO.PLATFORM_SCOPE, true, true);
    }

    @Test
    void staleScopeIsDiscardedOnlyForScopeIndependentEndpoints() throws Exception {
        RenExceptionTestSupport.installMessageSource();
        TenantScopeService scopeService = mock(TenantScopeService.class);
        doThrow(new RenException(ErrorCode.TENANT_SCOPE_INVALID))
                .when(scopeService).resolveAndValidate("stale");
        Oauth2Filter filter = new Oauth2Filter(scopeService);

        MockHttpServletRequest authRequest = scopeRequest("/auth/context");
        assertTrue(filter.onLoginSuccess(mock(Oauth2Token.class), mock(Subject.class),
                authRequest, new MockHttpServletResponse()));

        MockHttpServletRequest contentRequest = scopeRequest("/agent/list");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(contentRequest));
        try {
            assertFalse(filter.onLoginSuccess(mock(Oauth2Token.class), mock(Subject.class),
                    contentRequest, new MockHttpServletResponse()));
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    private void assertMatrix(String role, String scopeType, boolean resourceManager,
            boolean memberManager) {
        TenantScopeService scopeService = mock(TenantScopeService.class);
        TenantScopeVO scope = new TenantScopeVO();
        scope.setTenantId("tenant-a");
        scope.setScopeType(scopeType);
        scope.setRole(role);
        when(scopeService.requireCurrentScope()).thenReturn(scope);
        TenantAccessGuard guard = new TenantAccessGuard(scopeService);

        if (resourceManager) {
            guard.requireResourceManager();
        } else {
            RenException resourceFailure = assertThrows(RenException.class,
                    guard::requireResourceManager);
            assertEquals(ErrorCode.NO_PERMISSION, resourceFailure.getCode());
        }

        if (memberManager) {
            guard.requireMemberManager();
        } else {
            RenException memberFailure = assertThrows(RenException.class,
                    guard::requireMemberManager);
            assertEquals(ErrorCode.NO_PERMISSION, memberFailure.getCode());
        }
    }

    private MockHttpServletRequest scopeRequest(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.addHeader(TenantContext.SCOPE_HEADER, "stale");
        return request;
    }
}
