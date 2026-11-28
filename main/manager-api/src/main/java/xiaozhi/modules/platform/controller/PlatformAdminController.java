package xiaozhi.modules.platform.controller;

import java.util.List;

import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.AllArgsConstructor;
import xiaozhi.common.utils.Result;
import xiaozhi.modules.platform.dto.GrantPlatformAdminDTO;
import xiaozhi.modules.platform.service.PlatformAdminService;
import xiaozhi.modules.platform.vo.PlatformAdminVO;

@RestController
@RequestMapping("/platform/admins")
@RequiresPermissions("sys:platform:admin")
@AllArgsConstructor
public class PlatformAdminController {
    private final PlatformAdminService platformAdminService;

    @GetMapping
    public Result<List<PlatformAdminVO>> list() {
        return new Result<List<PlatformAdminVO>>().ok(platformAdminService.listAdmins());
    }

    @PostMapping
    public Result<PlatformAdminVO> grant(@RequestBody @Validated GrantPlatformAdminDTO dto) {
        return new Result<PlatformAdminVO>().ok(platformAdminService.grant(dto.getUsername()));
    }

    @DeleteMapping("/{userId}")
    public Result<Void> revoke(@PathVariable Long userId) {
        platformAdminService.revoke(userId);
        return new Result<>();
    }

    @PostMapping("/{userId}/restore")
    public Result<Void> restore(@PathVariable Long userId) {
        platformAdminService.restore(userId);
        return new Result<>();
    }
}
