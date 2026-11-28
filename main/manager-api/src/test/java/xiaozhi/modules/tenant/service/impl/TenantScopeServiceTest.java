package xiaozhi.modules.tenant.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import xiaozhi.common.redis.RedisUtils;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.platform.service.PlatformAdminService;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.entity.TenantMemberEntity;
import xiaozhi.modules.tenant.service.TenantMembershipService;

class TenantScopeServiceTest {

    @Test
    void memberScopeIsOpaqueBoundedAndVersioned() {
        RedisUtils redis = mock(RedisUtils.class);
        TenantDao tenantDao = mock(TenantDao.class);
        TenantMembershipService memberships = mock(TenantMembershipService.class);
        PlatformAdminService platformAdmins = mock(PlatformAdminService.class);
        TenantScopeServiceImpl service = new TenantScopeServiceImpl(
                redis, tenantDao, memberships, platformAdmins, 45);
        TenantEntity tenant = new TenantEntity();
        tenant.setId("tenant-a");
        tenant.setName("Space A");
        tenant.setStatus(1);
        TenantMemberEntity member = new TenantMemberEntity();
        member.setRole("admin");
        member.setVersion(3);
        when(tenantDao.selectById("tenant-a")).thenReturn(tenant);
        when(memberships.requireActive("tenant-a", 9L)).thenReturn(member);

        TenantScopeVO scope;
        try (var security = mockStatic(SecurityUser.class)) {
            security.when(SecurityUser::getUserId).thenReturn(9L);
            scope = service.createMemberScope("tenant-a");
        }

        assertEquals(TenantScopeVO.MEMBER_SCOPE, scope.getScopeType());
        assertEquals("tenant-a", scope.getTenantId());
        assertEquals("admin", scope.getRole());
        assertEquals(3, scope.getMembershipVersion());
        long minutes = Duration.between(scope.getCreatedAt().toInstant(),
                scope.getExpiresAt().toInstant()).toMinutes();
        assertTrue(minutes >= 44 && minutes <= 45);
        org.mockito.Mockito.verify(redis).set(anyString(), any(TenantScopeVO.class), eq(2700L));
    }
}
