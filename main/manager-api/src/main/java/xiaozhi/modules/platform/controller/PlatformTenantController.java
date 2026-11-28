package xiaozhi.modules.platform.controller;

import java.util.List;

import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.AllArgsConstructor;
import xiaozhi.common.utils.Result;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.platform.dto.CreatePlatformTenantDTO;
import xiaozhi.modules.platform.dto.TransferTenantOwnerDTO;
import xiaozhi.modules.platform.dto.UpdateTenantQuotaDTO;
import xiaozhi.modules.platform.service.PlatformTenantService;
import xiaozhi.modules.platform.vo.PlatformOverviewVO;
import xiaozhi.modules.platform.vo.PlatformTenantCreatedVO;
import xiaozhi.modules.platform.vo.PlatformTenantVO;
import xiaozhi.modules.platform.entity.PlatformAuditEntity;
import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.tenant.entity.TenantDeleteJobEntity;
import xiaozhi.modules.tenant.dto.TenantDeleteRequestDTO;
import xiaozhi.modules.tenant.service.TenantDeletionService;
import xiaozhi.modules.tenant.vo.InvitationCreatedVO;

@RestController
@RequestMapping("/platform")
@RequiresPermissions("sys:platform:admin")
@AllArgsConstructor
public class PlatformTenantController {
    private final PlatformTenantService platformTenantService;
    private final TenantDeletionService tenantDeletionService;
    private final PlatformAuditService platformAuditService;

    @GetMapping("/overview")
    public Result<PlatformOverviewVO> overview() {
        return new Result<PlatformOverviewVO>().ok(platformTenantService.overview());
    }

    @GetMapping("/tenants")
    public Result<List<PlatformTenantVO>> tenants(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer status) {
        return new Result<List<PlatformTenantVO>>().ok(platformTenantService.listTenants(keyword, status));
    }

    @GetMapping("/tenants/{tenantId}")
    public Result<PlatformTenantVO> detail(@PathVariable String tenantId) {
        return new Result<PlatformTenantVO>().ok(platformTenantService.detail(tenantId));
    }

    @PostMapping("/tenants")
    public Result<PlatformTenantCreatedVO> create(
            @RequestBody @Validated CreatePlatformTenantDTO dto) {
        return new Result<PlatformTenantCreatedVO>().ok(platformTenantService.create(dto));
    }

    @PutMapping("/tenants/{tenantId}/quotas")
    public Result<PlatformTenantVO> updateQuotas(@PathVariable String tenantId,
            @RequestBody @Validated UpdateTenantQuotaDTO dto) {
        return new Result<PlatformTenantVO>().ok(platformTenantService.updateQuotas(tenantId, dto));
    }

    @PostMapping("/tenants/{tenantId}/owner")
    public Result<Void> transferOwner(@PathVariable String tenantId,
            @RequestBody @Validated TransferTenantOwnerDTO dto) {
        platformTenantService.transferOwner(tenantId, dto.getUsername());
        return new Result<>();
    }

    @PostMapping("/tenants/{tenantId}/owner/invitation")
    public Result<InvitationCreatedVO> inviteOwner(@PathVariable String tenantId,
            @RequestBody @Validated TransferTenantOwnerDTO dto) {
        return new Result<InvitationCreatedVO>().ok(
                platformTenantService.inviteOwner(tenantId, dto.getUsername()));
    }

    @PostMapping("/tenants/{tenantId}/suspend")
    public Result<Void> suspend(@PathVariable String tenantId) {
        platformTenantService.suspend(tenantId);
        return new Result<>();
    }

    @PostMapping("/tenants/{tenantId}/restore")
    public Result<Void> restore(@PathVariable String tenantId) {
        platformTenantService.restore(tenantId);
        return new Result<>();
    }

    @PostMapping("/tenants/{tenantId}/enter")
    public Result<TenantScopeVO> enter(@PathVariable String tenantId) {
        return new Result<TenantScopeVO>().ok(platformTenantService.enter(tenantId));
    }

    @DeleteMapping("/tenants/{tenantId}")
    public Result<Void> delete(@PathVariable String tenantId) {
        tenantDeletionService.platformRequest(tenantId);
        return new Result<>();
    }

    @PostMapping("/tenants/{tenantId}/delete/approve")
    public Result<Void> approveDeletion(@PathVariable String tenantId) {
        tenantDeletionService.approve(tenantId);
        return new Result<>();
    }

    @PostMapping("/tenants/{tenantId}/delete/reject")
    public Result<Void> rejectDeletion(@PathVariable String tenantId,
            @RequestBody(required = false) TenantDeleteRequestDTO dto) {
        tenantDeletionService.reject(tenantId, dto == null ? null : dto.getReason());
        return new Result<>();
    }

    @GetMapping("/delete-jobs")
    public Result<List<TenantDeleteJobEntity>> deleteJobs() {
        return new Result<List<TenantDeleteJobEntity>>().ok(tenantDeletionService.listJobs());
    }

    @PostMapping("/delete-jobs/{jobId}/retry")
    public Result<Void> retry(@PathVariable Long jobId) {
        tenantDeletionService.retry(jobId);
        return new Result<>();
    }

    @GetMapping("/audit-logs")
    public Result<List<PlatformAuditEntity>> auditLogs(
            @RequestParam(defaultValue = "100") int limit,
            @RequestParam(required = false) String tenantId,
            @RequestParam(required = false) String action) {
        return new Result<List<PlatformAuditEntity>>().ok(
                platformAuditService.listRecent(limit, tenantId, action));
    }
}
