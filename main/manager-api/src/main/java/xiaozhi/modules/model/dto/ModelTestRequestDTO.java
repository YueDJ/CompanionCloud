package xiaozhi.modules.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 模型连通性测试请求。字段均可缺省，缺省时使用服务端内置测试素材。
 */
@Data
@Schema(description = "模型测试输入")
public class ModelTestRequestDTO {

    @Schema(description = "文本输入")
    private String text;

    @Schema(description = "图片 base64")
    private String imageBase64;

    @Schema(description = "音频 base64")
    private String audioBase64;
}
