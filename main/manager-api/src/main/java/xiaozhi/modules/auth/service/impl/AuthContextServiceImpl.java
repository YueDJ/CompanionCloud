package xiaozhi.modules.auth.service.impl;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import xiaozhi.modules.auth.service.AuthContextService;
import xiaozhi.modules.auth.vo.AuthContextVO;
import xiaozhi.modules.auth.vo.MembershipSummaryVO;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.platform.service.PlatformAdminService;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.entity.TenantMemberEntity;
import xiaozhi.modules.tenant.service.TenantMembershipService;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.common.tenant.TenantContext;

@Service
public class AuthContextServiceImpl implements AuthContextService {
    private final TenantMembershipService membershipService;
    private final TenantScopeService scopeService;
    private final PlatformAdminService platformAdminService;
    private final TenantDao tenantDao;

    public AuthContextServiceImpl(TenantMembershipService membershipService,
            TenantScopeService scopeService, PlatformAdminService platformAdminService,
            TenantDao tenantDao) {
        this.membershipService = membershipService;
        this.scopeService = scopeService;
        this.platformAdminService = platformAdminService;
        this.tenantDao = tenantDao;
    }

    @Override
    public AuthContextVO getContext() {
        Long userId = SecurityUser.getUserId();
        List<TenantMemberEntity> rows = membershipService.listActiveForUser(userId);
        List<MembershipSummaryVO> memberships = new ArrayList<>();
        for (TenantMemberEntity row : rows) {
            TenantEntity tenant = tenantDao.selectById(row.getTenantId());
            if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())) {
                continue;
            }
            MembershipSummaryVO summary = new MembershipSummaryVO();
            summary.setTenantId(row.getTenantId());
            summary.setTenantName(tenant.getName());
            summary.setRole(row.getRole());
            summary.setStatus(row.getStatus());
            memberships.add(summary);
        }

        AuthContextVO context = new AuthContextVO();
        context.setUserId(userId);
        context.setUsername(SecurityUser.getUser().getUsername());
        context.setPlatformAdmin(platformAdminService.isActive(userId));
        context.setMemberships(memberships);
        if (TenantContext.getScopeId() != null) {
            context.setCurrentScope(scopeService.requireCurrentScope());
        } else if (memberships.size() == 1) {
            context.setCurrentScope(scopeService.createMemberScope(memberships.get(0).getTenantId()));
        }
        return context;
    }

    @Override
    public TenantScopeVO selectTenant(String tenantId) {
        if (TenantContext.getScopeId() != null) {
            scopeService.logoutCurrentScope();
        }
        return scopeService.createMemberScope(tenantId);
    }

    @Override
    public void logoutScope() {
        scopeService.logoutCurrentScope();
    }
}
