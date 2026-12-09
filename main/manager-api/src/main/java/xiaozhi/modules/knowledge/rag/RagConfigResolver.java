package xiaozhi.modules.knowledge.rag;

import java.util.Map;

import xiaozhi.common.tenant.TenantContext;

/**
 * RAG 配置解析器（空间独立 RAG 的预留扩展点）。
 *
 * <p>
 * 当前唯一实现 {@link xiaozhi.modules.knowledge.rag.impl.GlobalRagConfigResolver} 返回平台全局
 * RAG 模型配置（与历史实现完全一致）。将来若支持"空间独立 RAG"，只需新增
 * {@code tenant_rag_binding(tenant_id, rag_model_id, ragflow_tenant_id, api_key_ref)}，在
 * {@link #resolve(String, String)} 中优先查空间绑定、缺省回落全局配置即可，调用方无需改动。
 * </p>
 */
public interface RagConfigResolver {

    /**
     * 解析指定空间的 RAG 连接配置。
     *
     * @param tenantId   空间 ID，全局实现下被忽略（仅作为未来空间绑定的查找键）
     * @param ragModelId RAG 模型配置 ID（ai_model_config.id）
     * @return 配置 Map，至少包含 {@code type}/{@code base_url}/{@code api_key} 等键
     */
    Map<String, Object> resolve(String tenantId, String ragModelId);

    /**
     * 便捷方法：使用当前线程上下文中的 tenantId 解析配置。
     *
     * @param ragModelId RAG 模型配置 ID
     * @return 配置 Map
     */
    default Map<String, Object> resolve(String ragModelId) {
        return resolve(TenantContext.getTenantId(), ragModelId);
    }
}
