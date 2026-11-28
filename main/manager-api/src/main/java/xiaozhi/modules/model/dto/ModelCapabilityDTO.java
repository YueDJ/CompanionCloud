package xiaozhi.modules.model.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "空间可使用的一类模型能力")
public class ModelCapabilityDTO {

    @Schema(description = "稳定的能力编码", example = "conversation")
    private String capability;

    @Schema(description = "对应的模型类型", example = "LLM")
    private String modelType;

    @Schema(description = "配置人格时是否建议必选")
    private boolean required;

    @Schema(description = "平台已开放给空间的模型")
    private List<ModelCatalogOptionDTO> models;
}
