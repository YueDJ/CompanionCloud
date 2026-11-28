package xiaozhi.modules.tenant.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Date;
import java.util.HexFormat;
import java.util.List;

import org.junit.jupiter.api.Test;

import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.security.service.SysUserTokenService;
import xiaozhi.modules.sys.dao.SysUserDao;
import xiaozhi.modules.sys.dto.SysUserDTO;
import xiaozhi.modules.sys.entity.SysUserEntity;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.dao.TenantInviteDao;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.entity.TenantInviteEntity;
import xiaozhi.modules.tenant.service.TenantMembershipService;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.modules.tenant.vo.InvitationInfoVO;
import xiaozhi.modules.tenant.vo.TenantInfoVO;

class TenantInvitationExistingAccountTest {

    @Test
    void existingSuperAdminAcceptsOwnerInviteWithCurrentBearerToken() throws Exception {
        String rawToken = "existing-account-token";
        TenantInviteEntity invite = pendingOwnerInvite(rawToken);
        TenantEntity tenant = activeTenantWithoutOwner();
        SysUserEntity admin = existingSuperAdmin();
        TenantInviteDao inviteDao = mock(TenantInviteDao.class);
        TenantDao tenantDao = mock(TenantDao.class);
        SysUserDao userDao = mock(SysUserDao.class);
        TenantMembershipService membershipService = mock(TenantMembershipService.class);
        TenantScopeService scopeService = mock(TenantScopeService.class);
        SysUserTokenService tokenService = mock(SysUserTokenService.class);
        PlatformAuditService auditService = mock(PlatformAuditService.class);
        when(inviteDao.selectOne(any())).thenReturn(invite);
        when(tenantDao.selectById("tenant-new")).thenReturn(tenant);
        when(tenantDao.selectOne(any())).thenReturn(tenant);
        when(userDao.selectOne(any())).thenReturn(admin);
        when(userDao.selectCount(any())).thenReturn(1L);
        when(tokenService.getUserByToken("valid-token")).thenReturn(userDto("ydj"));
        when(membershipService.listActiveForTenant("tenant-new")).thenReturn(List.of());
        TenantInvitationServiceImpl service = new TenantInvitationServiceImpl(
                inviteDao, tenantDao, userDao, membershipService, scopeService,
                tokenService, auditService);

        InvitationInfoVO info = service.getInfo(rawToken);
        TenantInfoVO accepted = service.accept(rawToken, "valid-token", "ydj", null);

        assertTrue(info.isExistingAccount());
        assertEquals(admin.getId(), tenant.getOwnerUserId());
        assertEquals("owner", accepted.getCurrentUserRole());
        assertEquals(TenantInviteEntity.ACCEPTED, invite.getStatus());
        verify(membershipService).addOrReactivate("tenant-new", admin.getId(), "owner", 7L);
        verify(scopeService).invalidateUserTenant(admin.getId(), "tenant-new");
    }

    private TenantInviteEntity pendingOwnerInvite(String rawToken) throws Exception {
        TenantInviteEntity invite = new TenantInviteEntity();
        invite.setId(5L);
        invite.setTenantId("tenant-new");
        invite.setInvitedBy(7L);
        invite.setTargetType("username");
        invite.setTarget("ydj");
        invite.setRole("owner");
        invite.setStatus(TenantInviteEntity.PENDING);
        invite.setExpiresAt(new Date(System.currentTimeMillis() + 60_000));
        invite.setTokenHash(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(rawToken.getBytes(StandardCharsets.UTF_8))));
        return invite;
    }

    private TenantEntity activeTenantWithoutOwner() {
        TenantEntity tenant = new TenantEntity();
        tenant.setId("tenant-new");
        tenant.setName("New space");
        tenant.setCode("space-new");
        tenant.setStatus(1);
        return tenant;
    }

    private SysUserEntity existingSuperAdmin() {
        SysUserEntity user = new SysUserEntity();
        user.setId(42L);
        user.setUsername("ydj");
        user.setStatus(1);
        user.setSuperAdmin(1);
        return user;
    }

    private SysUserDTO userDto(String username) {
        SysUserDTO dto = new SysUserDTO();
        dto.setUsername(username);
        return dto;
    }
}
