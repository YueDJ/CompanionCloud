package xiaozhi.modules.model.controller;

import java.util.List;

import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.common.utils.Result;
import xiaozhi.modules.model.dto.LlmModelBasicInfoDTO;
import xiaozhi.modules.model.dto.ModelBasicInfoDTO;
import xiaozhi.modules.model.dto.ModelCapabilityDTO;
import xiaozhi.modules.model.dto.VoiceDTO;
import xiaozhi.modules.model.service.ModelConfigService;
import xiaozhi.modules.timbre.service.TimbreService;

@AllArgsConstructor
@RestController
@RequestMapping("/models")
@Tag(name = "空间模型能力")
public class ModelController {

    private final ModelConfigService modelConfigService;
    private final TimbreService timbreService;

    @GetMapping("/names")
    @Operation(summary = "获取空间可选择的模型名称")
    @RequiresPermissions("sys:role:normal")
    public Result<List<ModelBasicInfoDTO>> getModelNames(@RequestParam String modelType,
            @RequestParam(required = false) String modelName) {
        return new Result<List<ModelBasicInfoDTO>>()
                .ok(modelConfigService.getModelCodeList(modelType, modelName));
    }

    @GetMapping("/llm/names")
    @Operation(summary = "获取空间可选择的LLM")
    @RequiresPermissions("sys:role:normal")
    public Result<List<LlmModelBasicInfoDTO>> getLlmModelCodeList(
            @RequestParam(required = false) String modelName) {
        return new Result<List<LlmModelBasicInfoDTO>>()
                .ok(modelConfigService.getLlmModelCodeList(modelName));
    }

    @GetMapping("/space-catalog")
    @Operation(summary = "获取当前空间可选择的模型能力")
    @RequiresPermissions("sys:role:normal")
    public Result<List<ModelCapabilityDTO>> getSpaceCatalog() {
        return new Result<List<ModelCapabilityDTO>>().ok(modelConfigService.getSpaceCatalog());
    }

    @GetMapping("/{modelId}/voices")
    @Operation(summary = "获取空间已开放模型的音色")
    @RequiresPermissions("sys:role:normal")
    public Result<List<VoiceDTO>> getVoiceList(@PathVariable String modelId,
            @RequestParam(required = false) String voiceName) {
        if (!TenantContext.isPlatformScope() && !modelConfigService.isSpaceModelSelectable(modelId, "TTS")) {
            return new Result<List<VoiceDTO>>().ok(List.of());
        }
        return new Result<List<VoiceDTO>>().ok(timbreService.getVoiceNames(modelId, voiceName));
    }
}
