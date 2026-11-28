package xiaozhi.modules.tenant.service.impl;

import static xiaozhi.modules.tenant.entity.TenantDeleteArtifactEntity.DELETED;
import static xiaozhi.modules.tenant.entity.TenantDeleteJobEntity.COMPLETED;
import static xiaozhi.modules.tenant.entity.TenantDeleteJobEntity.FAILED;
import static xiaozhi.modules.tenant.entity.TenantDeleteJobEntity.PENDING;
import static xiaozhi.modules.tenant.entity.TenantDeleteJobEntity.RETRY;
import static xiaozhi.modules.tenant.entity.TenantDeleteJobEntity.REJECTED;
import static xiaozhi.modules.tenant.entity.TenantDeleteJobEntity.RUNNING;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;

import lombok.extern.slf4j.Slf4j;
import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.redis.RedisKeys;
import xiaozhi.common.redis.RedisUtils;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.common.utils.JsonUtils;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.knowledge.dto.dataset.DatasetDTO;
import xiaozhi.modules.knowledge.rag.KnowledgeBaseAdapter;
import xiaozhi.modules.knowledge.rag.KnowledgeBaseAdapterFactory;
import xiaozhi.modules.knowledge.service.KnowledgeBaseService;
import xiaozhi.modules.platform.service.PlatformAdminService;
import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.dao.TenantDeleteArtifactDao;
import xiaozhi.modules.tenant.dao.TenantDeleteJobDao;
import xiaozhi.modules.tenant.entity.TenantDeleteArtifactEntity;
import xiaozhi.modules.tenant.entity.TenantDeleteJobEntity;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.entity.TenantMemberEntity;
import xiaozhi.modules.tenant.enums.TenantRole;
import xiaozhi.modules.tenant.service.TenantDeletionService;
import xiaozhi.modules.tenant.service.TenantDeletionRetryPolicy;
import xiaozhi.modules.tenant.service.TenantMembershipService;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.modules.tenant.vo.TenantDeletionStatusVO;

@Slf4j
@Service
public class TenantDeletionServiceImpl implements TenantDeletionService {
    private static final List<String> TENANT_TABLES = List.of(
            "ai_agent_chat_audio",
            "ai_agent_chat_history",
            "ai_agent_chat_title",
            "ai_agent_voice_print",
            "ai_agent_tag_relation",
            "ai_agent_tag",
            "ai_agent_correct_word_mapping",
            "ai_agent_correct_word_item",
            "ai_agent_correct_word_file",
            "ai_device_address_book",
            "ai_device",
            "ai_rag_knowledge_document",
            "ai_rag_dataset",
            "ai_voice_clone",
            "ai_agent");
    private static final List<String> AGENT_TABLES = List.of(
            "ai_agent_plugin_mapping",
            "ai_agent_context_provider",
            "ai_agent_snapshot");

    private final TenantDao tenantDao;
    private final TenantDeleteJobDao jobDao;
    private final TenantDeleteArtifactDao artifactDao;
    private final TenantMembershipService membershipService;
    private final TenantScopeService scopeService;
    private final PlatformAdminService platformAdminService;
    private final PlatformAuditService auditService;
    private final KnowledgeBaseService knowledgeBaseService;
    private final RedisUtils redisUtils;
    private final JdbcTemplate jdbcTemplate;
    private final int coolingDays;
    private final int maxRetries;
    private final int retryDelayMinutes;
    private final Path uploadRoot;

