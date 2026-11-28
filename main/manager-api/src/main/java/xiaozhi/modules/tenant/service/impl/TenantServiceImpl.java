package xiaozhi.modules.tenant.service.impl;

import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.service.impl.BaseServiceImpl;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.sys.dao.SysUserDao;
import xiaozhi.modules.sys.entity.SysUserEntity;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.dto.CreateTenantInviteDTO;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.entity.TenantMemberEntity;
import xiaozhi.modules.tenant.enums.TenantRole;
import xiaozhi.modules.tenant.service.TenantAccessGuard;
import xiaozhi.modules.tenant.service.TenantInvitationService;
import xiaozhi.modules.tenant.service.TenantMembershipService;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.modules.tenant.service.TenantService;
import xiaozhi.modules.tenant.vo.InvitationCreatedVO;
import xiaozhi.modules.tenant.vo.TenantInfoVO;
import xiaozhi.modules.tenant.vo.TenantInviteVO;
import xiaozhi.modules.tenant.vo.TenantMemberVO;

@Service
public class TenantServiceImpl extends BaseServiceImpl<TenantDao, TenantEntity> implements TenantService {
    private final TenantDao tenantDao;
    private final SysUserDao userDao;
    private final TenantAccessGuard accessGuard;
    private final TenantMembershipService membershipService;
    private final TenantInvitationService invitationService;
    private final TenantScopeService scopeService;
    private final PlatformAuditService auditService;

