package xiaozhi.modules.tenant.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Date;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.redis.RedisUtils;
import xiaozhi.modules.knowledge.service.KnowledgeBaseService;
import xiaozhi.modules.platform.service.PlatformAdminService;
import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.dao.TenantDeleteArtifactDao;
import xiaozhi.modules.tenant.dao.TenantDeleteJobDao;
import xiaozhi.modules.tenant.entity.TenantDeleteJobEntity;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.service.TenantMembershipService;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.testsupport.RenExceptionTestSupport;

class TenantDeletionRejectTest {

    @Test
    void platformRejectRestoresTenantAndClosesPendingJob() {
        Fixture fixture = fixture(TenantDeleteJobEntity.PENDING);

        fixture.service.reject("tenant-a", "owner requested cancellation");

        assertEquals(1, fixture.tenant.getStatus());
        assertNull(fixture.tenant.getDeleteRequestedAt());
        assertNull(fixture.tenant.getDeleteAfter());
        assertEquals(TenantDeleteJobEntity.REJECTED, fixture.job.getStatus());
        assertEquals("rejected", fixture.job.getCurrentStep());
        assertNull(fixture.job.getNextRetryAt());
        verify(fixture.auditService).requireRecord(
                org.mockito.ArgumentMatchers.eq("TENANT_DELETE_REJECT"),
                org.mockito.ArgumentMatchers.eq("tenant-a"),
                org.mockito.ArgumentMatchers.eq("success"),
                any());
    }

    @Test
    void rejectFailsAfterDeletionTaskHasStarted() {
        RenExceptionTestSupport.installMessageSource();
        Fixture fixture = fixture(null);

        RenException exception = assertThrows(RenException.class,
                () -> fixture.service.reject("tenant-a", null));

        assertEquals(ErrorCode.TENANT_LIFECYCLE_CONFLICT, exception.getCode());
        verify(fixture.tenantDao, never()).updateById(any(TenantEntity.class));
    }

    private Fixture fixture(String pendingJobStatus) {
        TenantDao tenantDao = mock(TenantDao.class);
        TenantDeleteJobDao jobDao = mock(TenantDeleteJobDao.class);
        TenantDeleteArtifactDao artifactDao = mock(TenantDeleteArtifactDao.class);
        TenantMembershipService membershipService = mock(TenantMembershipService.class);
        TenantScopeService scopeService = mock(TenantScopeService.class);
        PlatformAdminService platformAdminService = mock(PlatformAdminService.class);
        PlatformAuditService auditService = mock(PlatformAuditService.class);
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        RedisUtils redisUtils = mock(RedisUtils.class);
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        TenantDeletionServiceImpl service = new TenantDeletionServiceImpl(
                tenantDao, jobDao, artifactDao, membershipService, scopeService,
                platformAdminService, auditService, knowledgeBaseService, redisUtils,
                jdbcTemplate, 7, 5, 5, "uploadfile");

        TenantEntity tenant = new TenantEntity();
        tenant.setId("tenant-a");
        tenant.setStatus(2);
        tenant.setDeleteRequestedAt(new Date());
        tenant.setDeleteAfter(new Date());
        TenantDeleteJobEntity job = new TenantDeleteJobEntity();
        job.setId(11L);
        job.setTenantId("tenant-a");
        job.setStatus(pendingJobStatus);
        job.setNextRetryAt(new Date());
        when(tenantDao.selectById("tenant-a")).thenReturn(tenant);
        when(jobDao.selectOne(any())).thenReturn(
                TenantDeleteJobEntity.PENDING.equals(pendingJobStatus) ? job : null);
        when(jobDao.update(isNull(), any())).thenReturn(1);
        when(tenantDao.update(any(), any())).thenReturn(1);
        return new Fixture(tenantDao, auditService, service, tenant, job);
    }

    private record Fixture(TenantDao tenantDao, PlatformAuditService auditService,
            TenantDeletionServiceImpl service, TenantEntity tenant, TenantDeleteJobEntity job) {
    }
}
