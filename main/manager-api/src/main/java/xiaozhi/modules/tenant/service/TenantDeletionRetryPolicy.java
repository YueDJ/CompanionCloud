package xiaozhi.modules.tenant.service;

import java.time.Duration;
import java.time.Instant;

import xiaozhi.modules.tenant.entity.TenantDeleteJobEntity;

public final class TenantDeletionRetryPolicy {
    private TenantDeletionRetryPolicy() {
    }

    public record Decision(String status, int retryCount, Instant nextRetryAt) {
    }

    public static Decision afterFailure(int completedRetries, int maxRetries,
            int retryDelayMinutes, Instant now) {
        int nextRetryCount = completedRetries + 1;
        if (nextRetryCount >= Math.max(1, maxRetries)) {
            return new Decision(TenantDeleteJobEntity.FAILED, nextRetryCount, null);
        }
        return new Decision(TenantDeleteJobEntity.RETRY, nextRetryCount,
                now.plus(Duration.ofMinutes(Math.max(1, retryDelayMinutes))));
    }
}