    public TenantServiceImpl(TenantDao tenantDao, SysUserDao userDao, TenantAccessGuard accessGuard,
            TenantMembershipService membershipService, TenantInvitationService invitationService,
            TenantScopeService scopeService, PlatformAuditService auditService) {
        this.tenantDao = tenantDao;
        this.userDao = userDao;
        this.accessGuard = accessGuard;
        this.membershipService = membershipService;
        this.invitationService = invitationService;
        this.scopeService = scopeService;
        this.auditService = auditService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @Deprecated(forRemoval = false)
    public String createPersonalTenant(Long userId, String username) {
        String tenantId = UUID.randomUUID().toString().replace("-", "");
        Date now = new Date();
        TenantEntity tenant = new TenantEntity();
        tenant.setId(tenantId);
        tenant.setName(StringUtils.defaultIfBlank(username, "用户") + "的空间");
        tenant.setCode("personal-" + userId);
        tenant.setOwnerUserId(userId);
        tenant.setStatus(1);
        tenant.setMaxDevices(100);
        tenant.setMaxAgents(100);
        tenant.setCreator(String.valueOf(userId));
        tenant.setCreateDate(now);
        tenant.setUpdater(String.valueOf(userId));
        tenant.setUpdateDate(now);
        tenantDao.insert(tenant);
        membershipService.addOrReactivate(tenantId, userId, TenantRole.OWNER.value(), userId);
        return tenantId;
    }

    @Override
    public TenantInfoVO getCurrentTenant() {
        String tenantId = accessGuard.requireMember();
        TenantEntity tenant = requireActiveTenant(tenantId);
        TenantScopeVO scope = scopeService.requireCurrentScope();
        TenantInfoVO vo = toInfo(tenant);
        vo.setCurrentUserRole(scope.getRole());
        vo.setScopeType(scope.getScopeType());
        vo.setPlatformMode(TenantScopeVO.PLATFORM_SCOPE.equals(scope.getScopeType()));
        return vo;
    }

    @Override
    public List<TenantMemberVO> listMembers() {
        String tenantId = accessGuard.requireMember();
        List<TenantMemberEntity> rows = membershipService.listActiveForTenant(tenantId);
        List<Long> userIds = rows.stream().map(TenantMemberEntity::getUserId).toList();
        Map<Long, SysUserEntity> users = userIds.isEmpty()
                ? Map.of()
                : userDao.selectByIds(userIds).stream()
                        .collect(Collectors.toMap(SysUserEntity::getId, Function.identity()));
        return rows.stream().map(row -> {
            SysUserEntity user = users.get(row.getUserId());
            TenantMemberVO vo = new TenantMemberVO();
            vo.setId(row.getUserId());
            vo.setUsername(user == null ? null : user.getUsername());
            vo.setTenantRole(row.getRole());
            vo.setStatus(user == null ? 0 : user.getStatus());
            vo.setJoinedAt(row.getJoinedAt());
            vo.setCreateDate(user == null ? row.getJoinedAt() : user.getCreateDate());
            return vo;
        }).toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMemberRole(Long userId, String role) {
        String tenantId = requireManagerScope();
        if (userId.equals(requireManagerAuthority(tenantId).getOwnerUserId())) {
            throw new RenException(ErrorCode.TENANT_OWNER_PROTECTED);
        }
        membershipService.changeRole(tenantId, userId, role, SecurityUser.getUserId());
        auditService.requireRecord("TENANT_MEMBER_ROLE_CHANGE", tenantId, "success",
                Map.of("targetUserId", userId, "role", role));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeMember(Long userId) {
        String tenantId = requireManagerScope();
        TenantEntity tenant = requireManagerAuthority(tenantId);
        if (userId.equals(tenant.getOwnerUserId())) {
            throw new RenException(ErrorCode.TENANT_OWNER_PROTECTED);
        }
        membershipService.remove(tenantId, userId, SecurityUser.getUserId());
        auditService.requireRecord("TENANT_MEMBER_REMOVE", tenantId, "success",
                Map.of("targetUserId", userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InvitationCreatedVO invite(CreateTenantInviteDTO dto) {
        String tenantId = requireManagerScope();
        requireManagerAuthority(tenantId);
        InvitationCreatedVO created = invitationService.create(tenantId, dto, SecurityUser.getUserId());
        auditService.requireRecord("TENANT_INVITATION_CREATE", tenantId, "success",
                Map.of("inviteId", created.getInviteId(), "role", dto.getRole()));
        return created;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public InvitationCreatedVO resendInvite(Long inviteId) {
        String tenantId = requireManagerScope();
        requireManagerAuthority(tenantId);
        InvitationCreatedVO created = invitationService.resend(
                tenantId, inviteId, SecurityUser.getUserId());
        auditService.requireRecord("TENANT_INVITATION_RESEND", tenantId, "success",
                Map.of("inviteId", created.getInviteId()));
        return created;
    }

    @Override
    public List<TenantInviteVO> listInvites() {
        String tenantId = requireManagerScope();
        requireManagerAuthority(tenantId);
        return invitationService.list(tenantId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void revokeInvite(Long inviteId) {
        String tenantId = requireManagerScope();
        requireManagerAuthority(tenantId);
        invitationService.revoke(tenantId, inviteId, SecurityUser.getUserId());
        auditService.requireRecord("TENANT_INVITATION_REVOKE", tenantId, "success",
                Map.of("inviteId", inviteId));
    }

    private String requireManagerScope() {
        String tenantId = accessGuard.requireMember();
        accessGuard.requireMemberManager();
        return tenantId;
    }

    private TenantEntity requireManagerAuthority(String tenantId) {
        TenantEntity tenant = requireActiveTenant(tenantId);
        if (accessGuard.isPlatformScope()) {
            return tenant;
        }
        TenantMemberEntity owner = membershipService.findActive(tenantId, SecurityUser.getUserId());
        if (owner == null || !TenantRole.OWNER.value().equals(owner.getRole())
                || tenant.getOwnerUserId() == null
                || !tenant.getOwnerUserId().equals(owner.getUserId())) {
            throw new RenException(ErrorCode.TENANT_OWNER_CONFLICT);
        }
        return tenant;
    }

    private TenantEntity requireActiveTenant(String tenantId) {
        TenantEntity tenant = requireTenant(tenantId);
        if (!Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_NOT_FOUND);
        }
        return tenant;
    }

    private TenantEntity requireTenant(String tenantId) {
        TenantEntity tenant = tenantDao.selectById(tenantId);
        if (tenant == null) {
            throw new RenException(ErrorCode.TENANT_NOT_FOUND);
        }
        return tenant;
    }

    private TenantInfoVO toInfo(TenantEntity tenant) {
        TenantInfoVO vo = new TenantInfoVO();
        vo.setId(tenant.getId());
        vo.setName(tenant.getName());
        vo.setCode(tenant.getCode());
        vo.setOwnerUserId(tenant.getOwnerUserId());
        vo.setStatus(tenant.getStatus());
        vo.setMaxDevices(tenant.getMaxDevices());
        vo.setMaxAgents(tenant.getMaxAgents());
        vo.setCreateDate(tenant.getCreateDate());
        vo.setDeleteAfter(tenant.getDeleteAfter());
        return vo;
    }
}
