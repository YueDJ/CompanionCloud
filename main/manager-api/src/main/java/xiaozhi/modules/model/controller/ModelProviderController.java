package xiaozhi.modules.model.controller;

import java.util.List;

import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import xiaozhi.common.utils.Result;
import xiaozhi.common.utils.ResultUtils;
import xiaozhi.modules.model.dto.ModelProviderDTO;
import xiaozhi.modules.model.service.ModelProviderService;

@AllArgsConstructor
@RestController
@RequestMapping("/models/provider")
@Tag(name = "空间插件能力")
public class ModelProviderController {

    private final ModelProviderService modelProviderService;

    @GetMapping("/plugin/names")
    @Tag(name = "获取插件名称列表")
    @RequiresPermissions("sys:role:normal")
    public Result<List<ModelProviderDTO>> getPluginNameList() {
        return ResultUtils.success(modelProviderService.getPluginList());
    }
}
