package xiaozhi.modules.knowledge.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xiaozhi.modules.agent.service.AgentPluginMappingService;
import xiaozhi.modules.knowledge.dto.KnowledgeBaseDTO;
import xiaozhi.modules.knowledge.service.KnowledgeBaseService;
import xiaozhi.modules.knowledge.service.KnowledgeFilesService;
import xiaozhi.modules.knowledge.service.KnowledgeManagerService;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@Slf4j
@RequiredArgsConstructor
public class KnowledgeManagerServiceImpl implements KnowledgeManagerService {

    private final KnowledgeBaseService knowledgeBaseService;
    private final KnowledgeFilesService knowledgeFilesService;
    private final AgentPluginMappingService agentPluginMappingService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDatasetWithFiles(String datasetId) {
        log.info("=== 级联删除开始: datasetId={} ===", datasetId);

        // 1. 先清理人格挂载映射 (ai_agent_plugin_mapping)
        //    知识库映射的 plugin_id 存的是本地 ai_rag_dataset.id（与 dataset_id 在实践中相同，
        //    但历史数据可能不一致），因此两种键都清理，避免残留"已挂载却检索不到"的人格配置。
        log.info("Step 1: 清理人格挂载映射...");
        cleanupAgentPluginMappings(datasetId);

        // 2. 调用文件服务，清理该数据集下的所有文档记录 (含 RAGFlow 端)
        log.info("Step 2: 清理关联文档...");
        knowledgeFilesService.deleteDocumentsByDatasetId(datasetId);

        // 3. 调用知识库服务，彻底注销数据集 (含 RAGFlow 端)
        log.info("Step 3: 删除数据集主体...");
        knowledgeBaseService.deleteByDatasetId(datasetId);

        log.info("=== 级联删除成功: datasetId={} ===", datasetId);
    }

    /**
     * 清理该知识库在 ai_agent_plugin_mapping 中的全部映射。
     * 通过非抛异常的批量查询解析出本地 id / dataset_id，两种键都作为 plugin_id 删除。
     */
    private void cleanupAgentPluginMappings(String datasetId) {
        if (StringUtils.isBlank(datasetId)) {
            return;
        }
        Set<String> pluginIds = new LinkedHashSet<>();
        pluginIds.add(datasetId);
        List<KnowledgeBaseDTO> datasets = knowledgeBaseService.getByDatasetIdList(List.of(datasetId));
        if (datasets != null) {
            for (KnowledgeBaseDTO dataset : datasets) {
                if (StringUtils.isNotBlank(dataset.getId())) {
                    pluginIds.add(dataset.getId());
                }
                if (StringUtils.isNotBlank(dataset.getDatasetId())) {
                    pluginIds.add(dataset.getDatasetId());
                }
            }
        }
        for (String pluginId : pluginIds) {
            agentPluginMappingService.deleteByPluginId(pluginId);
        }
        log.info("人格挂载映射清理完成: datasetId={}, pluginIds={}", datasetId, pluginIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void batchDeleteDatasetsWithFiles(List<String> datasetIds) {
        if (datasetIds == null || datasetIds.isEmpty())
            return;
        log.info("=== 批量级联删除开始: count={} ===", datasetIds.size());
        for (String id : datasetIds) {
            deleteDatasetWithFiles(id);
        }
    }
}
