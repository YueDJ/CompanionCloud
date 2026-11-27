package xiaozhi.modules.tenant.controller;

import java.util.List;

import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import xiaozhi.common.utils.Result;
import xiaozhi.modules.tenant.dto.TenantCreateMemberDTO;
import xiaozhi.modules.tenant.dto.TenantUpdateMemberRoleDTO;
import xiaozhi.modules.tenant.service.TenantService;
import xiaozhi.modules.tenant.vo.TenantInfoVO;
import xiaozhi.modules.tenant.vo.TenantMemberVO;

@Tag(name = "租户管理")
@RestController
@RequestMapping("/tenant")
@AllArgsConstructor
public class TenantController {
    private final TenantService tenantService;

    @GetMapping("/current")
    @Operation(summary = "获取当前租户")
    @RequiresPermissions("sys:role:normal")
    public Result<TenantInfoVO> current() {
        return new Result<TenantInfoVO>().ok(tenantService.getCurrentTenant());
    }

    @GetMapping("/members")
    @Operation(summary = "获取当前租户成员")
    @RequiresPermissions("sys:role:normal")
    public Result<List<TenantMemberVO>> members() {
        return new Result<List<TenantMemberVO>>().ok(tenantService.listMembers());
    }

    @PostMapping("/members")
    @Operation(summary = "创建租户成员")
    @RequiresPermissions("sys:role:normal")
    public Result<Long> createMember(@RequestBody @Validated TenantCreateMemberDTO dto) {
        return new Result<Long>().ok(tenantService.createMember(dto));
    }

    @PutMapping("/members/{userId}/role")
    @Operation(summary = "更新租户成员角色")
    @RequiresPermissions("sys:role:normal")
    public Result<Void> updateMemberRole(@PathVariable Long userId,
            @RequestBody @Validated TenantUpdateMemberRoleDTO dto) {
        tenantService.updateMemberRole(userId, dto.getRole());
        return new Result<>();
    }
}
