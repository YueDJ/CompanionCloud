package xiaozhi.modules.knowledge.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xiaozhi.common.constant.Constant;
import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.page.PageData;
import xiaozhi.common.redis.RedisKeys;
import xiaozhi.common.redis.RedisUtils;
import xiaozhi.common.service.impl.BaseServiceImpl;
import xiaozhi.common.utils.ConvertUtils;
import xiaozhi.common.utils.JsonUtils;
import xiaozhi.modules.agent.dao.AgentPluginMappingMapper;
import xiaozhi.modules.agent.entity.AgentPluginMapping;
import xiaozhi.modules.knowledge.dao.KnowledgeBaseDao;
import xiaozhi.modules.knowledge.dao.DocumentDao;
import xiaozhi.modules.knowledge.entity.DocumentEntity;
import xiaozhi.modules.knowledge.dto.KnowledgeBaseDTO;
import xiaozhi.modules.knowledge.dto.KnowledgeBaseSelectableDTO;
import xiaozhi.modules.knowledge.dto.dataset.DatasetDTO;
import xiaozhi.modules.knowledge.entity.KnowledgeBaseEntity;
import xiaozhi.modules.knowledge.rag.KnowledgeBaseAdapter;
import xiaozhi.modules.knowledge.rag.KnowledgeBaseAdapterFactory;
import xiaozhi.modules.knowledge.rag.RagConfigResolver;
import xiaozhi.modules.knowledge.service.KnowledgeBaseService;
import xiaozhi.modules.model.dao.ModelConfigDao;
import xiaozhi.modules.model.dto.ModelBasicInfoDTO;
import xiaozhi.modules.model.entity.ModelConfigEntity;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.tenant.service.TenantAccessGuard;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 知识库服务实现类 (Refactored)
 * 集成 RAGFlow Adapter 与 Shadow DB 模式
 */
