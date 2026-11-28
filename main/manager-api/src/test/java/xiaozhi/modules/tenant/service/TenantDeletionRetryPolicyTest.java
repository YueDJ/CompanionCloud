package xiaozhi.modules.tenant.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;

import org.junit.jupiter.api.Test;

import xiaozhi.modules.tenant.entity.TenantDeleteJobEntity;

class TenantDeletionRetryPolicyTest {

    @Test
    void failureSchedulesBoundedRetry() {
        Instant now = Instant.parse("2026-11-28T00:00:00Z");
        TenantDeletionRetryPolicy.Decision decision =
                TenantDeletionRetryPolicy.afterFailure(1, 5, 5, now);

        assertEquals(TenantDeleteJobEntity.RETRY, decision.status());
        assertEquals(2, decision.retryCount());
        assertEquals(now.plusSeconds(300), decision.nextRetryAt());
    }

    @Test
    void retryStopsAtConfiguredMaximum() {
        TenantDeletionRetryPolicy.Decision decision =
                TenantDeletionRetryPolicy.afterFailure(4, 5, 5, Instant.now());

        assertEquals(TenantDeleteJobEntity.FAILED, decision.status());
        assertEquals(5, decision.retryCount());
        assertNull(decision.nextRetryAt());
    }
}
