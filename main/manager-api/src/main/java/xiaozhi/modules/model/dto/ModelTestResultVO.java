package xiaozhi.modules.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 模型连通性测试结果（对外仅暴露展示所需字段）
 */
@Data
@Schema(description = "模型连通性测试结果")
public class ModelTestResultVO {

    @Schema(description = "是否连通成功")
    private boolean success;

    @Schema(description = "可直接展示给用户的简短结果")
    private String message;

    @Schema(description = "耗时毫秒")
    private long latencyMs;

    public static ModelTestResultVO of(boolean success, String message, long latencyMs) {
        ModelTestResultVO result = new ModelTestResultVO();
        result.setSuccess(success);
        result.setMessage(message);
        result.setLatencyMs(latencyMs);
        return result;
    }
}
