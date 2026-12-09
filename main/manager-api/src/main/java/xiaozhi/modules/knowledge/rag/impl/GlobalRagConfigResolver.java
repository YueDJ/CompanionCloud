package xiaozhi.modules.knowledge.rag.impl;

import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;
import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.modules.knowledge.rag.RagConfigResolver;
import xiaozhi.modules.model.entity.ModelConfigEntity;
import xiaozhi.modules.model.service.ModelConfigService;

/**
 * 全局 RAG 配置解析器。
 *
 * <p>
 * 等价于历史实现 {@code KnowledgeBaseServiceImpl.getValidatedRAGConfig}：
 * 读取平台全局 RAG 模型配置（带 Redis 缓存），缺省 type 时补 {@code ragflow}。
 * tenantId 参数当前被忽略，保留以便将来实现"空间独立 RAG"时按空间覆盖。
 * </p>
 */
@Service
@RequiredArgsConstructor
public class GlobalRagConfigResolver implements RagConfigResolver {

    private static final String DEFAULT_ADAPTER_TYPE = "ragflow";

    private final ModelConfigService modelConfigService;

    @Override
    public Map<String, Object> resolve(String tenantId, String ragModelId) {
        ModelConfigEntity configEntity = modelConfigService.getModelByIdFromCache(ragModelId);
        if (configEntity == null || configEntity.getConfigJson() == null) {
            throw new RenException(ErrorCode.RAG_CONFIG_NOT_FOUND);
        }
        Map<String, Object> config = new HashMap<>(configEntity.getConfigJson());
        if (!config.containsKey("type")) {
            config.put("type", DEFAULT_ADAPTER_TYPE);
        }
        return config;
    }
}
