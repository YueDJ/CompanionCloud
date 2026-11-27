package xiaozhi.modules.tenant.service;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.tenant.enums.TenantRole;

@Component
public class TenantAccessGuard {

    public String requireMember() {
        String tenantId = TenantContext.requireTenantId();
        if (StringUtils.isBlank(tenantId)) {
            throw new RenException(ErrorCode.TENANT_NOT_ASSIGNED);
        }
        return tenantId;
    }

    public void requireResourceManager() {
        if (SecurityUser.isSuperAdmin()) {
            return;
        }
        requireMember();
        if (!currentRole().canManageResources()) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }
    }

    public void requireMemberManager() {
        if (SecurityUser.isSuperAdmin()) {
            return;
        }
        requireMember();
        if (!currentRole().canManageMembers()) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }
    }

    public TenantRole currentRole() {
        String role = SecurityUser.getTenantRole();
        try {
            return TenantRole.from(role);
        } catch (IllegalArgumentException exception) {
            throw new RenException(ErrorCode.TENANT_ROLE_INVALID);
        }
    }
}
