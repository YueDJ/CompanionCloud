package xiaozhi.modules.platform.service.impl;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.apache.commons.lang3.StringUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.utils.UsernameUtils;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.platform.dto.CreatePlatformTenantDTO;
import xiaozhi.modules.platform.dto.UpdateTenantQuotaDTO;
import xiaozhi.modules.platform.service.PlatformAdminService;
import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.platform.service.PlatformTenantService;
import xiaozhi.modules.platform.vo.PlatformOverviewVO;
import xiaozhi.modules.platform.vo.PlatformTenantCreatedVO;
import xiaozhi.modules.platform.vo.PlatformTenantVO;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.sys.dao.SysUserDao;
import xiaozhi.modules.sys.entity.SysUserEntity;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.dao.TenantDeleteJobDao;
import xiaozhi.modules.tenant.entity.TenantDeleteJobEntity;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.service.TenantInvitationService;
import xiaozhi.modules.tenant.service.TenantMembershipService;
import xiaozhi.modules.tenant.service.TenantQuotaService;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.modules.tenant.vo.InvitationCreatedVO;
import xiaozhi.modules.tenant.vo.TenantQuotaSnapshot;
import xiaozhi.common.tenant.TenantContext;

@Service
public class PlatformTenantServiceImpl implements PlatformTenantService {
    private final PlatformAdminService platformAdminService;
    private final PlatformAuditService auditService;
    private final TenantDao tenantDao;
    private final TenantDeleteJobDao deleteJobDao;
    private final SysUserDao userDao;
    private final TenantMembershipService membershipService;
    private final TenantInvitationService invitationService;
    private final TenantScopeService scopeService;
    private final TenantQuotaService quotaService;
    private final JdbcTemplate jdbcTemplate;

