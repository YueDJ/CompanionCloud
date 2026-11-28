package xiaozhi.modules.tenant.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.dao.TenantQuotaDao;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.vo.TenantQuotaSnapshot;
import xiaozhi.testsupport.RenExceptionTestSupport;

class TenantQuotaServiceTest {

    @Test
    void agentCreationIsRejectedAtTheLimit() {
        TenantDao tenantDao = mock(TenantDao.class);
        TenantQuotaDao quotaDao = mock(TenantQuotaDao.class);
        when(tenantDao.selectByIdForUpdate("tenant-a")).thenReturn(tenant(10, 2));
        when(quotaDao.countAgents("tenant-a")).thenReturn(2L);
        when(quotaDao.countDevices("tenant-a")).thenReturn(0L);
        TenantQuotaServiceImpl service = new TenantQuotaServiceImpl(tenantDao, quotaDao);

        RenException error = assertThrows(RenException.class,
                () -> service.requireAgentCapacity("tenant-a"));

        assertEquals(ErrorCode.TENANT_AGENT_QUOTA_EXCEEDED, error.getCode());
    }

    @Test
    void companionCreationIsRejectedAtTheLimit() {
        TenantDao tenantDao = mock(TenantDao.class);
        TenantQuotaDao quotaDao = mock(TenantQuotaDao.class);
        when(tenantDao.selectByIdForUpdate("tenant-a")).thenReturn(tenant(2, 10));
        when(quotaDao.countAgents("tenant-a")).thenReturn(0L);
        when(quotaDao.countDevices("tenant-a")).thenReturn(2L);
        TenantQuotaServiceImpl service = new TenantQuotaServiceImpl(tenantDao, quotaDao);

        RenException error = assertThrows(RenException.class,
                () -> service.requireDeviceCapacity("tenant-a"));

        assertEquals(ErrorCode.TENANT_DEVICE_QUOTA_EXCEEDED, error.getCode());
    }

    @Test
    void quotasCanBeRaisedAndSnapshotUsesCurrentUsage() {
        TenantDao tenantDao = mock(TenantDao.class);
        TenantQuotaDao quotaDao = mock(TenantQuotaDao.class);
        when(tenantDao.selectByIdForUpdate("tenant-a")).thenReturn(tenant(2, 2));
        when(quotaDao.countAgents("tenant-a")).thenReturn(2L);
        when(quotaDao.countDevices("tenant-a")).thenReturn(1L);
        TenantQuotaServiceImpl service = new TenantQuotaServiceImpl(tenantDao, quotaDao);

        TenantQuotaSnapshot result = service.updateLimits("tenant-a", 8, 12);

        assertEquals(8, result.maxDevices());
        assertEquals(12, result.maxAgents());
        assertEquals(1, result.deviceCount());
        assertEquals(2, result.agentCount());
        ArgumentCaptor<TenantEntity> updated = ArgumentCaptor.forClass(TenantEntity.class);
        verify(tenantDao).updateById(updated.capture());
        assertTrue("tenant-a".equals(updated.getValue().getId())
                && Integer.valueOf(8).equals(updated.getValue().getMaxDevices())
                && Integer.valueOf(12).equals(updated.getValue().getMaxAgents()));
    }

    @Test
    void quotasCannotBeReducedBelowCurrentUsage() {
        RenExceptionTestSupport.installMessageSource();
        TenantDao tenantDao = mock(TenantDao.class);
        TenantQuotaDao quotaDao = mock(TenantQuotaDao.class);
        when(tenantDao.selectByIdForUpdate("tenant-a")).thenReturn(tenant(10, 10));
        when(quotaDao.countAgents("tenant-a")).thenReturn(2L);
        when(quotaDao.countDevices("tenant-a")).thenReturn(3L);
        TenantQuotaServiceImpl service = new TenantQuotaServiceImpl(tenantDao, quotaDao);

        RenException agents = assertThrows(RenException.class,
                () -> service.updateLimits("tenant-a", 5, 1));
        RenException devices = assertThrows(RenException.class,
                () -> service.updateLimits("tenant-a", 2, 5));

        assertEquals(ErrorCode.TENANT_AGENT_QUOTA_BELOW_USAGE, agents.getCode());
        assertEquals(ErrorCode.TENANT_DEVICE_QUOTA_BELOW_USAGE, devices.getCode());
    }

    @Test
    void platformQuotaCountsRunInExplicitSystemScopeAfterTenantIsLocked() {
        TenantDao tenantDao = mock(TenantDao.class);
        TenantQuotaDao quotaDao = mock(TenantQuotaDao.class);
        AtomicBoolean systemScope = new AtomicBoolean(false);
        when(tenantDao.selectByIdForUpdate("tenant-a")).thenReturn(tenant(10, 10));
        when(quotaDao.countDevices("tenant-a")).thenAnswer(invocation -> {
            systemScope.set(TenantContext.isSystemScope());
            return 1L;
        });
        when(quotaDao.countAgents("tenant-a")).thenAnswer(invocation -> {
            systemScope.set(systemScope.get() && TenantContext.isSystemScope());
            return 2L;
        });
        TenantQuotaServiceImpl service = new TenantQuotaServiceImpl(tenantDao, quotaDao);

        service.updateLimits("tenant-a", 8, 9);

        assertTrue(systemScope.get());
    }

    private TenantEntity tenant(int maxDevices, int maxAgents) {
        TenantEntity tenant = new TenantEntity();
        tenant.setId("tenant-a");
        tenant.setStatus(1);
        tenant.setMaxDevices(maxDevices);
        tenant.setMaxAgents(maxAgents);
        return tenant;
    }
}
