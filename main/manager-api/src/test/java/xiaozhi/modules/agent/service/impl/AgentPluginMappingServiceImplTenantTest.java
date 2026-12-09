package xiaozhi.modules.agent.service.impl;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import xiaozhi.common.tenant.TenantContext;
import xiaozhi.modules.agent.dao.AgentDao;
import xiaozhi.modules.agent.dao.AgentPluginMappingMapper;
import xiaozhi.modules.agent.entity.AgentEntity;
import xiaozhi.modules.agent.entity.AgentPluginMapping;
import xiaozhi.modules.knowledge.entity.KnowledgeBaseEntity;
import xiaozhi.modules.knowledge.rag.RagConfigResolver;
import xiaozhi.modules.knowledge.service.KnowledgeBaseService;
import xiaozhi.modules.model.service.ModelConfigService;

class AgentPluginMappingServiceImplTenantTest {

    @AfterEach
    void cleanup() {
        TenantContext.clear();
    }

    @Test
    void runtimeConfigurationDropsKnowledgeBaseFromAnotherTenant() {
        AgentPluginMappingMapper mapper = mock(AgentPluginMappingMapper.class);
        AgentDao agentDao = mock(AgentDao.class);
        KnowledgeBaseService knowledgeBaseService = mock(KnowledgeBaseService.class);
        ModelConfigService modelConfigService = mock(ModelConfigService.class);

        AgentPluginMapping mapping = new AgentPluginMapping();
        mapping.setAgentId("agent-a");
        mapping.setPluginId("kb-b");
        when(mapper.selectPluginsByAgentId("agent-a")).thenReturn(new java.util.ArrayList<>(List.of(mapping)));

        AgentEntity agent = new AgentEntity();
        agent.setId("agent-a");
        agent.setTenantId("tenant-a");
        when(agentDao.selectById("agent-a")).thenReturn(agent);

        KnowledgeBaseEntity foreign = new KnowledgeBaseEntity();
        foreign.setId("kb-b");
        foreign.setTenantId("tenant-b");
        when(knowledgeBaseService.selectById("kb-b")).thenReturn(foreign);

        AgentPluginMappingServiceImpl service = new AgentPluginMappingServiceImpl(
                mapper, agentDao, knowledgeBaseService, modelConfigService, mock(RagConfigResolver.class));

        List<AgentPluginMapping> result = TenantContext.callAsSystem(
                () -> service.agentPluginParamsByAgentId("agent-a"));

        assertTrue(result.isEmpty());
    }
}
