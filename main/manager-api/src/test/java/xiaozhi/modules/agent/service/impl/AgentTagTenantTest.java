package xiaozhi.modules.agent.service.impl;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.springframework.test.util.ReflectionTestUtils;

import xiaozhi.common.exception.RenException;
import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.utils.MessageUtils;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.modules.agent.dao.AgentTagDao;
import xiaozhi.modules.agent.dao.AgentTagRelationDao;
import xiaozhi.modules.agent.entity.AgentTagEntity;

class AgentTagTenantTest {

    @AfterEach
    void cleanup() {
        TenantContext.clear();
    }

    @Test
    void assigningTagFromAnotherTenantIsRejected() {
        TenantContext.setTenantId("tenant-a");
        AgentTagDao tagDao = mock(AgentTagDao.class);
        AgentTagRelationDao relationDao = mock(AgentTagRelationDao.class);
        AgentTagServiceImpl service = new AgentTagServiceImpl(relationDao);
        ReflectionTestUtils.setField(service, "baseDao", tagDao);

        when(tagDao.selectByAgentId("agent-a")).thenReturn(Collections.emptyList());
        AgentTagEntity local = new AgentTagEntity();
        local.setId("tag-a");
        local.setTagName("local");
        when(tagDao.selectByIds(List.of("tag-a", "tag-b"))).thenReturn(List.of(local));

        try (var messageUtils = mockStatic(MessageUtils.class)) {
            messageUtils.when(() -> MessageUtils.getMessage(ErrorCode.NO_PERMISSION)).thenReturn("no");
            assertThrows(RenException.class,
                    () -> service.saveAgentTags("agent-a", List.of("tag-a", "tag-b"), null));
        }
    }
}
