package xiaozhi.modules.model.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "空间可选择的模型选项")
public class ModelCatalogOptionDTO {

    @Schema(description = "模型ID")
    private String id;

    @Schema(description = "面向空间使用者的展示名称")
    private String label;

    @Schema(description = "是否默认模型")
    private Integer isDefault;
}