    public PlatformTenantServiceImpl(PlatformAdminService platformAdminService,
            PlatformAuditService auditService, TenantDao tenantDao, TenantDeleteJobDao deleteJobDao,
            SysUserDao userDao, TenantMembershipService membershipService,
            TenantInvitationService invitationService, TenantScopeService scopeService,
            TenantQuotaService quotaService,
            JdbcTemplate jdbcTemplate) {
        this.platformAdminService = platformAdminService;
        this.auditService = auditService;
        this.tenantDao = tenantDao;
        this.deleteJobDao = deleteJobDao;
        this.userDao = userDao;
        this.membershipService = membershipService;
        this.invitationService = invitationService;
        this.scopeService = scopeService;
        this.quotaService = quotaService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public PlatformOverviewVO overview() {
        platformAdminService.requirePlatformAdmin();
        PlatformOverviewVO vo = new PlatformOverviewVO();
        vo.setTotalTenants(count("SELECT COUNT(*) FROM sys_tenant WHERE status <> 4"));
        vo.setActiveTenants(count("SELECT COUNT(*) FROM sys_tenant WHERE status = 1"));
        vo.setSuspendedTenants(count("SELECT COUNT(*) FROM sys_tenant WHERE status = 0"));
        vo.setPendingDeleteTenants(count("SELECT COUNT(*) FROM sys_tenant WHERE status IN (2,3)"));
        vo.setTotalUsers(count("SELECT COUNT(*) FROM sys_user"));
        vo.setTotalMembers(count("SELECT COUNT(*) FROM sys_tenant_member WHERE status = 'active'"));
        vo.setTotalDevices(count("SELECT COUNT(*) FROM ai_device"));
        vo.setTotalAgents(count("SELECT COUNT(*) FROM ai_agent"));
        vo.setRunningDeleteJobs(count("SELECT COUNT(*) FROM sys_tenant_delete_job WHERE status IN ('pending','running','retry')"));
        vo.setFailedDeleteJobs(count("SELECT COUNT(*) FROM sys_tenant_delete_job WHERE status = 'failed'"));
        auditService.requireRecord("PLATFORM_OVERVIEW_VIEW", null, "success", Map.of());
        return vo;
    }

    @Override
    public List<PlatformTenantVO> listTenants(String keyword, Integer status) {
        platformAdminService.requirePlatformAdmin();
        LambdaQueryWrapper<TenantEntity> query = new LambdaQueryWrapper<TenantEntity>()
                .ne(TenantEntity::getStatus, 4)
                .eq(status != null, TenantEntity::getStatus, status)
                .and(StringUtils.isNotBlank(keyword), wrapper -> wrapper
                        .like(TenantEntity::getName, keyword)
                        .or().like(TenantEntity::getId, keyword)
                        .or().like(TenantEntity::getCode, keyword))
                .orderByDesc(TenantEntity::getCreateDate);
        List<PlatformTenantVO> result = tenantDao.selectList(query).stream().map(this::toVO).toList();
        auditService.requireRecord("PLATFORM_TENANT_LIST_VIEW", null, "success",
                Map.of("count", result.size()));
        return result;
    }

    @Override
    public PlatformTenantVO detail(String tenantId) {
        platformAdminService.requirePlatformAdmin();
        PlatformTenantVO vo = toVO(requireTenant(tenantId));
        auditService.requireRecord("PLATFORM_TENANT_DETAIL_VIEW", tenantId, "success", Map.of());
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PlatformTenantCreatedVO create(CreatePlatformTenantDTO dto) {
        platformAdminService.requirePlatformAdmin();
        String id = UUID.randomUUID().toString().replace("-", "");
        Date now = new Date();
        TenantEntity tenant = new TenantEntity();
        tenant.setId(id);
        tenant.setName(dto.getName().trim());
        tenant.setCode("space-" + id);
        tenant.setStatus(1);
        tenant.setMaxDevices(dto.getMaxDevices());
        tenant.setMaxAgents(dto.getMaxAgents());
        tenant.setCreator(String.valueOf(SecurityUser.getUserId()));
        tenant.setCreateDate(now);
        tenant.setUpdater(String.valueOf(SecurityUser.getUserId()));
        tenant.setUpdateDate(now);
        tenantDao.insert(tenant);

        InvitationCreatedVO invitation = invitationService.createOwnerInvite(
                id, dto.getOwnerUsername(), SecurityUser.getUserId());
        PlatformTenantCreatedVO result = new PlatformTenantCreatedVO();
        result.setTenant(toVO(tenant));
        result.setOwnerInvitation(invitation);
        auditService.requireRecord("PLATFORM_TENANT_CREATE", id, "success",
                Map.of("inviteId", invitation.getInviteId(), "name", tenant.getName()));
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PlatformTenantVO updateQuotas(String tenantId, UpdateTenantQuotaDTO dto) {
        platformAdminService.requirePlatformAdmin();
        TenantEntity tenant = requireTenant(tenantId);
        if (!Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        Integer oldMaxDevices = tenant.getMaxDevices();
        Integer oldMaxAgents = tenant.getMaxAgents();
        TenantQuotaSnapshot updated = quotaService.updateLimits(
                tenantId, dto.getMaxDevices(), dto.getMaxAgents());
        auditService.requireRecord("PLATFORM_TENANT_QUOTA_UPDATE", tenantId, "success",
                Map.of(
                        "oldMaxDevices", oldMaxDevices == null ? 0 : oldMaxDevices,
                        "newMaxDevices", updated.maxDevices(),
                        "oldMaxAgents", oldMaxAgents == null ? 0 : oldMaxAgents,
                        "newMaxAgents", updated.maxAgents(),
                        "deviceCount", updated.deviceCount(),
                        "agentCount", updated.agentCount()));
        return toVO(requireTenant(tenantId));
    }

    @Override
    public TenantScopeVO enter(String tenantId) {
        platformAdminService.requirePlatformAdmin();
        TenantEntity tenant = requireTenant(tenantId);
        if (!Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        if (TenantContext.getScopeId() != null) {
            scopeService.logoutCurrentScope();
        }
        TenantScopeVO scope = scopeService.createPlatformScope(tenantId);
        auditService.requireRecord("PLATFORM_TENANT_ENTER", tenantId, "success",
                Map.of("scopeId", scope.getScopeId(), "expiresAt", scope.getExpiresAt()));
        return scope;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transferOwner(String tenantId, String targetUsername) {
        platformAdminService.requirePlatformAdmin();
        TenantEntity tenant = requireTenant(tenantId);
        if (!Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        String normalizedUsername = UsernameUtils.normalize(targetUsername);
        SysUserEntity target = userDao.selectOne(new LambdaQueryWrapper<SysUserEntity>()
                .apply("LOWER(username) = {0}", normalizedUsername));
        if (target == null || !Integer.valueOf(1).equals(target.getStatus())) {
            throw new RenException(ErrorCode.RESOURCE_NOT_FOUND, "目标 owner 账号不存在或已停用");
        }
        Long oldOwner = tenant.getOwnerUserId();
        List<Long> activeOwners = membershipService.listActiveForTenant(tenantId).stream()
                .filter(member -> "owner".equals(member.getRole()))
                .map(member -> member.getUserId())
                .toList();
        if ((oldOwner == null && !activeOwners.isEmpty())
                || (oldOwner != null && (activeOwners.size() != 1
                        || !oldOwner.equals(activeOwners.get(0))))) {
            throw new RenException(ErrorCode.TENANT_OWNER_CONFLICT);
        }
        if (target.getId().equals(oldOwner)) {
            return;
        }
        membershipService.transferOwner(tenantId, oldOwner, target.getId(), SecurityUser.getUserId());
        tenant.setOwnerUserId(target.getId());
        tenant.setUpdater(String.valueOf(SecurityUser.getUserId()));
        tenant.setUpdateDate(new Date());
        tenantDao.updateById(tenant);
        auditService.requireRecord("PLATFORM_TENANT_OWNER_TRANSFER", tenantId, "success",
                Map.of("oldOwnerUserId", oldOwner == null ? 0 : oldOwner, "newOwnerUserId", target.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InvitationCreatedVO inviteOwner(String tenantId, String targetUsername) {
        platformAdminService.requirePlatformAdmin();
        TenantEntity tenant = requireTenant(tenantId);
        if (!Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        InvitationCreatedVO invitation = invitationService.createOwnerInvite(
                tenantId, targetUsername, SecurityUser.getUserId());
        auditService.requireRecord("PLATFORM_TENANT_OWNER_INVITATION", tenantId, "success",
                Map.of("inviteId", invitation.getInviteId()));
        return invitation;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void suspend(String tenantId) {
        platformAdminService.requirePlatformAdmin();
        TenantEntity tenant = requireTenant(tenantId);
        if (!Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        tenant.setStatus(0);
        tenant.setUpdater(String.valueOf(SecurityUser.getUserId()));
        tenant.setUpdateDate(new Date());
        tenantDao.updateById(tenant);
        scopeService.invalidateTenant(tenantId);
        auditService.requireRecord("PLATFORM_TENANT_SUSPEND", tenantId, "success", Map.of());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restore(String tenantId) {
        platformAdminService.requirePlatformAdmin();
        TenantEntity tenant = requireTenant(tenantId);
        if (!Integer.valueOf(0).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_LIFECYCLE_CONFLICT);
        }
        tenant.setStatus(1);
        tenant.setUpdater(String.valueOf(SecurityUser.getUserId()));
        tenant.setUpdateDate(new Date());
        tenantDao.updateById(tenant);
        auditService.requireRecord("PLATFORM_TENANT_RESTORE", tenantId, "success", Map.of());
    }

    private PlatformTenantVO toVO(TenantEntity tenant) {
        PlatformTenantVO vo = new PlatformTenantVO();
        vo.setId(tenant.getId());
        vo.setName(tenant.getName());
        vo.setCode(tenant.getCode());
        vo.setStatus(tenant.getStatus());
        vo.setOwnerUserId(tenant.getOwnerUserId());
        vo.setMaxDevices(tenant.getMaxDevices());
        vo.setMaxAgents(tenant.getMaxAgents());
        vo.setCreateDate(tenant.getCreateDate());
        vo.setDeleteAfter(tenant.getDeleteAfter());
        vo.setDeleteCompletedAt(tenant.getDeleteCompletedAt());
        if (tenant.getOwnerUserId() != null) {
            SysUserEntity owner = userDao.selectById(tenant.getOwnerUserId());
            vo.setOwnerUsername(owner == null ? null : owner.getUsername());
        }
        vo.setMemberCount(count("SELECT COUNT(*) FROM sys_tenant_member WHERE tenant_id = ? AND status = 'active'",
                tenant.getId()));
        vo.setDeviceCount(count("SELECT COUNT(*) FROM ai_device WHERE tenant_id = ?", tenant.getId()));
        vo.setAgentCount(count("SELECT COUNT(*) FROM ai_agent WHERE tenant_id = ?", tenant.getId()));
        TenantDeleteJobEntity job = deleteJobDao.selectOne(new LambdaQueryWrapper<TenantDeleteJobEntity>()
                .eq(TenantDeleteJobEntity::getTenantId, tenant.getId())
                .orderByDesc(TenantDeleteJobEntity::getCreatedAt)
                .last("LIMIT 1"));
        vo.setDeleteJobStatus(job == null ? null : job.getStatus());
        return vo;
    }

    private TenantEntity requireTenant(String tenantId) {
        TenantEntity tenant = tenantDao.selectById(tenantId);
        if (tenant == null) {
            throw new RenException(ErrorCode.TENANT_NOT_FOUND);
        }
        return tenant;
    }

    private long count(String sql, Object... args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }
}
