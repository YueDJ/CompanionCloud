package xiaozhi.modules.platform.service;

import java.util.Map;
import java.util.List;

import xiaozhi.modules.platform.entity.PlatformAuditEntity;

public interface PlatformAuditService {
    void requireRecord(String action, String tenantId, String result, Map<String, ?> details);

    void record(String action, Long actorUserId, String actorUsername, String actorRole,
            String tenantId, String result, Map<String, ?> details);

    List<PlatformAuditEntity> listRecent(int limit, String tenantId, String action);
}
