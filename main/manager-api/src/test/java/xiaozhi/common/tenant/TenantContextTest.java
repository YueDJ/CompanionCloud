package xiaozhi.common.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class TenantContextTest {

    @AfterEach
    void cleanup() {
        TenantContext.clear();
    }

    @Test
    void tenantIdCanBeSetAndCleared() {
        TenantContext.setTenantId("tenant-a");
        assertEquals("tenant-a", TenantContext.getTenantId());

        TenantContext.clear();
        assertNull(TenantContext.getTenantId());
    }

    @Test
    void systemScopeIsNestedAndRestored() {
        assertFalse(TenantContext.isSystemScope());

        TenantContext.runAsSystem(() -> {
            assertTrue(TenantContext.isSystemScope());
            TenantContext.runAsSystem(() -> assertTrue(TenantContext.isSystemScope()));
            assertTrue(TenantContext.isSystemScope());
        });

        assertFalse(TenantContext.isSystemScope());
    }

    @Test
    void systemScopeIsClearedWhenActionFails() {
        try {
            TenantContext.callAsSystem(() -> {
                throw new IllegalStateException("boom");
            });
        } catch (IllegalStateException expected) {
            assertEquals("boom", expected.getMessage());
        }

        assertFalse(TenantContext.isSystemScope());
    }
}
