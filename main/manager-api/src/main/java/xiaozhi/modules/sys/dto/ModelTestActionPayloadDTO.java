package xiaozhi.modules.sys.dto;

import java.util.LinkedHashMap;
import java.util.Map;

import lombok.Data;

/**
 * 模型测试的 WS 动作载荷。
 * 不复用 ServerActionEnum，避免普通 emit-action 误触发模型测试。
 */
@Data
public class ModelTestActionPayloadDTO {

    private String type = "server";
    private String action = "model_test";
    private Map<String, Object> content = new LinkedHashMap<>();

    public static ModelTestActionPayloadDTO build(String secret, String requestId,
            String modelType, String modelCode, String modelName, Map<String, Object> config,
            Map<String, Object> llmConfig, String text, String imageBase64, String audioBase64) {
        ModelTestActionPayloadDTO payload = new ModelTestActionPayloadDTO();
        payload.content.put("secret", secret);
        payload.content.put("requestId", requestId);
        payload.content.put("modelType", modelType);
        payload.content.put("modelCode", modelCode);
        payload.content.put("modelName", modelName);
        payload.content.put("config", config == null ? new LinkedHashMap<>() : config);
        payload.content.put("llmConfig", llmConfig == null ? new LinkedHashMap<>() : llmConfig);
        if (text != null) {
            payload.content.put("text", text);
        }
        if (imageBase64 != null) {
            payload.content.put("imageBase64", imageBase64);
        }
        if (audioBase64 != null) {
            payload.content.put("audioBase64", audioBase64);
        }
        return payload;
    }
}
