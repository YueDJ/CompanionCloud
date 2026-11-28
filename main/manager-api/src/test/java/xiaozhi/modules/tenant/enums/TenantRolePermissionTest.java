package xiaozhi.modules.tenant.enums;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TenantRolePermissionTest {

    @Test
    void permissionMatrixIsEnforcedByRoleCapabilities() {
        assertTrue(TenantRole.OWNER.canManageResources());
        assertTrue(TenantRole.OWNER.canManageMembers());

        assertTrue(TenantRole.ADMIN.canManageResources());
        assertFalse(TenantRole.ADMIN.canManageMembers());

        assertFalse(TenantRole.MEMBER.canManageResources());
        assertFalse(TenantRole.MEMBER.canManageMembers());
    }
}
