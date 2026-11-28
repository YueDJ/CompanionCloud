package xiaozhi.modules.tenant.service;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.tenant.enums.TenantRole;

@Component
public class TenantAccessGuard {
    private final TenantScopeService tenantScopeService;

    public TenantAccessGuard(TenantScopeService tenantScopeService) {
        this.tenantScopeService = tenantScopeService;
    }

    public String requireMember() {
        TenantScopeVO scope = tenantScopeService.requireCurrentScope();
        String tenantId = scope.getTenantId();
        if (StringUtils.isBlank(tenantId)) {
            throw new RenException(ErrorCode.TENANT_NOT_ASSIGNED);
        }
        TenantContext.setScope(scope);
        return tenantId;
    }

    public void requireResourceManager() {
        TenantScopeVO scope = tenantScopeService.requireCurrentScope();
        if (TenantScopeVO.PLATFORM_SCOPE.equals(scope.getScopeType())) {
            return;
        }
        requireMember();
        if (!currentRole().canManageResources()) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }
    }

    public void requireMemberManager() {
        TenantScopeVO scope = tenantScopeService.requireCurrentScope();
        if (!canManageMembers(scope)) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }
        requireMember();
    }

    public TenantRole currentRole() {
        String role = tenantScopeService.requireCurrentScope().getRole();
        try {
            return TenantRole.from(role);
        } catch (IllegalArgumentException exception) {
            throw new RenException(ErrorCode.TENANT_ROLE_INVALID);
        }
    }

    public boolean isPlatformScope() {
        return TenantScopeVO.PLATFORM_SCOPE.equals(
                tenantScopeService.requireCurrentScope().getScopeType());
    }

    public static boolean canManageMembers(TenantScopeVO scope) {
        return scope != null
                && (TenantScopeVO.PLATFORM_SCOPE.equals(scope.getScopeType())
                        || (TenantScopeVO.MEMBER_SCOPE.equals(scope.getScopeType())
                                && TenantRole.OWNER.value().equals(scope.getRole())));
    }
}