    public TenantDeletionServiceImpl(TenantDao tenantDao, TenantDeleteJobDao jobDao,
            TenantDeleteArtifactDao artifactDao, TenantMembershipService membershipService,
            TenantScopeService scopeService, PlatformAdminService platformAdminService,
            PlatformAuditService auditService, KnowledgeBaseService knowledgeBaseService,
            RedisUtils redisUtils, JdbcTemplate jdbcTemplate,
            @Value("${companion.tenant.delete-cooling-days:7}") int coolingDays,
            @Value("${companion.delete.max-retries:5}") int maxRetries,
            @Value("${companion.delete.retry-delay-minutes:5}") int retryDelayMinutes,
            @Value("${companion.storage.upload-root:uploadfile}") String uploadRoot) {
        this.tenantDao = tenantDao;
        this.jobDao = jobDao;
        this.artifactDao = artifactDao;
        this.membershipService = membershipService;
        this.scopeService = scopeService;
        this.platformAdminService = platformAdminService;
        this.auditService = auditService;
        this.knowledgeBaseService = knowledgeBaseService;
        this.redisUtils = redisUtils;
        this.jdbcTemplate = jdbcTemplate;
        this.coolingDays = Math.max(0, coolingDays);
        this.maxRetries = Math.max(1, maxRetries);
        this.retryDelayMinutes = Math.max(1, retryDelayMinutes);
        this.uploadRoot = Paths.get(uploadRoot).toAbsolutePath().normalize();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TenantDeletionStatusVO requestCurrentTenantDeletion(String reason) {
        String tenantId = scopeService.requireCurrentScope().getTenantId();
        TenantScopeVO scope = scopeService.requireCurrentScope();
        if (TenantScopeVO.PLATFORM_SCOPE.equals(scope.getScopeType())) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }
        TenantEntity tenant = requireTenant(tenantId);
        TenantMemberEntity owner = membershipService.requireActive(tenantId, SecurityUser.getUserId());
        if (!TenantRole.OWNER.value().equals(owner.getRole())
                || !Objects.equals(tenant.getOwnerUserId(), owner.getUserId())
                || !Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_OWNER_CONFLICT);
        }
        Date now = new Date();
        tenant.setStatus(2);
        tenant.setDeleteRequestedAt(now);
        tenant.setDeleteRequestedBy(SecurityUser.getUserId());
        tenant.setDeleteAfter(Date.from(Instant.now().plus(coolingDays, ChronoUnit.DAYS)));
        tenant.setUpdateDate(now);
        tenantDao.updateById(tenant);
        scopeService.invalidateTenant(tenantId);