@Service
@AllArgsConstructor
@Slf4j
public class KnowledgeBaseServiceImpl extends BaseServiceImpl<KnowledgeBaseDao, KnowledgeBaseEntity>
        implements KnowledgeBaseService {

    private final KnowledgeBaseDao knowledgeBaseDao;
    private final DocumentDao documentDao;
    private final RagConfigResolver ragConfigResolver;
    private final ModelConfigDao modelConfigDao;
    private final RedisUtils redisUtils;
    private final TenantAccessGuard tenantAccessGuard;
    private final AgentPluginMappingMapper agentPluginMappingMapper;

    @Override
    public PageData<KnowledgeBaseDTO> getPageList(KnowledgeBaseDTO knowledgeBaseDTO, Integer page, Integer limit) {
        Page<KnowledgeBaseEntity> pageInfo = new Page<>(page, limit);
        QueryWrapper<KnowledgeBaseEntity> queryWrapper = new QueryWrapper<>();

        if (knowledgeBaseDTO != null) {
            queryWrapper.like(StringUtils.isNotBlank(knowledgeBaseDTO.getName()), "name", knowledgeBaseDTO.getName());
            queryWrapper.eq(knowledgeBaseDTO.getStatus() != null, "status", knowledgeBaseDTO.getStatus());
            queryWrapper.eq(knowledgeBaseDTO.getCreator() != null && knowledgeBaseDTO.getCreator() > 0,
                    "creator", knowledgeBaseDTO.getCreator());
        }
        queryWrapper.orderByDesc("created_at");

        IPage<KnowledgeBaseEntity> iPage = knowledgeBaseDao.selectPage(pageInfo, queryWrapper);
        PageData<KnowledgeBaseDTO> pageData = getPageData(iPage, KnowledgeBaseDTO.class);

        // Enrich with Document Count from RAG (Optional / Lazy)
        if (pageData != null && pageData.getList() != null) {
            pageData.getList().removeIf(dto -> {
                enrichDocumentCount(dto);
                // syncDatasetFromRAG 检测到 RAGFlow 端已删除时，会将本地记录清理
                // 此时 datasetId 被置空作为标记，需要在列表中移除该条目
                return dto.getDatasetId() == null;
            });
            // 填充"已挂载人格数"（批量查询，避免 N+1）
            fillAgentCount(pageData.getList());
        }
        return pageData;
    }

    @Override
    public List<KnowledgeBaseSelectableDTO> listSelectable() {
        tenantAccessGuard.requireMember();
        // 不过滤 status：禁用库也可能已被挂载，选择器需展示其状态（与原分页列表口径一致），
        // 否则已挂载但被禁用的知识库会"消失"而无法在只读视图中展示。
        List<KnowledgeBaseEntity> entities = knowledgeBaseDao.selectList(new QueryWrapper<KnowledgeBaseEntity>()
                .orderByDesc("status")
                .orderByDesc("created_at"));
        if (entities == null || entities.isEmpty()) {
            return Collections.emptyList();
        }

        // 批量统计挂载人格数（plugin_id 存的是知识库本地 id）
        List<String> pluginIds = entities.stream()
                .flatMap(item -> java.util.stream.Stream.of(item.getId(), item.getDatasetId()))
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        Map<String, Set<String>> agentIdsByPlugin = collectAgentIdsByPlugin(pluginIds);

        // RAG 模型名映射（一次查询，避免逐条查缓存/DB）
        Map<String, String> ragModelNames = new HashMap<>();
        for (ModelBasicInfoDTO model : getRAGModels()) {
            if (StringUtils.isNotBlank(model.getId())) {
                ragModelNames.putIfAbsent(model.getId(), model.getModelName());
            }
        }

        return entities.stream().map(entity -> {
            KnowledgeBaseSelectableDTO dto = new KnowledgeBaseSelectableDTO();
            dto.setId(StringUtils.defaultIfBlank(entity.getId(), entity.getDatasetId()));
            dto.setName(entity.getName());
            dto.setStatus(entity.getStatus());
            dto.setDocumentCount(entity.getDocumentCount() == null ? 0 : entity.getDocumentCount().intValue());
            dto.setAgentCount(resolveAgentCount(agentIdsByPlugin, entity.getId(), entity.getDatasetId()));
            dto.setRagModelName(ragModelNames.get(entity.getRagModelId()));
            return dto;
        }).toList();
    }

    /**
     * 为列表填充 agentCount：统计 ai_agent_plugin_mapping 中挂载该知识库的不同人格数量。
     * plugin_id 存的是知识库本地 id（历史数据可能存 dataset_id），两种键都兼容。
     */
    private void fillAgentCount(List<KnowledgeBaseDTO> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        List<String> pluginIds = list.stream()
                .flatMap(dto -> java.util.stream.Stream.of(dto.getId(), dto.getDatasetId()))
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        if (pluginIds.isEmpty()) {
            return;
        }
        Map<String, Set<String>> agentIdsByPlugin = collectAgentIdsByPlugin(pluginIds);
        list.forEach(dto -> dto.setAgentCount(resolveAgentCount(agentIdsByPlugin, dto.getId(), dto.getDatasetId())));
    }

    /**
     * 计算某知识库挂载的人格数：把本地 id 与 dataset_id 两个键命中的 agent_id 集合取并集再计数，
     * 避免历史数据"部分按 id、部分按 dataset_id"存储时因各自计数取 max 而少计。
     */
    private Long resolveAgentCount(Map<String, Set<String>> agentIdsByPlugin, String localId, String datasetId) {
        Set<String> union = new HashSet<>();
        if (localId != null) {
            union.addAll(agentIdsByPlugin.getOrDefault(localId, Collections.emptySet()));
        }
        if (datasetId != null) {
            union.addAll(agentIdsByPlugin.getOrDefault(datasetId, Collections.emptySet()));
        }
        return (long) union.size();
    }

    /**
     * 一次查询取出知识库类映射（provider_code 为空），按 plugin_id 聚合 agent_id 集合。
     */
    private Map<String, Set<String>> collectAgentIdsByPlugin(List<String> pluginIds) {
        if (pluginIds == null || pluginIds.isEmpty()) {
            return Collections.emptyMap();
        }
        List<AgentPluginMapping> mappings = agentPluginMappingMapper
                .selectKnowledgeBaseMappingsByPluginIds(pluginIds);
        if (mappings == null || mappings.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, Set<String>> agentIdsByPlugin = new HashMap<>();
        for (AgentPluginMapping mapping : mappings) {
            if (StringUtils.isBlank(mapping.getPluginId()) || StringUtils.isBlank(mapping.getAgentId())) {
                continue;
            }
            agentIdsByPlugin.computeIfAbsent(mapping.getPluginId(), key -> new HashSet<>())
                    .add(mapping.getAgentId());
        }
        return agentIdsByPlugin;
    }

    private void enrichDocumentCount(KnowledgeBaseDTO dto) {
        syncDatasetFromRAG(dto);
    }

    /**
     * 从 RAGFlow 同步数据集信息：检测删除、同步名称/简介、获取文档数量
     * 每次列表刷新时实时查询 RAGFlow，确保立即感知远端变更
     */
    private void syncDatasetFromRAG(KnowledgeBaseDTO dto) {
        try {
            if (StringUtils.isBlank(dto.getDatasetId()) || StringUtils.isBlank(dto.getRagModelId())) {
                return;
            }

            KnowledgeBaseAdapter adapter = getAdapterByModelId(dto.getRagModelId());
            if (adapter == null) {
                return;
            }

            DatasetDTO.InfoVO datasetInfo = adapter.getDatasetInfo(dto.getDatasetId());
            // getDatasetInfo 正常返回 null 表示远端确实不存在；异常时已抛出 RenException 由外层 catch 接管
            if (datasetInfo == null) {
                // RAGFlow 端已确认删除 → 本地级联清理
                log.info("数据集 {} 在 RAGFlow 端不存在，执行本地清理", dto.getDatasetId());
                cleanupLocalDataset(dto.getDatasetId(), dto.getId());
                // 标记为已删除，让上层从列表中移除
                dto.setDatasetId(null);
                return;
            }

            // 同步名称（去掉 username_ 前缀）
            String ragflowName = datasetInfo.getName();
            if (StringUtils.isNotBlank(ragflowName)) {
                String localName = ragflowName.contains("_") ? ragflowName.substring(ragflowName.indexOf('_') + 1) : ragflowName;
                if (!localName.equals(dto.getName())) {
                    log.info("同步知识库名称: {} -> {}", dto.getName(), localName);
                    KnowledgeBaseEntity entity = knowledgeBaseDao.selectById(dto.getId());
                    if (entity != null) {
                        entity.setName(localName);
                        knowledgeBaseDao.updateById(entity);
                        dto.setName(localName);
                    }
                }
            }

            // 同步简介
            String ragflowDesc = datasetInfo.getDescription();
            String localDesc = dto.getDescription();
            boolean descChanged = (ragflowDesc == null && localDesc != null) || (ragflowDesc != null && !ragflowDesc.equals(localDesc));
            if (descChanged) {
                log.info("同步知识库简介: datasetId={}", dto.getDatasetId());
                KnowledgeBaseEntity entity = knowledgeBaseDao.selectById(dto.getId());
                if (entity != null) {
                    entity.setDescription(ragflowDesc);
                    knowledgeBaseDao.updateById(entity);
                    dto.setDescription(ragflowDesc);
                }
            }

            // 设置文档数量（保留原有功能）
            if (datasetInfo.getDocumentCount() != null) {
                dto.setDocumentCount(datasetInfo.getDocumentCount().intValue());
            }

        } catch (Exception e) {
            log.error("同步数据集信息失败 {}: {}", dto.getName(), e.getMessage());
            dto.setDocumentCount(0);
            dto.setErrorMessage(e.getMessage());
        }
    }

    /**
     * 本地级联清理：RAGFlow 端已删除时，清理本地所有关联数据
     * 不调用 RAGFlow 删除 API
     */
    @Transactional(rollbackFor = Exception.class)
    public void cleanupLocalDataset(String datasetId, String entityId) {
        try {
            // 1. 删除文档影子记录
            documentDao.delete(new QueryWrapper<DocumentEntity>().eq("dataset_id", datasetId));
            // 2. 删除插件映射
            knowledgeBaseDao.deletePluginMappingByKnowledgeBaseId(entityId);
            // 3. 删除知识库记录
            knowledgeBaseDao.deleteById(entityId);
            // 4. 清理缓存
            redisUtils.delete(RedisKeys.getKnowledgeBaseCacheKey(entityId));
            log.info("本地级联清理完成: datasetId={}, entityId={}", datasetId, entityId);
        } catch (Exception e) {
            log.error("本地级联清理失败: datasetId={}, entityId={}", datasetId, entityId, e);
        }
    }

    @Override
    public KnowledgeBaseDTO getById(String id) {
        KnowledgeBaseEntity entity = knowledgeBaseDao.selectById(id);
        if (entity == null) {
            throw new RenException(ErrorCode.Knowledge_Base_RECORD_NOT_EXISTS);
        }
        KnowledgeBaseDTO dto = ConvertUtils.sourceToTarget(entity, KnowledgeBaseDTO.class);
        // 详情接口同样返回"已挂载人格数"，与列表保持一致（单条查询，开销可控）
        fillAgentCount(Collections.singletonList(dto));
        return dto;
    }

    @Override
    public KnowledgeBaseDTO getByDatasetId(String datasetId) {
        if (StringUtils.isBlank(datasetId)) {
            throw new RenException(ErrorCode.PARAMS_GET_ERROR);
        }
        // [Production Fix] 兼容性查找：优先通过 dataset_id 找，找不到通过主键 id 找，确保前端传哪种 UUID 都能命中
        KnowledgeBaseEntity entity = knowledgeBaseDao
                .selectOne(new QueryWrapper<KnowledgeBaseEntity>()
                        .and(wrapper -> wrapper.eq("dataset_id", datasetId)
                                .or()
                                .eq("id", datasetId)));
        if (entity == null) {
            throw new RenException(ErrorCode.Knowledge_Base_RECORD_NOT_EXISTS);
        }
        return ConvertUtils.sourceToTarget(entity, KnowledgeBaseDTO.class);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public KnowledgeBaseDTO save(KnowledgeBaseDTO dto) {
        tenantAccessGuard.requireResourceManager();
        // 1. Validation
        checkDuplicateName(dto.getName(), null);
        KnowledgeBaseAdapter adapter = null;

        // 2. RAG Creation
        String datasetId = null;
        try {
            // 若未指定 RAG 模型，自动使用系统默认
            if (StringUtils.isBlank(dto.getRagModelId())) {
                List<ModelBasicInfoDTO> models = getRAGModels();
                if (models != null && !models.isEmpty()) {
                    dto.setRagModelId(models.get(0).getId());
                } else {
                    throw new RenException(ErrorCode.RAG_CONFIG_NOT_FOUND, "未指定且无可用默认 RAG 模型");
                }
            }

            Map<String, Object> ragConfig = getValidatedRAGConfig(dto.getRagModelId());
            adapter = KnowledgeBaseAdapterFactory.getAdapter((String) ragConfig.get("type"),
                    ragConfig);

            DatasetDTO.CreateReq createReq = ConvertUtils.sourceToTarget(dto, DatasetDTO.CreateReq.class);
            createReq.setName(SecurityUser.getUser().getUsername() + "_" + dto.getName());

            DatasetDTO.InfoVO ragResponse = adapter.createDataset(createReq);
            if (ragResponse == null || StringUtils.isBlank(ragResponse.getId())) {
                throw new RenException(ErrorCode.RAG_API_ERROR, "RAG创建返回无效: 缺失ID");
            }
            datasetId = ragResponse.getId();

            // 3. Local Save (Shadow)
            KnowledgeBaseEntity entity = ConvertUtils.sourceToTarget(dto, KnowledgeBaseEntity.class);

            // [Production Fix] 统一本地 ID 与 RAGFlow ID，防止前端调用 /delete 或 /update 时因 ID 混淆（本地
            // UUID vs RAG UUID）导致 10163 错误
            entity.setId(datasetId);
            entity.setDatasetId(datasetId);
            entity.setTenantId(tenantAccessGuard.requireMember());
            entity.setStatus(1); // Default Enabled

            // ✅ FULL PERSISTENCE: 严格全量回写 (User Requirement)
            // 使用强类型 DTO 属性获取，不再从 Map 中手动解析 Key
            entity.setRagflowTenantId(ragResponse.getTenantId());
            entity.setChunkMethod(ragResponse.getChunkMethod());
            entity.setEmbeddingModel(ragResponse.getEmbeddingModel());
            entity.setPermission(ragResponse.getPermission());

            if (StringUtils.isBlank(entity.getAvatar())) {
                entity.setAvatar(ragResponse.getAvatar());
            }

            // Parse Config (JSON)
            if (ragResponse.getParserConfig() != null) {
                entity.setParserConfig(JsonUtils.toJsonString(ragResponse.getParserConfig()));
            }

            // Numeric fields
            entity.setChunkCount(ragResponse.getChunkCount() != null ? ragResponse.getChunkCount() : 0L);
            entity.setDocumentCount(ragResponse.getDocumentCount() != null ? ragResponse.getDocumentCount() : 0L);
            entity.setTokenNum(ragResponse.getTokenNum() != null ? ragResponse.getTokenNum() : 0L);

            // 清空 creator/updater，让 FieldMetaObjectHandler 从 SecurityUser 自动填充
            // ConvertUtils 会把 DTO 中的 creator=0 拷贝过来，导致 strictInsertFill 跳过填充
            entity.setCreator(null);
            entity.setUpdater(null);

            knowledgeBaseDao.insert(entity);
            return ConvertUtils.sourceToTarget(entity, KnowledgeBaseDTO.class);
        } catch (Exception e) {
            log.error("RAG创建或本地保存失败", e);
            // 如果datasetId已生成但在保存本地时失败，尝试回滚RAG (Best Effort)
            if (StringUtils.isNotBlank(datasetId)) {
                try {
                    if (adapter != null)
                        adapter.deleteDataset(
                                DatasetDTO.BatchIdReq.builder().ids(Collections.singletonList(datasetId)).build());
                } catch (Exception rollbackEx) {
                    log.error("RAG回滚失败: {}", datasetId, rollbackEx);
                }
            }
            if (e instanceof RenException) {
                throw (RenException) e;
            }
            throw new RenException(ErrorCode.RAG_API_ERROR, "创建知识库失败: " + e.getMessage());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @SuppressWarnings("deprecation")
    public KnowledgeBaseDTO update(KnowledgeBaseDTO dto) {
        tenantAccessGuard.requireResourceManager();
        log.info("Update Service Called: ID={}, DatasetID={}", dto.getId(), dto.getDatasetId());
        KnowledgeBaseEntity entity = knowledgeBaseDao.selectById(dto.getId());
        if (entity == null) {
            log.error("Update failed: Entity not found for ID={}", dto.getId());
            throw new RenException(ErrorCode.Knowledge_Base_RECORD_NOT_EXISTS);
        }

        checkDuplicateName(dto.getName(), dto.getId());

        // status 取值校验：仅允许 0(停用)/1(启用)，非法值直接拒绝，避免脏数据写入
        if (dto.getStatus() != null && dto.getStatus() != 0 && dto.getStatus() != 1) {
            throw new RenException(ErrorCode.PARAMS_GET_ERROR, "status 仅支持 0 或 1");
        }

        // 验证数据集ID是否与其他记录冲突
        if (StringUtils.isNotBlank(dto.getDatasetId())) {
            KnowledgeBaseEntity conflictEntity = knowledgeBaseDao.selectOne(
                    new QueryWrapper<KnowledgeBaseEntity>()
                            .eq("dataset_id", dto.getDatasetId())
                            .ne("id", dto.getId()));
            if (conflictEntity != null) {
                throw new RenException(ErrorCode.DB_RECORD_EXISTS);
            }
        }

        // RAG Update if needed
        // [FIX] dto.ragModelId 缺省时（例如只改名/只改简介）用实体已有值回填，
        // 保证同步逻辑可达，避免本地改名后又被列表同步回写覆盖。
        String effectiveRagModelId = StringUtils.isNotBlank(dto.getRagModelId())
                ? dto.getRagModelId()
                : entity.getRagModelId();
        if (StringUtils.isNotBlank(entity.getDatasetId()) && StringUtils.isNotBlank(effectiveRagModelId)) {
            try {
                if (StringUtils.isBlank(dto.getRagModelId())) {
                    dto.setRagModelId(effectiveRagModelId);
                }

                // [FIX] 智能补全：如果 DTO 里的关键字段为空，则使用 Entity 里的旧值
                // 确保发给 RAGFlow 的请求包含所有必填项 (Partial Update Support)
                if (StringUtils.isBlank(dto.getPermission())) {
                    dto.setPermission(entity.getPermission());
                }
                if (StringUtils.isBlank(dto.getChunkMethod())) {
                    dto.setChunkMethod(entity.getChunkMethod());
                }

                KnowledgeBaseAdapter adapter = getAdapterByModelId(dto.getRagModelId());
                if (adapter != null) {
                    DatasetDTO.UpdateReq updateReq = ConvertUtils.sourceToTarget(dto, DatasetDTO.UpdateReq.class);

                    // 1. 必填/核心字段前缀处理
                    if (StringUtils.isNotBlank(dto.getName())) {
                        updateReq.setName(SecurityUser.getUser().getUsername() + "_" + dto.getName());
                    }

                    // 2. 解析器配置支持 (如果 DTO 里有字符串形式的配置，尝试转换，但优先建议 DTO 化)
                    if (StringUtils.isNotBlank(dto.getParserConfig())) {
                        try {
                            DatasetDTO.ParserConfig parserConfig = JsonUtils.parseObject(dto.getParserConfig(),
                                    DatasetDTO.ParserConfig.class);
                            updateReq.setParserConfig(parserConfig);
                        } catch (Exception e) {
                            log.warn("解析 parser_config 失败，跳过同步", e);
                        }
                    }

                    adapter.updateDataset(entity.getDatasetId(), updateReq);
                    log.info("RAG更新成功: {}", entity.getDatasetId());
                }
            } catch (Exception e) {
                log.error("RAG更新失败", e);
                // 恢复事务一致性：RAG失败则整体回滚
                if (e instanceof RenException) {
                    throw (RenException) e;
                }
                throw new RenException(ErrorCode.RAG_API_ERROR, "RAG更新失败: " + e.getMessage());
            }
        }

        // [Partial Update] 仅覆盖请求中显式给出的字段，避免未传字段（status/description 等）被置空；
        // id/datasetId/tenantId/creator/createDate 等归属与创建信息永不由更新接口改写。
        if (dto.getName() != null) {
            entity.setName(dto.getName());
        }
        if (dto.getDescription() != null) {
            entity.setDescription(dto.getDescription());
        }
        if (dto.getAvatar() != null) {
            entity.setAvatar(dto.getAvatar());
        }
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        if (dto.getChunkMethod() != null) {
            entity.setChunkMethod(dto.getChunkMethod());
        }
        if (dto.getEmbeddingModel() != null) {
            entity.setEmbeddingModel(dto.getEmbeddingModel());
        }
        if (dto.getParserConfig() != null) {
            entity.setParserConfig(dto.getParserConfig());
        }
        if (dto.getPermission() != null) {
            entity.setPermission(dto.getPermission());
        }
        if (StringUtils.isNotBlank(dto.getRagModelId())) {
            entity.setRagModelId(dto.getRagModelId());
        }
        knowledgeBaseDao.updateById(entity);

        // Clean cache
        redisUtils.delete(RedisKeys.getKnowledgeBaseCacheKey(entity.getId()));

        return ConvertUtils.sourceToTarget(entity, KnowledgeBaseDTO.class);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteByDatasetId(String datasetId) {
        tenantAccessGuard.requireResourceManager();
        if (StringUtils.isBlank(datasetId)) {
            throw new RenException(ErrorCode.PARAMS_GET_ERROR);
        }

        KnowledgeBaseEntity entity = knowledgeBaseDao
                .selectOne(new QueryWrapper<KnowledgeBaseEntity>().eq("dataset_id", datasetId));

        // 1. 恢复 404 校验：找不到记录抛异常
        if (entity == null) {
            log.warn("记录不存在，datasetId: {}", datasetId);
            throw new RenException(ErrorCode.Knowledge_Base_RECORD_NOT_EXISTS);
        }
        log.info("找到记录: ID={}, datasetId={}, ragModelId={}",
                entity.getId(), entity.getDatasetId(), entity.getRagModelId());

        // 2. RAG Delete (Strict Mode)
        // 恢复严格一致性：RAG 删除失败则抛出异常，触发事务回滚，不允许已删除本地但保留远程的脏数据
        boolean apiDeleteSuccess = false;
        if (StringUtils.isNotBlank(entity.getRagModelId()) && StringUtils.isNotBlank(entity.getDatasetId())) {
            try {
                KnowledgeBaseAdapter adapter = getAdapterByModelId(entity.getRagModelId());
                if (adapter != null) {
                    adapter.deleteDataset(
                            DatasetDTO.BatchIdReq.builder().ids(Collections.singletonList(datasetId)).build());
                }
                apiDeleteSuccess = true;
            } catch (Exception e) {
                log.error("RAG删除失败，触发回滚", e);
                if (e instanceof RenException) {
                    throw (RenException) e;
                }
                throw new RenException(ErrorCode.RAG_API_ERROR, "RAG删除失败: " + e.getMessage());
            }
        } else {
            log.warn("datasetId或ragModelId为空，跳过RAG删除");
            apiDeleteSuccess = true; // 没有RAG数据集，视为成功
        }

        // 3. Local Delete (Safe Order)
        // 恢复正确顺序：先删子表 (Plugin Mapping)，再删主表 (Entity)
        if (apiDeleteSuccess) {
            log.info("开始删除ai_agent_plugin_mapping表中与知识库ID '{}' 相关的映射记录", entity.getId());
            log.info("开始删除关联数据, entityId: {}", entity.getId());
            knowledgeBaseDao.deletePluginMappingByKnowledgeBaseId(entity.getId());
            log.info("插件映射记录删除完成");
            int deleteCount = knowledgeBaseDao.deleteById(entity.getId());
            log.info("本地数据库删除结果: {}", deleteCount > 0 ? "成功" : "失败");
            redisUtils.delete(RedisKeys.getKnowledgeBaseCacheKey(entity.getId()));
        }
    }

    @Override
    public List<KnowledgeBaseDTO> getByDatasetIdList(List<String> datasetIdList) {
        if (datasetIdList == null || datasetIdList.isEmpty()) {
            return Collections.emptyList();
        }
        // [Production Fix] 批量兼容性查找
        QueryWrapper<KnowledgeBaseEntity> queryWrapper = new QueryWrapper<>();
        queryWrapper.and(wrapper -> wrapper.in("dataset_id", datasetIdList)
                .or()
                .in("id", datasetIdList));
        List<KnowledgeBaseEntity> list = knowledgeBaseDao.selectList(queryWrapper);
        return ConvertUtils.sourceToTarget(list, KnowledgeBaseDTO.class);
    }

    @Override
    public void requireDatasetsAccessible(List<String> datasetIds) {
        if (datasetIds == null || datasetIds.isEmpty()) {
            return;
        }
        List<String> requested = datasetIds.stream()
                .filter(StringUtils::isNotBlank)
                .distinct()
                .toList();
        if (requested.size() != datasetIds.size()) {
            throw new RenException(ErrorCode.PARAMS_GET_ERROR);
        }
        List<KnowledgeBaseDTO> accessible = getByDatasetIdList(requested);
        java.util.Set<String> accessibleIds = accessible.stream()
                .flatMap(item -> java.util.stream.Stream.of(item.getId(), item.getDatasetId()))
                .filter(StringUtils::isNotBlank)
                .collect(java.util.stream.Collectors.toSet());
        if (!accessibleIds.containsAll(requested)) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }
    }

    @Override
    public Map<String, Object> getRAGConfig(String ragModelId) {
        return getValidatedRAGConfig(ragModelId);
    }

    @Override
    public Map<String, Object> getRAGConfigByDatasetId(String datasetId) {
        KnowledgeBaseEntity entity = knowledgeBaseDao
                .selectOne(new QueryWrapper<KnowledgeBaseEntity>().eq("dataset_id", datasetId));
        if (entity == null || StringUtils.isBlank(entity.getRagModelId())) {
            throw new RenException(ErrorCode.RAG_CONFIG_NOT_FOUND);
        }
        return getRAGConfig(entity.getRagModelId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatistics(String datasetId, Integer docDelta, Long chunkDelta, Long tokenDelta) {
        log.info("递增更新知识库统计: datasetId={}, docs={}, chunks={}, tokens={}", datasetId, docDelta, chunkDelta, tokenDelta);
        knowledgeBaseDao.updateStatsAfterChange(datasetId, docDelta, chunkDelta, tokenDelta);
    }

    @Override
    public List<ModelBasicInfoDTO> getRAGModels() {
        List<ModelConfigEntity> models = modelConfigDao.selectList(new QueryWrapper<ModelConfigEntity>()
                .select("id", "model_name")
                .eq("model_type", Constant.RAG_CONFIG_TYPE)
                .eq("is_enabled", 1)
                .orderByDesc("is_default")
                .orderByDesc("create_date"));
        return ConvertUtils.sourceToTarget(models, ModelBasicInfoDTO.class);
    }

    // --- Helpers ---

    private void checkDuplicateName(String name, String excludeId) {
        if (StringUtils.isBlank(name))
            return;
        QueryWrapper<KnowledgeBaseEntity> qw = new QueryWrapper<>();
        qw.eq("name", name);
        if (excludeId != null)
            qw.ne("id", excludeId);
        if (knowledgeBaseDao.selectCount(qw) > 0) {
            throw new RenException(ErrorCode.KNOWLEDGE_BASE_NAME_EXISTS);
        }
    }

    private KnowledgeBaseAdapter getAdapterByModelId(String modelId) {
        Map<String, Object> config = getValidatedRAGConfig(modelId);
        return KnowledgeBaseAdapterFactory.getAdapter((String) config.get("type"), config);
    }

    private Map<String, Object> getValidatedRAGConfig(String modelId) {
        // [D1 预留缝] 统一经 RagConfigResolver 解析：当前返回全局模型配置，
        // 将来支持"空间独立 RAG"只需替换 resolver 实现，此处无需改动。
        return ragConfigResolver.resolve(modelId);
    }
}
