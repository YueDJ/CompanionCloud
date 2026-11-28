package xiaozhi.modules.agent.service.impl;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.modules.agent.dto.AgentUpdateDTO;
import xiaozhi.modules.agent.entity.AgentEntity;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.model.service.ModelConfigService;
import xiaozhi.testsupport.RenExceptionTestSupport;

class AgentSpaceModelPolicyTest {

    private ModelConfigService modelConfigService;
    private AgentServiceImpl service;

    @BeforeEach
    void setUp() {
        RenExceptionTestSupport.installMessageSource();
        TenantScopeVO scope = new TenantScopeVO();
        scope.setTenantId("tenant-a");
        scope.setScopeType(TenantScopeVO.MEMBER_SCOPE);
        scope.setRole("owner");
        TenantContext.setScope(scope);
        modelConfigService = mock(ModelConfigService.class);
        service = new AgentServiceImpl(null, null, null, modelConfigService, null, null,
                null, null, null, null, null, null, null, null, null, null, null, null);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void memberCannotSwitchToAnUnpublishedPlatformModel() {
        AgentEntity existing = new AgentEntity();
        existing.setLlmModelId("space-model");
        AgentUpdateDTO update = new AgentUpdateDTO();
        update.setLlmModelId("platform-only-model");
        when(modelConfigService.isSpaceModelSelectable("platform-only-model", "LLM"))
                .thenReturn(false);

        RenException error = assertThrows(RenException.class,
                () -> service.validateSpaceModelChanges(existing, update));

        assertEquals(ErrorCode.MODEL_NOT_SPACE_SELECTABLE, error.getCode());
    }

    @Test
    void existingModelReferenceRemainsEditableAfterItIsNoLongerPublished() {
        AgentEntity existing = new AgentEntity();
        existing.setLlmModelId("legacy-model");
        AgentUpdateDTO update = new AgentUpdateDTO();
        update.setLlmModelId("legacy-model");

        assertDoesNotThrow(() -> service.validateSpaceModelChanges(existing, update));
    }
}
