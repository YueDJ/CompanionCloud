package xiaozhi.modules.model.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.redis.RedisUtils;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.common.utils.MessageUtils;
import xiaozhi.modules.agent.dao.AgentDao;
import xiaozhi.modules.model.dao.ModelConfigDao;
import xiaozhi.modules.model.dto.ModelCapabilityDTO;
import xiaozhi.modules.model.dto.ModelConfigBodyDTO;
import xiaozhi.modules.model.dto.ModelConfigDTO;
import xiaozhi.modules.model.dto.ModelProviderDTO;
import xiaozhi.modules.model.entity.ModelConfigEntity;
import xiaozhi.modules.model.service.ModelProviderService;

class ModelConfigServiceImplTest {

    private ModelConfigDao modelConfigDao;
    private ModelProviderService modelProviderService;
    private ModelConfigServiceImpl service;

    @BeforeEach
    void setUp() {
        modelConfigDao = mock(ModelConfigDao.class);
        modelProviderService = mock(ModelProviderService.class);
        service = new ModelConfigServiceImpl(
                modelConfigDao, modelProviderService, mock(RedisUtils.class), mock(AgentDao.class));
    }

    @ParameterizedTest
    @CsvSource({
            "vad, VAD", "asr, ASR", "tts, TTS", "llm, LLM", "vllm, VLLM",
            "memory, Memory", "intent, Intent", "rag, RAG", "LLM, LLM"
    })
    void addPreservesRegisteredProviderModelType(String requestedType, String registeredType) {
        registerProvider(requestedType, registeredType);

        ModelConfigDTO result = service.add(requestedType, "test-provider", modelBody());

        ArgumentCaptor<ModelConfigEntity> saved = ArgumentCaptor.forClass(ModelConfigEntity.class);
        verify(modelConfigDao).insert(saved.capture());
        assertEquals(registeredType, saved.getValue().getModelType());
        assertEquals(registeredType, result.getModelType());
    }

