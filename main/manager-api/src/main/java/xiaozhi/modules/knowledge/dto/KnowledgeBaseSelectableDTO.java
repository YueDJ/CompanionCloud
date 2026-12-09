package xiaozhi.modules.knowledge.dto;

import java.io.Serial;
import java.io.Serializable;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 知识库选择器精简视图（供人格页"知识库"下拉使用）。
 */
@Data
@Schema(description = "知识库选择器精简信息")
public class KnowledgeBaseSelectableDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "唯一标识(与 datasetId 一致，供人格 functions.pluginId 使用)")
    private String id;

    @Schema(description = "知识库名称")
    private String name;

    @Schema(description = "状态(0:禁用 1:启用)")
    private Integer status;

    @Schema(description = "文档数量")
    private Integer documentCount;

    @Schema(description = "已挂载该知识库的人格数量")
    private Long agentCount;

    @Schema(description = "RAG模型名称")
    private String ragModelName;
}
