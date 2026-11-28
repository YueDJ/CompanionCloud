package xiaozhi.common.tenant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import net.sf.jsqlparser.expression.StringValue;
import xiaozhi.modules.auth.vo.TenantScopeVO;

class CompanionTenantLineHandlerTest {
    private final CompanionTenantLineHandler handler = new CompanionTenantLineHandler();

    @AfterEach
    void cleanup() {
        TenantContext.clear();
    }

    @Test
    void onlyBusinessTablesReceiveTenantFilter() {
        TenantContext.setTenantId("tenant-a");

        assertFalse(handler.ignoreTable("ai_agent"));
        assertFalse(handler.ignoreTable("ai_device"));
        assertFalse(handler.ignoreTable("ai_rag_dataset"));
        assertTrue(handler.ignoreTable("ai_model_config"));
        assertTrue(handler.ignoreTable("sys_user"));
    }

    @Test
    void tenantIdIsEscapedAsSqlStringValue() {
        TenantContext.setTenantId("tenant-a");

        StringValue value = assertInstanceOf(StringValue.class, handler.getTenantId());
        assertEquals("tenant-a", value.getValue());
    }

    @Test
    void explicitSystemScopeBypassesTenantFilter() {
        TenantContext.setTenantId("tenant-a");

        TenantContext.runAsSystem(() -> assertTrue(handler.ignoreTable("ai_agent")));
    }

    @Test
    void platformScopeStillAppliesTenantFilter() {
        TenantScopeVO scope = new TenantScopeVO();
        scope.setScopeId("scope-platform");
        scope.setScopeType(TenantScopeVO.PLATFORM_SCOPE);
        scope.setTenantId("tenant-a");
        TenantContext.setScope(scope);

        assertFalse(handler.ignoreTable("ai_agent"));
        StringValue value = assertInstanceOf(StringValue.class, handler.getTenantId());
        assertEquals("tenant-a", value.getValue());
    }
}
