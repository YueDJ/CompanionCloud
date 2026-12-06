package xiaozhi.modules.model.controller;

import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import xiaozhi.common.utils.Result;
import xiaozhi.modules.model.dto.ModelTestRequestDTO;
import xiaozhi.modules.model.dto.ModelTestResultVO;
import xiaozhi.modules.model.service.ModelTestService;

/**
 * 模型配置连通性测试
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/platform/models/test")
@Tag(name = "模型连通性测试")
public class ModelTestController {

    private final ModelTestService modelTestService;

    @PostMapping("/{id}")
    @Operation(summary = "测试模型连通性")
    @RequiresPermissions("sys:role:superAdmin")
    public Result<ModelTestResultVO> testModel(@PathVariable String id,
            @RequestBody(required = false) ModelTestRequestDTO request) {
        return new Result<ModelTestResultVO>().ok(modelTestService.test(id, request));
    }
}
