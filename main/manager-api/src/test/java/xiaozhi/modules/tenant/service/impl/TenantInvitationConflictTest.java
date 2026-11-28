package xiaozhi.modules.tenant.service.impl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.security.service.SysUserTokenService;
import xiaozhi.modules.sys.dao.SysUserDao;
import xiaozhi.modules.sys.entity.SysUserEntity;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.dao.TenantInviteDao;
import xiaozhi.modules.tenant.dto.CreateTenantInviteDTO;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.entity.TenantInviteEntity;
import xiaozhi.modules.tenant.entity.TenantMemberEntity;
import xiaozhi.modules.tenant.service.TenantMembershipService;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.testsupport.RenExceptionTestSupport;

class TenantInvitationConflictTest {

    @Test
    void activeMemberCannotReceiveDuplicateInvitation() {
        RenExceptionTestSupport.installMessageSource();
        TenantDao tenantDao = mock(TenantDao.class);
        SysUserDao userDao = mock(SysUserDao.class);
        TenantMembershipService membershipService = mock(TenantMembershipService.class);
        when(tenantDao.selectOne(any())).thenReturn(activeTenant(null));
        when(userDao.selectOne(any())).thenReturn(user());
        when(membershipService.findActive("tenant-a", 11L)).thenReturn(new TenantMemberEntity());
        TenantInvitationServiceImpl service = service(tenantDao, userDao, membershipService);
        CreateTenantInviteDTO dto = new CreateTenantInviteDTO();
        dto.setTarget(" Alice ");
        dto.setTargetType("username");
        dto.setRole("member");

        RenException error = assertThrows(RenException.class,
                () -> service.create("tenant-a", dto, 1L));

        assertEquals(ErrorCode.TENANT_MEMBER_EXISTS, error.getCode());
    }

    @Test
    void ownerInvitationIsRejectedWhenOwnerAlreadyExists() {
        RenExceptionTestSupport.installMessageSource();
        TenantDao tenantDao = mock(TenantDao.class);
        when(tenantDao.selectOne(any())).thenReturn(activeTenant(11L));
        TenantInvitationServiceImpl service = service(
                tenantDao, mock(SysUserDao.class), mock(TenantMembershipService.class));

        RenException error = assertThrows(RenException.class,
                () -> service.createOwnerInvite("tenant-a", "alice", 1L));

        assertEquals(ErrorCode.TENANT_OWNER_CONFLICT, error.getCode());
    }

    @Test
    void ownerCannotProbeAnotherSpacesDisabledAccountThroughInviteErrors() {
        TenantDao tenantDao = mock(TenantDao.class);
        SysUserDao userDao = mock(SysUserDao.class);
        TenantInviteDao inviteDao = mock(TenantInviteDao.class);
        when(tenantDao.selectOne(any())).thenReturn(activeTenant(5L));
        SysUserEntity disabled = user();
        disabled.setStatus(0);
        when(userDao.selectOne(any())).thenReturn(disabled);
        when(inviteDao.selectList(any())).thenReturn(List.of());
        TenantInvitationServiceImpl service = new TenantInvitationServiceImpl(
                inviteDao, tenantDao, userDao, mock(TenantMembershipService.class),
                mock(TenantScopeService.class), mock(SysUserTokenService.class),
                mock(PlatformAuditService.class));
        CreateTenantInviteDTO dto = new CreateTenantInviteDTO();
        dto.setTarget("alice");
        dto.setTargetType("username");
        dto.setRole("member");

        assertDoesNotThrow(() -> service.create("tenant-a", dto, 1L));
    }

    @Test
    void expiredInvitationCanBeRegeneratedFromItsStoredTargetAndRole() {
        TenantDao tenantDao = mock(TenantDao.class);
        TenantInviteDao inviteDao = mock(TenantInviteDao.class);
        SysUserDao userDao = mock(SysUserDao.class);
        TenantInviteEntity expired = new TenantInviteEntity();
        expired.setId(9L);
        expired.setTenantId("tenant-a");
        expired.setTargetType("username");
        expired.setTarget("alice");
        expired.setRole("admin");
        expired.setStatus(TenantInviteEntity.EXPIRED);
        when(tenantDao.selectOne(any())).thenReturn(activeTenant(5L));
        when(inviteDao.selectOne(any())).thenReturn(expired);
        when(inviteDao.selectList(any())).thenReturn(List.of());
        when(userDao.selectOne(any())).thenReturn(null);
        TenantInvitationServiceImpl service = new TenantInvitationServiceImpl(
                inviteDao, tenantDao, userDao, mock(TenantMembershipService.class),
                mock(TenantScopeService.class), mock(SysUserTokenService.class),
                mock(PlatformAuditService.class));

        service.resend("tenant-a", 9L, 7L);

        ArgumentCaptor<TenantInviteEntity> created = ArgumentCaptor.forClass(TenantInviteEntity.class);
        verify(inviteDao).insert(created.capture());
        assertEquals("alice", created.getValue().getTarget());
        assertEquals("admin", created.getValue().getRole());
        assertEquals(TenantInviteEntity.PENDING, created.getValue().getStatus());
    }

    private TenantInvitationServiceImpl service(TenantDao tenantDao, SysUserDao userDao,
            TenantMembershipService membershipService) {
        return new TenantInvitationServiceImpl(
                mock(TenantInviteDao.class), tenantDao, userDao, membershipService,
                mock(TenantScopeService.class), mock(SysUserTokenService.class),
                mock(PlatformAuditService.class));
    }

    private TenantEntity activeTenant(Long ownerUserId) {
        TenantEntity tenant = new TenantEntity();
        tenant.setId("tenant-a");
        tenant.setName("Tenant A");
        tenant.setStatus(1);
        tenant.setOwnerUserId(ownerUserId);
        return tenant;
    }

    private SysUserEntity user() {
        SysUserEntity user = new SysUserEntity();
        user.setId(11L);
        user.setUsername("alice");
        user.setStatus(1);
        return user;
    }
}
