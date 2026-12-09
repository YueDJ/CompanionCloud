package xiaozhi.modules.knowledge.service.impl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

import xiaozhi.common.exception.RenException;
import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.utils.MessageUtils;
import xiaozhi.modules.agent.dao.AgentPluginMappingMapper;
import xiaozhi.modules.knowledge.dao.DocumentDao;
import xiaozhi.modules.knowledge.dao.KnowledgeBaseDao;
import xiaozhi.modules.knowledge.entity.KnowledgeBaseEntity;
import xiaozhi.modules.knowledge.rag.RagConfigResolver;
import xiaozhi.modules.model.dao.ModelConfigDao;
import xiaozhi.modules.tenant.service.TenantAccessGuard;
import xiaozhi.common.redis.RedisUtils;

class KnowledgeBaseTenantAccessTest {

    @Test
    void retrievalDatasetListMustAllResolveInsideTenant() {
        KnowledgeBaseDao dao = mock(KnowledgeBaseDao.class);
        KnowledgeBaseEntity local = new KnowledgeBaseEntity();
        local.setId("kb-a");
        local.setDatasetId("dataset-a");
        local.setTenantId("tenant-a");
        when(dao.selectList(any())).thenReturn(List.of(local));

        KnowledgeBaseServiceImpl service = new KnowledgeBaseServiceImpl(
                dao, mock(DocumentDao.class), mock(RagConfigResolver.class), mock(ModelConfigDao.class),
                mock(RedisUtils.class), mock(TenantAccessGuard.class), mock(AgentPluginMappingMapper.class));

        assertDoesNotThrow(() -> service.requireDatasetsAccessible(List.of("dataset-a")));
        try (var messageUtils = mockStatic(MessageUtils.class)) {
            messageUtils.when(() -> MessageUtils.getMessage(ErrorCode.NO_PERMISSION)).thenReturn("no");
            assertThrows(RenException.class,
                    () -> service.requireDatasetsAccessible(List.of("dataset-a", "dataset-b")));
        }
    }
}
