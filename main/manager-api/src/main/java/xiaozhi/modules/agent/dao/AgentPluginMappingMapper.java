package xiaozhi.modules.agent.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import xiaozhi.modules.agent.entity.AgentPluginMapping;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;

import java.util.List;

/**
* @description 针对表【ai_agent_plugin_mapping(Agent与插件的唯一映射表)】的数据库操作Mapper
* @createDate 2025-05-25 22:33:17
* @Entity xiaozhi.modules.agent.entity.AgentPluginMapping
*/
@Mapper
public interface AgentPluginMappingMapper extends BaseMapper<AgentPluginMapping> {
    List<AgentPluginMapping> selectPluginsByAgentId(@Param("agentId") String agentId);

    /**
     * 批量查询"知识库"类插件映射（provider_code 为空 = plugin_id 在 ai_model_provider 中不存在），
     * 仅返回 id/agent_id/plugin_id，用于统计每个知识库被多少人格挂载。
     *
     * @param pluginIds 知识库本地 ID 集合
     * @return 映射行（agentId/pluginId 有效）
     */
    List<AgentPluginMapping> selectKnowledgeBaseMappingsByPluginIds(@Param("pluginIds") List<String> pluginIds);
}