        TenantDeleteJobEntity job = new TenantDeleteJobEntity();
        job.setTenantId(tenantId);
        job.setStatus(PENDING);
        job.setRetryCount(0);
        job.setNextRetryAt(tenant.getDeleteAfter());
        job.setCurrentStep("cooling");
        job.setCreatedAt(now);
        job.setUpdatedAt(now);
        jobDao.insert(job);
        auditService.requireRecord("TENANT_DELETE_REQUEST", tenantId, "success",
                Map.of("jobId", job.getId(), "deleteAfter", tenant.getDeleteAfter(),
                        "reason", StringUtils.defaultString(reason)));
        return toStatus(tenant, job);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TenantDeletionStatusVO cancelCurrentTenantDeletion() {
        TenantScopeVO scope = scopeService.requireCurrentScope();
        String tenantId = scope.getTenantId();
        TenantEntity tenant = requireTenant(tenantId);
        TenantMemberEntity owner = membershipService.requireActive(tenantId, SecurityUser.getUserId());
        if (!TenantRole.OWNER.value().equals(owner.getRole())
                || !Objects.equals(owner.getUserId(), tenant.getOwnerUserId())) {
            throw new RenException(ErrorCode.TENANT_OWNER_CONFLICT);
        }
        if (!Integer.valueOf(2).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        TenantDeleteJobEntity job = latestJob(tenantId);
        if (job == null || !PENDING.equals(job.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT, "删除任务已经启动，不能取消");
        }
        job.setStatus(FAILED);
        job.setLastError("cancelled-before-delete");
        job.setUpdatedAt(new Date());
        jobDao.updateById(job);
        tenant.setStatus(1);
        tenant.setDeleteRequestedAt(null);
        tenant.setDeleteRequestedBy(null);
        tenant.setDeleteAfter(null);
        tenant.setUpdateDate(new Date());
        tenantDao.updateById(tenant);
        auditService.requireRecord("TENANT_DELETE_CANCEL", tenantId, "success",
                Map.of("jobId", job.getId()));
        return toStatus(tenant, job);
    }

    @Override
    public TenantDeletionStatusVO currentDeletionStatus() {
        String tenantId = scopeService.requireCurrentScope().getTenantId();
        TenantEntity tenant = requireTenant(tenantId);
        return toStatus(tenant, latestJob(tenantId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approve(String tenantId) {
        platformAdminService.requirePlatformAdmin();
        TenantEntity tenant = requireTenant(tenantId);
        if (!Integer.valueOf(2).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        TenantDeleteJobEntity job = latestJob(tenantId);
        if (job == null || !PENDING.equals(job.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        Date now = new Date();
        tenant.setDeleteApprovedAt(now);
        tenant.setDeleteApprovedBy(SecurityUser.getUserId());
        tenant.setDeleteAfter(now);
        tenant.setUpdateDate(now);
        tenantDao.updateById(tenant);
        job.setNextRetryAt(now);
        job.setUpdatedAt(now);
        jobDao.updateById(job);
        auditService.requireRecord("TENANT_DELETE_APPROVE", tenantId, "success",
                Map.of("jobId", job.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reject(String tenantId, String reason) {
        platformAdminService.requirePlatformAdmin();
        TenantEntity tenant = requireTenant(tenantId);
        if (!Integer.valueOf(2).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        TenantDeleteJobEntity job = jobDao.selectOne(
                new LambdaQueryWrapper<TenantDeleteJobEntity>()
                        .eq(TenantDeleteJobEntity::getTenantId, tenantId)
                        .eq(TenantDeleteJobEntity::getStatus, PENDING)
                        .orderByDesc(TenantDeleteJobEntity::getCreatedAt)
                        .last("LIMIT 1"));
        if (job == null) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT,
                    "删除任务已经开始，不能驳回");
        }
        Date now = new Date();
        job.setStatus(REJECTED);
        job.setCurrentStep("rejected");
        job.setNextRetryAt(null);
        job.setLastError(StringUtils.abbreviate(reason, 1000));
        job.setUpdatedAt(now);
        int rejected = jobDao.update(null, new UpdateWrapper<TenantDeleteJobEntity>()
                .set("status", REJECTED)
                .set("current_step", "rejected")
                .set("next_retry_at", null)
                .set("last_error", StringUtils.abbreviate(reason, 1000))
                .set("updated_at", now)
                .eq("id", job.getId())
                .eq("status", PENDING));
        if (rejected == 0) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT,
                    "删除任务已经开始，不能驳回");
        }

        tenant.setStatus(1);
        tenant.setDeleteRequestedAt(null);
        tenant.setDeleteRequestedBy(null);
        tenant.setDeleteApprovedAt(null);
        tenant.setDeleteApprovedBy(null);
        tenant.setDeleteAfter(null);
        tenant.setUpdateDate(now);
        int tenantUpdated = tenantDao.update(null, new UpdateWrapper<TenantEntity>()
                .set("status", 1)
                .set("delete_requested_at", null)
                .set("delete_requested_by", null)
                .set("delete_approved_at", null)
                .set("delete_approved_by", null)
                .set("delete_after", null)
                .set("update_date", now)
                .eq("id", tenantId)
                .eq("status", 2));
        if (tenantUpdated == 0) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT,
                    "空间删除状态已变化");
        }

        auditService.requireRecord("TENANT_DELETE_REJECT", tenantId, "success",
                Map.of("jobId", job.getId(),
                        "reason", StringUtils.defaultString(reason)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void platformRequest(String tenantId) {
        platformAdminService.requirePlatformAdmin();
        TenantEntity tenant = requireTenant(tenantId);
        if (Integer.valueOf(4).equals(tenant.getStatus())) {
            return;
        }
        if (!Integer.valueOf(2).equals(tenant.getStatus())) {
            Date now = new Date();
            tenant.setStatus(2);
            tenant.setDeleteRequestedAt(now);
            tenant.setDeleteRequestedBy(SecurityUser.getUserId());
            tenant.setDeleteApprovedAt(now);
            tenant.setDeleteApprovedBy(SecurityUser.getUserId());
            tenant.setDeleteAfter(now);
            tenant.setUpdateDate(now);
            tenantDao.updateById(tenant);
            TenantDeleteJobEntity job = new TenantDeleteJobEntity();
            job.setTenantId(tenantId);
            job.setStatus(PENDING);
            job.setCurrentStep("queued");
            job.setRetryCount(0);
            job.setNextRetryAt(now);
            job.setCreatedAt(now);
            job.setUpdatedAt(now);
            jobDao.insert(job);
        } else if (latestJob(tenantId) == null) {
            Date now = new Date();
            TenantDeleteJobEntity job = new TenantDeleteJobEntity();
            job.setTenantId(tenantId);
            job.setStatus(PENDING);
            job.setCurrentStep("queued");
            job.setRetryCount(0);
            job.setNextRetryAt(now);
            job.setCreatedAt(now);
            job.setUpdatedAt(now);
            jobDao.insert(job);
        }
        scopeService.invalidateTenant(tenantId);
        auditService.requireRecord("PLATFORM_TENANT_DELETE_REQUEST", tenantId, "success", Map.of());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void retry(Long jobId) {
        platformAdminService.requirePlatformAdmin();
        TenantDeleteJobEntity job = jobDao.selectById(jobId);
        if (job == null || COMPLETED.equals(job.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        TenantEntity tenant = requireTenant(job.getTenantId());
        if (!Integer.valueOf(2).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT,
                    "仅待删除空间的任务可以重试");
        }
        job.setStatus(RETRY);
        job.setNextRetryAt(new Date());
        job.setRetryCount(0);
        job.setLastError(null);
        job.setUpdatedAt(new Date());
        jobDao.updateById(job);
        auditService.requireRecord("TENANT_DELETE_RETRY", job.getTenantId(), "success",
                Map.of("jobId", jobId));
    }

    @Override
    public List<TenantDeleteJobEntity> listJobs() {
        platformAdminService.requirePlatformAdmin();
        return jobDao.selectList(new LambdaQueryWrapper<TenantDeleteJobEntity>()
                .orderByDesc(TenantDeleteJobEntity::getCreatedAt));
    }

    @Override
    @Scheduled(fixedDelay = 30000)
    public void processDueJobs() {
        Date now = new Date();
        List<TenantDeleteJobEntity> jobs = jobDao.selectList(
                new LambdaQueryWrapper<TenantDeleteJobEntity>()
                        .in(TenantDeleteJobEntity::getStatus, PENDING, RETRY)
                        .and(query -> query.isNull(TenantDeleteJobEntity::getNextRetryAt)
                                .or().le(TenantDeleteJobEntity::getNextRetryAt, now))
                        .orderByAsc(TenantDeleteJobEntity::getCreatedAt)
                        .last("LIMIT 5"));
        for (TenantDeleteJobEntity job : jobs) {
            int claimed = jobDao.update(null, new LambdaUpdateWrapper<TenantDeleteJobEntity>()
                    .set(TenantDeleteJobEntity::getStatus, RUNNING)
                    .set(TenantDeleteJobEntity::getUpdatedAt, new Date())
                    .eq(TenantDeleteJobEntity::getId, job.getId())
                    .in(TenantDeleteJobEntity::getStatus, PENDING, RETRY));
            if (claimed == 0) {
                continue;
            }
            executeClaimedJob(job.getId());
        }
    }

    private void executeClaimedJob(Long jobId) {
        TenantDeleteJobEntity job = jobDao.selectById(jobId);
        if (job == null) {
            return;
        }
        try {
            TenantEntity tenant = requireTenant(job.getTenantId());
            tenant.setStatus(3);
            tenant.setUpdateDate(new Date());
            tenantDao.updateById(tenant);
            scopeService.invalidateTenant(job.getTenantId());

            setStep(job, "snapshot");
            if (artifactDao.selectCount(new LambdaQueryWrapper<TenantDeleteArtifactEntity>()
                    .eq(TenantDeleteArtifactEntity::getJobId, jobId)) == 0) {
                snapshotResources(job);
            }

            setStep(job, "ragflow");
            cleanupRagFlow(job);
            setStep(job, "voice-provider");
            cleanupVoiceProviders(job);
            setStep(job, "files");
            cleanupFiles(job);
            setStep(job, "redis");
            cleanupRedis(job);
            setStep(job, "database");
            cleanupDatabase(job);
            setStep(job, "finalize");

            Date now = new Date();
            tenant.setStatus(4);
            tenant.setDeleteCompletedAt(now);
            tenant.setUpdateDate(now);
            tenantDao.updateById(tenant);
            job.setStatus(COMPLETED);
            job.setCurrentStep("completed");
            job.setLastError(null);
            job.setUpdatedAt(now);
            jobDao.updateById(job);
            try {
                auditService.record("TENANT_DELETE_COMPLETE", SecurityUser.getUserId(), "system",
                        "platform", job.getTenantId(), "success", Map.of("jobId", jobId));
            } catch (RuntimeException auditFailure) {
                // External resources are already gone and the job tombstone is authoritative.
                // Preserve completion while making the audit failure visible to operations.
                log.error("Deletion completed but completion audit failed: jobId={}", jobId,
                        auditFailure);
            }
        } catch (Exception exception) {
            log.error("Tenant deletion job failed: jobId={}, tenantId={}",
                    jobId, job.getTenantId(), exception);
            markFailedOrRetry(job, exception);
        }
    }

    private void snapshotResources(TenantDeleteJobEntity job) {
        String tenantId = job.getTenantId();
        Map<String, Object> counts = new LinkedHashMap<>();
        for (String table : TENANT_TABLES) {
            List<String> ids = jdbcTemplate.queryForList(
                    "SELECT id FROM `" + table + "` WHERE tenant_id = ?", String.class, tenantId);
            counts.put(table, ids.size());
            for (String id : ids) {
                addArtifact(job, "DB:" + table, id, tenantId,
                        JsonUtils.toJsonString(Map.of("table", table, "id", id)));
            }
        }

        List<String> agentIds = jdbcTemplate.queryForList(
                "SELECT id FROM ai_agent WHERE tenant_id = ?", String.class, tenantId);
        for (String table : AGENT_TABLES) {
            if (agentIds.isEmpty()) {
                counts.put(table, 0);
                continue;
            }
            String placeholders = String.join(",", agentIds.stream().map(ignored -> "?").toList());
            List<String> ids = jdbcTemplate.queryForList(
                    "SELECT id FROM `" + table + "` WHERE agent_id IN (" + placeholders + ")",
                    String.class, agentIds.toArray());
            counts.put(table, ids.size());
            for (String id : ids) {
                addArtifact(job, "DB:" + table, id, tenantId,
                        JsonUtils.toJsonString(Map.of("table", table, "id", id,
                                "agentIds", agentIds)));
            }
        }

        List<Map<String, Object>> datasets = jdbcTemplate.queryForList(
                "SELECT id, dataset_id, rag_model_id FROM ai_rag_dataset WHERE tenant_id = ?",
                tenantId);
        for (Map<String, Object> dataset : datasets) {
            String datasetId = Objects.toString(dataset.get("dataset_id"), null);
            if (StringUtils.isNotBlank(datasetId)) {
                addArtifact(job, "RAGFLOW_DATASET", datasetId, tenantId,
                        JsonUtils.toJsonString(Map.of("datasetId", datasetId,
                                "ragModelId", Objects.toString(dataset.get("rag_model_id"), ""))));
            }
        }
        List<Map<String, Object>> voices = jdbcTemplate.queryForList(
                "SELECT id, model_id, voice_id FROM ai_voice_clone WHERE tenant_id = ?", tenantId);
        for (Map<String, Object> voice : voices) {
            String voiceId = Objects.toString(voice.get("voice_id"), null);
            if (StringUtils.isNotBlank(voiceId)) {
                addArtifact(job, "VOICE_PROVIDER", voiceId, tenantId,
                        JsonUtils.toJsonString(Map.of("modelId",
                                Objects.toString(voice.get("model_id"), ""), "voiceId", voiceId)));
            }
        }

        List<String> redisKeys = new ArrayList<>();
        redisKeys.add(RedisKeys.getAddressBookKey(tenantId));
        for (String agentId : agentIds) {
            redisKeys.add(RedisKeys.getAgentDeviceCountById(agentId));
            redisKeys.add(RedisKeys.getAgentDeviceLastConnectedAtById(agentId));
        }
        for (Map<String, Object> dataset : datasets) {
            String id = Objects.toString(dataset.get("id"), null);
            if (StringUtils.isNotBlank(id)) {
                redisKeys.add(RedisKeys.getKnowledgeBaseCacheKey(id));
            }
        }
        List<Map<String, Object>> devices = jdbcTemplate.queryForList(
                "SELECT id FROM ai_device WHERE tenant_id = ?", tenantId);
        for (Map<String, Object> device : devices) {
            String id = Objects.toString(device.get("id"), null);
            if (StringUtils.isNotBlank(id)) {
                redisKeys.add(RedisKeys.getOtaDeviceActivationInfo(id));
            }
        }
        Set<String> tenantAudioIds = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT id FROM ai_agent_chat_audio WHERE tenant_id = ?", String.class, tenantId));
        collectRedisKeysByValue(redisKeys, "agent:audio:id:*", tenantAudioIds);

        Set<String> tenantVoiceIds = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT id FROM ai_voice_clone WHERE tenant_id = ?", String.class, tenantId));
        collectRedisKeysByValue(redisKeys, "voiceClone:audio:id:*", tenantVoiceIds);
        for (String voiceId : jdbcTemplate.queryForList(
                "SELECT voice_id FROM ai_voice_clone WHERE tenant_id = ?", String.class, tenantId)) {
            if (StringUtils.isNotBlank(voiceId)) {
                redisKeys.add(RedisKeys.getTimbreNameById(voiceId));
            }
        }

        Set<String> tenantDeviceIds = Set.copyOf(jdbcTemplate.queryForList(
                "SELECT id FROM ai_device WHERE tenant_id = ?", String.class, tenantId));
        collectRedisKeysByValue(redisKeys, "ota:activation:code:*", tenantDeviceIds);

        for (String key : redisUtils.scan("agent:chat:history:*")) {
            Object value = redisUtils.get(key);
            if (value instanceof String text && agentIds.stream()
                    .anyMatch(agentId -> text.startsWith(agentId + ":"))) {
                redisKeys.add(key);
            }
        }
        counts.put("redis", redisKeys.size());
        for (String key : redisKeys) {
            addArtifact(job, "REDIS", key, tenantId, JsonUtils.toJsonString(Map.of("key", key)));
        }
        List<Path> tenantDirectories = tenantUploadDirectories(tenantId);
        counts.put("files", tenantDirectories.size());
        for (Path directory : tenantDirectories) {
            String relative = uploadRoot.relativize(directory).toString().replace('\\', '/');
            addArtifact(job, "FILE_DIRECTORY", relative, tenantId,
                    JsonUtils.toJsonString(Map.of("path", directory.toString())));
        }
        job.setResourceCounts(JsonUtils.toJsonString(counts));
        job.setUpdatedAt(new Date());
        jobDao.updateById(job);
    }

    private void cleanupRagFlow(TenantDeleteJobEntity job) {
        List<TenantDeleteArtifactEntity> artifacts = pendingArtifacts(job, "RAGFLOW_DATASET");
        for (TenantDeleteArtifactEntity artifact : artifacts) {
            incrementAttempt(artifact);
            try {
                TenantContext.runAsSystem(() -> {
                    Map<String, Object> config = knowledgeBaseService
                            .getRAGConfigByDatasetId(artifact.getResourceId());
                    KnowledgeBaseAdapter adapter = KnowledgeBaseAdapterFactory.getAdapter(
                            Objects.toString(config.get("type")), config);
                    adapter.deleteDataset(DatasetDTO.BatchIdReq.builder()
                            .ids(List.of(artifact.getResourceId())).build());
                });
                markArtifact(artifact, DELETED, null);
            } catch (Exception exception) {
                markArtifact(artifact, FAILED, exception.getMessage());
                throw new IllegalStateException(
                        "RAGFlow dataset cleanup failed: " + artifact.getResourceId(), exception);
            }
        }
    }

    private void cleanupVoiceProviders(TenantDeleteJobEntity job) {
        List<TenantDeleteArtifactEntity> artifacts = pendingArtifacts(job, "VOICE_PROVIDER");
        if (artifacts.isEmpty()) {
            return;
        }
        for (TenantDeleteArtifactEntity artifact : artifacts) {
            incrementAttempt(artifact);
            markArtifact(artifact, FAILED,
                    "provider delete adapter is not configured; locator retained for retry");
        }
        throw new IllegalStateException(
                "外部声音供应商删除适配器未配置；资源定位已保留，禁止提前删除本地映射");
    }

    private void cleanupRedis(TenantDeleteJobEntity job) {
        for (TenantDeleteArtifactEntity artifact : pendingArtifacts(job, "REDIS")) {
            incrementAttempt(artifact);
            try {
                redisUtils.delete(artifact.getResourceId());
                markArtifact(artifact, DELETED, null);
            } catch (Exception exception) {
                markArtifact(artifact, FAILED, exception.getMessage());
                throw new IllegalStateException("Redis cleanup failed: " + artifact.getResourceId(),
                        exception);
            }
        }
    }

    private void cleanupFiles(TenantDeleteJobEntity job) {
        for (TenantDeleteArtifactEntity artifact : pendingArtifacts(job, "FILE_DIRECTORY")) {
            incrementAttempt(artifact);
            try {
                Path target = uploadRoot.resolve(artifact.getResourceId()).normalize();
                if (!target.startsWith(uploadRoot) || target.equals(uploadRoot)) {
                    throw new IOException("unsafe upload path");
                }
                if (Files.exists(target)) {
                    try (var paths = Files.walk(target)) {
                        for (Path path : paths.sorted((left, right) -> right.compareTo(left)).toList()) {
                            Files.deleteIfExists(path);
                        }
                    }
                }
                markArtifact(artifact, DELETED, null);
            } catch (Exception exception) {
                markArtifact(artifact, FAILED, exception.getMessage());
                throw new IllegalStateException("File cleanup failed: " + artifact.getResourceId(),
                        exception);
            }
        }
    }

    private void cleanupDatabase(TenantDeleteJobEntity job) {
        String tenantId = job.getTenantId();
        for (String table : TENANT_TABLES) {
            if ("ai_agent".equals(table)) {
                continue;
            }
            jdbcTemplate.update("DELETE FROM `" + table + "` WHERE tenant_id = ?", tenantId);
            markTableArtifacts(job, table, DELETED, null);
        }
        List<String> agentIds = jdbcTemplate.queryForList(
                "SELECT id FROM ai_agent WHERE tenant_id = ?", String.class, tenantId);
        for (String table : AGENT_TABLES) {
            if (!agentIds.isEmpty()) {
                String placeholders = String.join(",", agentIds.stream().map(ignored -> "?").toList());
                jdbcTemplate.update("DELETE FROM `" + table + "` WHERE agent_id IN (" + placeholders + ")",
                        agentIds.toArray());
            }
            markTableArtifacts(job, table, DELETED, null);
        }
        jdbcTemplate.update("DELETE FROM ai_agent WHERE tenant_id = ?", tenantId);
        markTableArtifacts(job, "ai_agent", DELETED, null);
        jdbcTemplate.update("DELETE FROM sys_tenant_invite WHERE tenant_id = ?", tenantId);
        jdbcTemplate.update("DELETE FROM sys_tenant_member WHERE tenant_id = ?", tenantId);
    }

    private void addArtifact(TenantDeleteJobEntity job, String type, String resourceId,
            String tenantId, String locator) {
        Long count = artifactDao.selectCount(new LambdaQueryWrapper<TenantDeleteArtifactEntity>()
                .eq(TenantDeleteArtifactEntity::getJobId, job.getId())
                .eq(TenantDeleteArtifactEntity::getResourceType, type)
                .eq(TenantDeleteArtifactEntity::getResourceId, resourceId));
        if (count > 0) {
            return;
        }
        TenantDeleteArtifactEntity artifact = new TenantDeleteArtifactEntity();
        artifact.setJobId(job.getId());
        artifact.setResourceType(type);
        artifact.setResourceId(resourceId);
        artifact.setTenantId(tenantId);
        artifact.setLocator(locator);
        artifact.setStatus(PENDING);
        artifact.setAttempts(0);
        artifact.setCreatedAt(new Date());
        artifact.setUpdatedAt(new Date());
        artifactDao.insert(artifact);
    }

    private List<TenantDeleteArtifactEntity> pendingArtifacts(TenantDeleteJobEntity job, String type) {
        return artifactDao.selectList(new LambdaQueryWrapper<TenantDeleteArtifactEntity>()
                .eq(TenantDeleteArtifactEntity::getJobId, job.getId())
                .eq(TenantDeleteArtifactEntity::getResourceType, type)
                .in(TenantDeleteArtifactEntity::getStatus,
                        TenantDeleteArtifactEntity.PENDING, TenantDeleteArtifactEntity.FAILED));
    }

    private void markTableArtifacts(TenantDeleteJobEntity job, String table, String status, String error) {
        List<TenantDeleteArtifactEntity> artifacts = artifactDao.selectList(
                new LambdaQueryWrapper<TenantDeleteArtifactEntity>()
                        .eq(TenantDeleteArtifactEntity::getJobId, job.getId())
                        .eq(TenantDeleteArtifactEntity::getResourceType, "DB:" + table)
                        .ne(TenantDeleteArtifactEntity::getStatus, DELETED));
        for (TenantDeleteArtifactEntity artifact : artifacts) {
            markArtifact(artifact, status, error);
        }
    }

    private void incrementAttempt(TenantDeleteArtifactEntity artifact) {
        artifact.setAttempts((artifact.getAttempts() == null ? 0 : artifact.getAttempts()) + 1);
        artifact.setUpdatedAt(new Date());
        artifactDao.updateById(artifact);
    }

    private void markArtifact(TenantDeleteArtifactEntity artifact, String status, String error) {
        artifact.setStatus(status);
        artifact.setLastError(StringUtils.abbreviate(error, 1000));
        artifact.setUpdatedAt(new Date());
        artifact.setAttempts((artifact.getAttempts() == null ? 0 : artifact.getAttempts()) + 1);
        artifactDao.updateById(artifact);
    }

    private void markFailedOrRetry(TenantDeleteJobEntity job, Exception exception) {
        TenantEntity tenant = tenantDao.selectById(job.getTenantId());
        TenantDeletionRetryPolicy.Decision decision = TenantDeletionRetryPolicy.afterFailure(
                job.getRetryCount() == null ? 0 : job.getRetryCount(),
                maxRetries, retryDelayMinutes, Instant.now());
        job.setRetryCount(decision.retryCount());
        job.setLastError(StringUtils.abbreviate(exception.getMessage(), 1000));
        job.setUpdatedAt(new Date());
        if (tenant != null && Integer.valueOf(3).equals(tenant.getStatus())) {
            tenant.setStatus(2);
            tenant.setUpdateDate(new Date());
            tenantDao.updateById(tenant);
        }
        if (TenantDeleteJobEntity.FAILED.equals(decision.status())) {
            job.setStatus(FAILED);
            job.setNextRetryAt(null);
        } else {
            job.setStatus(RETRY);
            job.setNextRetryAt(Date.from(decision.nextRetryAt()));
        }
        jobDao.updateById(job);
        auditService.record("TENANT_DELETE_FAILURE", SecurityUser.getUserId(), "system",
                "platform", job.getTenantId(), job.getStatus(),
                Map.of("jobId", job.getId(), "error", StringUtils.defaultString(exception.getMessage())));
    }

    private void setStep(TenantDeleteJobEntity job, String step) {
        job.setCurrentStep(step);
        job.setStatus(RUNNING);
        job.setUpdatedAt(new Date());
        jobDao.updateById(job);
    }

    private TenantDeleteJobEntity latestJob(String tenantId) {
        TenantDeleteJobEntity job = jobDao.selectOne(new LambdaQueryWrapper<TenantDeleteJobEntity>()
                .eq(TenantDeleteJobEntity::getTenantId, tenantId)
                .orderByDesc(TenantDeleteJobEntity::getCreatedAt)
                .last("LIMIT 1"));
        return job;
    }

    private TenantEntity requireTenant(String tenantId) {
        TenantEntity tenant = tenantDao.selectById(tenantId);
        if (tenant == null) {
            throw new RenException(ErrorCode.TENANT_NOT_FOUND);
        }
        return tenant;
    }

    private List<Path> tenantUploadDirectories(String tenantId) {
        if (!tenantId.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new IllegalArgumentException("Unsafe tenant id for file locator");
        }
        List<Path> candidates = List.of(
                uploadRoot.resolve(tenantId).normalize(),
                uploadRoot.resolve("tenant").resolve(tenantId).normalize());
        return candidates.stream()
                .filter(path -> path.startsWith(uploadRoot) && !path.equals(uploadRoot))
                .filter(Files::exists)
                .toList();
    }

    private void collectRedisKeysByValue(List<String> target, String pattern, Set<String> ownedIds) {
        if (ownedIds.isEmpty()) {
            return;
        }
        for (String key : redisUtils.scan(pattern)) {
            Object value = redisUtils.get(key);
            if (value != null && ownedIds.contains(String.valueOf(value))) {
                target.add(key);
            }
        }
    }

    private TenantDeletionStatusVO toStatus(TenantEntity tenant, TenantDeleteJobEntity job) {
        TenantDeletionStatusVO vo = new TenantDeletionStatusVO();
        vo.setTenantId(tenant.getId());
        vo.setTenantStatus(tenant.getStatus());
        vo.setDeleteAfter(tenant.getDeleteAfter());
        vo.setDeleteCompletedAt(tenant.getDeleteCompletedAt());
        if (job != null) {
            vo.setJobId(job.getId());
            vo.setJobStatus(job.getStatus());
            vo.setCurrentStep(job.getCurrentStep());
            vo.setResourceCounts(job.getResourceCounts());
            vo.setLastError(job.getLastError());
            vo.setRetryCount(job.getRetryCount());
            vo.setNextRetryAt(job.getNextRetryAt());
        }
        return vo;
    }
}
