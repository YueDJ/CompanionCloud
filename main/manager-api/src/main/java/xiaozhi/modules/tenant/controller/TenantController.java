package xiaozhi.modules.tenant.controller;

import java.util.List;

import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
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
import xiaozhi.modules.tenant.dto.CreateTenantInviteDTO;
import xiaozhi.modules.tenant.dto.TenantUpdateMemberRoleDTO;
import xiaozhi.modules.tenant.service.TenantService;
import xiaozhi.modules.tenant.vo.TenantInfoVO;
import xiaozhi.modules.tenant.vo.InvitationCreatedVO;
import xiaozhi.modules.tenant.vo.TenantInviteVO;
import xiaozhi.modules.tenant.vo.TenantMemberVO;
import xiaozhi.modules.tenant.dto.TenantDeleteRequestDTO;
import xiaozhi.modules.tenant.service.TenantDeletionService;
import xiaozhi.modules.tenant.vo.TenantDeletionStatusVO;

@Tag(name = "租户管理")
@RestController
@RequestMapping("/tenant")
@AllArgsConstructor
public class TenantController {
    private final TenantService tenantService;
    private final TenantDeletionService tenantDeletionService;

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

    @PostMapping("/members/invitations")
    @Operation(summary = "创建一次性空间邀请")
    @RequiresPermissions("sys:role:normal")
    public Result<InvitationCreatedVO> createInvitation(
            @RequestBody @Validated CreateTenantInviteDTO dto) {
        return new Result<InvitationCreatedVO>().ok(tenantService.invite(dto));
    }

    @PostMapping("/members/invitations/{inviteId}/resend")
    @Operation(summary = "重新生成空间邀请链接")
    @RequiresPermissions("sys:role:normal")
    public Result<InvitationCreatedVO> resendInvitation(@PathVariable Long inviteId) {
        return new Result<InvitationCreatedVO>().ok(tenantService.resendInvite(inviteId));
    }

    @GetMapping("/members/invitations")
    @Operation(summary = "获取空间邀请")
    @RequiresPermissions("sys:role:normal")
    public Result<List<TenantInviteVO>> invitations() {
        return new Result<List<TenantInviteVO>>().ok(tenantService.listInvites());
    }

    @DeleteMapping("/members/invitations/{inviteId}")
    @Operation(summary = "撤销空间邀请")
    @RequiresPermissions("sys:role:normal")
    public Result<Void> revokeInvitation(@PathVariable Long inviteId) {
        tenantService.revokeInvite(inviteId);
        return new Result<>();
    }

    @PutMapping("/members/{userId}/role")
    @Operation(summary = "更新租户成员角色")
    @RequiresPermissions("sys:role:normal")
    public Result<Void> updateMemberRole(@PathVariable Long userId,
            @RequestBody @Validated TenantUpdateMemberRoleDTO dto) {
        tenantService.updateMemberRole(userId, dto.getRole());
        return new Result<>();
    }

    @DeleteMapping("/members/{userId}")
    @Operation(summary = "移出空间成员")
    @RequiresPermissions("sys:role:normal")
    public Result<Void> removeMember(@PathVariable Long userId) {
        tenantService.removeMember(userId);
        return new Result<>();
    }

    @PostMapping("/current/delete-request")
    @Operation(summary = "owner 提交空间删除申请")
    @RequiresPermissions("sys:role:normal")
    public Result<TenantDeletionStatusVO> requestDeletion(
            @RequestBody(required = false) TenantDeleteRequestDTO dto) {
        return new Result<TenantDeletionStatusVO>().ok(
                tenantDeletionService.requestCurrentTenantDeletion(dto == null ? null : dto.getReason()));
    }

    @PostMapping("/current/delete-cancel")
    @Operation(summary = "owner 在冷静期内取消删除")
    @RequiresPermissions("sys:role:normal")
    public Result<TenantDeletionStatusVO> cancelDeletion() {
        return new Result<TenantDeletionStatusVO>().ok(
                tenantDeletionService.cancelCurrentTenantDeletion());
    }

    @GetMapping("/current/deletion-status")
    @Operation(summary = "获取当前空间删除状态")
    @RequiresPermissions("sys:role:normal")
    public Result<TenantDeletionStatusVO> deletionStatus() {
        return new Result<TenantDeletionStatusVO>().ok(
                tenantDeletionService.currentDeletionStatus());
    }
}