    @ParameterizedTest
    @CsvSource({
            "vad, VAD", "asr, ASR", "tts, TTS", "llm, LLM", "vllm, VLLM",
            "memory, Memory", "intent, Intent", "rag, RAG", "LLM, LLM"
    })
    void editPreservesRegisteredProviderModelType(String requestedType, String registeredType) {
        registerProvider(requestedType, registeredType);
        ModelConfigEntity original = new ModelConfigEntity();
        original.setId("test-model");
        original.setModelType(registeredType);
        when(modelConfigDao.selectById("test-model")).thenReturn(original);

        ModelConfigDTO result = service.edit(requestedType, "test-provider", "test-model", modelBody());

        ArgumentCaptor<ModelConfigEntity> saved = ArgumentCaptor.forClass(ModelConfigEntity.class);
        verify(modelConfigDao).updateById(saved.capture());
        assertEquals(registeredType, saved.getValue().getModelType());
        assertEquals(registeredType, result.getModelType());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsUnknownProviderBeforeWriting(boolean editing) {
        when(modelProviderService.getList("tts", "missing")).thenReturn(List.of());

        try (MockedStatic<MessageUtils> messages = mockStatic(MessageUtils.class)) {
            messages.when(() -> MessageUtils.getMessage(ErrorCode.MODEL_PROVIDER_NOT_EXIST))
                    .thenReturn("Model provider does not exist");
            RenException error = assertThrows(RenException.class, () -> {
                if (editing) {
                    service.edit("tts", "missing", "test-model", modelBody());
                } else {
                    service.add("tts", "missing", modelBody());
                }
            });
            assertEquals(ErrorCode.MODEL_PROVIDER_NOT_EXIST, error.getCode());
        }

        verify(modelConfigDao, never()).insert(any(ModelConfigEntity.class));
        verify(modelConfigDao, never()).updateById(any(ModelConfigEntity.class));
    }

    @org.junit.jupiter.api.Test
    void exposesOnlyPlatformApprovedModelsInTheSpaceCatalog() {
        ModelConfigEntity llm = new ModelConfigEntity();
        llm.setId("llm-1");
        llm.setModelType("LLM");
        llm.setModelName("Internal LLM name");
        llm.setSpaceDisplayName("自然对话");
        llm.setIsDefault(1);
        ModelConfigEntity tts = new ModelConfigEntity();
        tts.setId("tts-1");
        tts.setModelType("TTS");
        tts.setModelName("Natural Voice");
        tts.setIsDefault(1);
        when(modelConfigDao.selectList(any())).thenReturn(List.of(llm, tts));

        try (MockedStatic<TenantContext> tenant = mockStatic(TenantContext.class)) {
            tenant.when(TenantContext::requireTenantId).thenReturn("tenant-1");
            List<ModelCapabilityDTO> catalog = service.getSpaceCatalog();

            assertEquals(4, catalog.size());
            assertEquals("conversation", catalog.get(0).getCapability());
            assertTrue(catalog.get(0).isRequired());
            assertEquals("自然对话", catalog.get(0).getModels().get(0).getLabel());
            assertEquals("voice", catalog.get(2).getCapability());
            assertEquals("Natural Voice", catalog.get(2).getModels().get(0).getLabel());
            assertTrue(catalog.get(1).getModels().isEmpty());
            assertFalse(catalog.get(3).isRequired());
        }
    }

    @org.junit.jupiter.api.Test
    void rejectsExposingInfrastructureModelsToSpaces() {
        registerProvider("asr", "ASR");
        ModelConfigBodyDTO body = modelBody();
        body.setSpaceAvailable(1);

        try (MockedStatic<MessageUtils> messages = mockStatic(MessageUtils.class)) {
            messages.when(() -> MessageUtils.getMessage(ErrorCode.MODEL_NOT_SPACE_SELECTABLE))
                    .thenReturn("Infrastructure model cannot be exposed");
            RenException error = assertThrows(RenException.class,
                    () -> service.add("asr", "test-provider", body));
            assertEquals(ErrorCode.MODEL_NOT_SPACE_SELECTABLE, error.getCode());
        }

        verify(modelConfigDao, never()).insert(any(ModelConfigEntity.class));
    }

    @org.junit.jupiter.api.Test
    void requiresAUserFacingLabelBeforeExposingAModel() {
        registerProvider("llm", "LLM");
        ModelConfigBodyDTO body = modelBody();
        body.setSpaceAvailable(1);
        body.setSpaceDisplayName(" ");

        try (MockedStatic<MessageUtils> messages = mockStatic(MessageUtils.class)) {
            messages.when(() -> MessageUtils.getMessage(ErrorCode.MODEL_SPACE_DISPLAY_NAME_REQUIRED))
                    .thenReturn("Display name is required");
            RenException error = assertThrows(RenException.class,
                    () -> service.add("llm", "test-provider", body));
            assertEquals(ErrorCode.MODEL_SPACE_DISPLAY_NAME_REQUIRED, error.getCode());
        }
    }

    @org.junit.jupiter.api.Test
    void legacyEditsPreserveExistingSpacePublicationState() {
        registerProvider("llm", "LLM");
        ModelConfigEntity original = new ModelConfigEntity();
        original.setId("test-model");
        original.setModelType("LLM");
        original.setSpaceAvailable(1);
        original.setSpaceDisplayName("自然对话");
        when(modelConfigDao.selectById("test-model")).thenReturn(original);
        when(modelConfigDao.selectList(any())).thenReturn(List.of());

        service.edit("llm", "test-provider", "test-model", modelBody());

        ArgumentCaptor<ModelConfigEntity> saved = ArgumentCaptor.forClass(ModelConfigEntity.class);
        verify(modelConfigDao).updateById(saved.capture());
        assertEquals(1, saved.getValue().getSpaceAvailable());
        assertEquals("自然对话", saved.getValue().getSpaceDisplayName());
    }

    private void registerProvider(String requestedType, String registeredType) {
        ModelProviderDTO provider = new ModelProviderDTO();
        provider.setModelType(registeredType);
        provider.setProviderCode("test-provider");
        when(modelProviderService.getList(requestedType, "test-provider")).thenReturn(List.of(provider));
    }

    private ModelConfigBodyDTO modelBody() {
        ModelConfigBodyDTO body = new ModelConfigBodyDTO();
        body.setId("test-model");
        body.setModelName("Test model");
        body.setIsEnabled(1);
        body.setSort(1);
        return body;
    }
}
