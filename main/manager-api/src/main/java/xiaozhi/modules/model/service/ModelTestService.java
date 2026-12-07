package xiaozhi.modules.model.service;

import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.WebSocketHttpHeaders;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import cn.hutool.json.JSONObject;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import xiaozhi.common.constant.Constant;
import xiaozhi.common.redis.RedisKeys;
import xiaozhi.common.redis.RedisUtils;
import xiaozhi.modules.device.service.DeviceService;
import xiaozhi.modules.knowledge.rag.impl.RAGFlowAdapter;
import xiaozhi.modules.model.dao.ModelConfigDao;
import xiaozhi.modules.model.dto.ModelTestRequestDTO;
import xiaozhi.modules.model.dto.ModelTestResultVO;
import xiaozhi.modules.model.entity.ModelConfigEntity;
import xiaozhi.modules.sys.dto.ModelTestActionPayloadDTO;
import xiaozhi.modules.sys.service.SysParamsService;
import xiaozhi.modules.sys.utils.WebSocketClientManager;

/**
 * 模型连通性测试。模型配置直接从 DAO 读取，避免 selectById 的掩码结果。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ModelTestService {

    private static final int TIMEOUT_SECONDS = 40;
    private static final int MAX_CONCURRENT = 4;
    /**
     * 服务端最终只处理 16kHz/16bit/单声道 PCM，上限 10 秒：
     * 10s × 32KB/s = 320000 字节 → base64 约 427k 字符；网页端会先转码，所以正常上传不超过
     * 这个量级。压缩音频（M4A/MP3）由服务端 ffmpeg 转码，同样按 10 秒截断。
     * 这里留 900k 字符的上限，是为了在把超长 base64 塞进一条 WebSocket 文本帧（默认 1MB）
     * 之前就拦住：报文超限会直接断链，用户只会看到"无法连接服务端节点"，比明确提示更糟。
     */
    private static final int MAX_AUDIO_BASE64_LENGTH = 900_000;
    private static final String AUDIO_TOO_LONG_MESSAGE = "上传音频过大，请使用 10 秒以内的录音后重新上传";
    private static final String DEFAULT_SUCCESS_MESSAGE = "模型连通正常";
    private static final String DEFAULT_FAILURE_MESSAGE = "模型测试失败，请检查配置与服务状态";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Semaphore SEMAPHORE = new Semaphore(MAX_CONCURRENT);
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread thread = new Thread(r, "model-test-" + UUID.randomUUID());
        thread.setDaemon(true);
        return thread;
    });

    private final ModelConfigDao modelConfigDao;
    private final SysParamsService sysParamsService;
    private final DeviceService deviceService;
    private final RedisUtils redisUtils;

    @PreDestroy
    public void shutdown() {
        EXECUTOR.shutdownNow();
    }

    public ModelTestResultVO test(String id, ModelTestRequestDTO request) {
        long start = System.currentTimeMillis();
        ModelConfigEntity entity = id == null ? null : modelConfigDao.selectById(id);
        if (entity == null) {
            return persist(id, false, "模型配置不存在", start);
        }
        String modelType = StringUtils.defaultString(entity.getModelType()).toLowerCase();
        String audioBase64 = request == null ? null : request.getAudioBase64();
        if (audioBase64 != null && audioBase64.length() > MAX_AUDIO_BASE64_LENGTH) {
            // 截断会在服务端变成"识别不到内容"，让用户误以为上传没生效，这里直接说明原因
            return persist(id, false, AUDIO_TOO_LONG_MESSAGE, start);
        }
        try {
            ModelTestResultVO result;
            if ("rag".equals(modelType)) {
                result = testRag(entity, start);
            } else if ("slm".equals(modelType)) {
                result = ModelTestResultVO.of(false, "该类型暂不支持自动测试", elapsed(start));
            } else {
                result = testByWebSocket(entity, request, modelType, start);
            }
            return persist(id, result.isSuccess(), result.getMessage(), start);
        } catch (Exception e) {
            log.warn("model test failed: type={}, id={}", modelType, id);
            return persist(id, false, DEFAULT_FAILURE_MESSAGE, start);
        }
    }

    private ModelTestResultVO testRag(ModelConfigEntity entity, long start) {
        JSONObject rawConfig = entity.getConfigJson();
        if (rawConfig == null) {
            return ModelTestResultVO.of(false, "知识库配置缺失，请检查配置", elapsed(start));
        }
        try {
            RAGFlowAdapter adapter = new RAGFlowAdapter();
            adapter.initialize(new LinkedHashMap<>(rawConfig));
            boolean ok = adapter.testConnection();
            return ModelTestResultVO.of(ok,
                    ok ? "知识库连接正常" : "知识库连接失败，请检查服务地址与密钥", elapsed(start));
        } catch (Exception e) {
            log.warn("rag test failed: id={}", entity.getId());
            return ModelTestResultVO.of(false, "知识库连接失败，请检查服务地址与密钥", elapsed(start));
        }
    }

    private ModelTestResultVO testByWebSocket(ModelConfigEntity entity, ModelTestRequestDTO request,
            String modelType, long start) {
        if (!SEMAPHORE.tryAcquire()) {
            return ModelTestResultVO.of(false, "当前测试任务较多，请稍后重试", elapsed(start));
        }
        Future<ModelTestResultVO> future = null;
        try {
            future = EXECUTOR.submit(() -> doWebSocketTest(entity, request, modelType, start));
            return future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            if (future != null) {
                future.cancel(true);
            }
            return ModelTestResultVO.of(false, "模型测试超时，请检查服务是否可响应", TIMEOUT_SECONDS * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ModelTestResultVO.of(false, DEFAULT_FAILURE_MESSAGE, elapsed(start));
        } catch (Exception e) {
            log.warn("model test ws failed: id={}", entity.getId());
            return ModelTestResultVO.of(false, DEFAULT_FAILURE_MESSAGE, elapsed(start));
        } finally {
            SEMAPHORE.release();
        }
    }

    private ModelTestResultVO doWebSocketTest(ModelConfigEntity entity, ModelTestRequestDTO request,
            String modelType, long start) {
        String wsText = sysParamsService.getValue(Constant.SERVER_WEBSOCKET, true);
        if (StringUtils.isBlank(wsText)) {
            return ModelTestResultVO.of(false, "服务端节点未配置，请检查服务端连接设置", elapsed(start));
        }
        String targetWs = StringUtils.trimToNull(wsText.split(";")[0]);
        if (targetWs == null) {
            return ModelTestResultVO.of(false, "服务端节点未配置，请检查服务端连接设置", elapsed(start));
        }
        String serverSecret = sysParamsService.getValue(Constant.SERVER_SECRET, true);
        String deviceId = UUID.randomUUID().toString();
        String clientId = UUID.randomUUID().toString();
        String requestId = UUID.randomUUID().toString();
        redisUtils.set(RedisKeys.getTmpRegisterMacKey(deviceId), "true", 300);

        WebSocketHttpHeaders headers = new WebSocketHttpHeaders();
        headers.add("device-id", deviceId);
        headers.add("client-id", clientId);
        try {
            headers.add("authorization", "Bearer " + deviceService.generateWebSocketToken(clientId, deviceId));
        } catch (Exception e) {
            return ModelTestResultVO.of(false, "测试连接建立失败，请稍后重试", elapsed(start));
        }

        JSONObject config = entity.getConfigJson() == null ? new JSONObject() : entity.getConfigJson();
        Map<String, Object> llmConfig = findDefaultLlmConfig();
        ModelTestActionPayloadDTO payload = ModelTestActionPayloadDTO.build(
                serverSecret, requestId, modelType, entity.getModelCode(), entity.getModelName(),
                new LinkedHashMap<>(config), llmConfig,
                request == null ? null : request.getText(),
                request == null ? null : request.getImageBase64(),
                request == null ? null : request.getAudioBase64());

        AtomicReference<JsonNode> response = new AtomicReference<>();
        try (WebSocketClientManager client = new WebSocketClientManager.Builder()
                .connectTimeout(3, TimeUnit.SECONDS)
                .maxSessionDuration(TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .queueCapacity(50)
                .bufferSize(512 * 1024)
                .uri(targetWs)
                .headers(headers)
                .build()) {
            client.sendJson(payload);
            client.listener(text -> {
                if (StringUtils.isBlank(text)) {
                    return false;
                }
                try {
                    JsonNode node = OBJECT_MAPPER.readTree(text);
                    String responseId = node.path("content").path("requestId").asText(null);
                    // 无 requestId 或不匹配的回包全部丢弃，继续等待匹配回包直至超时
                    if (StringUtils.isNotBlank(responseId) && requestId.equals(responseId)) {
                        response.set(node);
                        return true;
                    }
                    return false;
                } catch (Exception e) {
                    return false;
                }
            });
        } catch (TimeoutException e) {
            return ModelTestResultVO.of(false, "模型测试超时，请检查服务是否可响应", TIMEOUT_SECONDS * 1000L);
        } catch (Exception e) {
            return ModelTestResultVO.of(false, "无法连接服务端节点，请检查节点状态", elapsed(start));
        }
        return toResult(response.get(), start);
    }

    private Map<String, Object> findDefaultLlmConfig() {
        try {
            ModelConfigEntity llm = modelConfigDao.selectList(new QueryWrapper<ModelConfigEntity>()
                    .eq("model_type", "llm")
                    .eq("is_default", 1)
                    .last("limit 1"))
                    .stream().findFirst().orElse(null);
            if (llm != null && llm.getConfigJson() != null) {
                return new LinkedHashMap<>(llm.getConfigJson());
            }
        } catch (Exception e) {
            log.warn("load default llm config for test failed");
        }
        return new LinkedHashMap<>();
    }

    private ModelTestResultVO toResult(JsonNode node, long start) {
        if (node == null) {
            return ModelTestResultVO.of(false, DEFAULT_FAILURE_MESSAGE, elapsed(start));
        }
        JsonNode content = node.path("content");
        JsonNode result = content.path("result");
        if (result.isMissingNode() || result.isNull()) {
            return ModelTestResultVO.of(false, DEFAULT_FAILURE_MESSAGE, elapsed(start));
        }
        boolean success = result.path("success").asBoolean(false);
        String message = sanitizeMessage(result.path("message").asText(null), success);
        long latency = result.path("latencyMs").asLong(elapsed(start));
        return ModelTestResultVO.of(success, message, latency > 0 ? latency : elapsed(start));
    }

    /**
     * 结果文案只允许展示给用户；命中密钥/堆栈/内部标识时退化为通用文案。
     */
    private String sanitizeMessage(String raw, boolean success) {
        String fallback = success ? DEFAULT_SUCCESS_MESSAGE : DEFAULT_FAILURE_MESSAGE;
        if (StringUtils.isBlank(raw)) {
            return fallback;
        }
        String message = raw.replaceAll("[\\r\\n\\t]+", " ").trim();
        // 成功文案只做最保守的密钥遮蔽，避免误伤模型回复中的 token=/sk- 等合法文本
        message = message.replaceAll("(?i)Bearer\\s+[A-Za-z0-9._\\-]+", "[已隐藏]");
        message = message.replaceAll("(?i)sk-[A-Za-z0-9._\\-]{4,}", "[已隐藏]");
        if (!success) {
            // 失败文案可能来自 SDK 异常，强制跑全部脱敏规则
            message = message.replaceAll("(?i)(api[_-]?key|access[_-]?token|token|secret|authorization|private[_-]?key)"
                    + "\\s*[:=]\\s*\\S+", "[已隐藏]");
        }
        if (message.length() > 200) {
            message = message.substring(0, 200) + "…";
        }
        if (message.matches("(?i).*(requestid|exception|stacktrace|java\\.|traceback|at\\s+\\S+\\([^)]*\\)).*")) {
            return fallback;
        }
        return message;
    }

    private ModelTestResultVO persist(String id, boolean success, String message, long start) {
        long latency = elapsed(start);
        if (StringUtils.isNotBlank(id)) {
            try {
                ModelConfigEntity update = new ModelConfigEntity();
                update.setId(id);
                update.setLastTestStatus(success ? "pass" : "fail");
                update.setLastTestTime(new Date());
                modelConfigDao.updateById(update);
            } catch (Exception e) {
                log.warn("persist model test status failed: id={}", id);
            }
        }
        return ModelTestResultVO.of(success, sanitizeMessage(message, success), latency);
    }

    private long elapsed(long start) {
        return System.currentTimeMillis() - start;
    }
}
