package xiaozhi.modules.platform.service.impl;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import xiaozhi.modules.platform.dao.PlatformAdminDao;
import xiaozhi.modules.platform.entity.PlatformAdminEntity;
import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.sys.dao.SysUserDao;
import xiaozhi.modules.sys.entity.SysUserEntity;
import xiaozhi.modules.tenant.service.TenantScopeService;

class PlatformAdminLastGuardTest {

    @Test
    void lastActiveAdminCannotBeRemoved() {
        PlatformAdminDao adminDao = mock(PlatformAdminDao.class);
        SysUserDao userDao = mock(SysUserDao.class);
        PlatformAdminEntity admin = activeAdmin(7L);
        when(adminDao.selectList(any())).thenReturn(List.of(admin));
        when(userDao.selectById(7L)).thenReturn(activeUser(7L));
        PlatformAdminServiceImpl service = new PlatformAdminServiceImpl(
                adminDao, userDao, mock(PlatformAuditService.class), mock(TenantScopeService.class));

        assertTrue(service.wouldRemoveLastActiveAdmin(7L));
    }

    @Test
    void anotherActiveAdminAllowsRevocation() {
        PlatformAdminDao adminDao = mock(PlatformAdminDao.class);
        SysUserDao userDao = mock(SysUserDao.class);
        when(adminDao.selectList(any())).thenReturn(List.of(activeAdmin(7L), activeAdmin(8L)));
        when(userDao.selectById(7L)).thenReturn(activeUser(7L));
        when(userDao.selectById(8L)).thenReturn(activeUser(8L));
        PlatformAdminServiceImpl service = new PlatformAdminServiceImpl(
                adminDao, userDao, mock(PlatformAuditService.class), mock(TenantScopeService.class));

        assertFalse(service.wouldRemoveLastActiveAdmin(7L));
    }

    private PlatformAdminEntity activeAdmin(Long userId) {
        PlatformAdminEntity admin = new PlatformAdminEntity();
        admin.setUserId(userId);
        admin.setStatus(PlatformAdminEntity.ACTIVE);
        return admin;
    }

    private SysUserEntity activeUser(Long userId) {
        SysUserEntity user = new SysUserEntity();
        user.setId(userId);
        user.setStatus(1);
        return user;
    }
}
