package xiaozhi.common.tenant;

import java.util.concurrent.Callable;

import org.apache.commons.lang3.StringUtils;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.modules.security.user.SecurityUser;

/**
 * 租户上下文。
 *
 * <p>普通业务请求优先使用登录用户所属租户。公开 OTA、设备配置下发等受信任的
 * 系统链路可以在明确的短作用域内绕过租户 SQL 注入，但不能从请求参数接受租户 ID。</p>
 */
public final class TenantContext {
    private static final ThreadLocal<String> TENANT_ID = new ThreadLocal<>();
    private static final ThreadLocal<Integer> SYSTEM_SCOPE_DEPTH = ThreadLocal.withInitial(() -> 0);

    private TenantContext() {
    }

    public static String getTenantId() {
        String tenantId = TENANT_ID.get();
        if (StringUtils.isNotBlank(tenantId)) {
            return tenantId;
        }
        return SecurityUser.getTenantId();
    }

    public static String requireTenantId() {
        String tenantId = getTenantId();
        if (StringUtils.isBlank(tenantId)) {
            throw new RenException(ErrorCode.TENANT_NOT_ASSIGNED);
        }
        return tenantId;
    }

    public static void setTenantId(String tenantId) {
        if (StringUtils.isBlank(tenantId)) {
            TENANT_ID.remove();
        } else {
            TENANT_ID.set(tenantId);
        }
    }

    public static boolean isSystemScope() {
        return SYSTEM_SCOPE_DEPTH.get() > 0;
    }

    public static <T> T callAsSystem(Callable<T> action) {
        enterSystemScope();
        try {
            return action.call();
        } catch (RuntimeException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("System tenant scope failed", exception);
        } finally {
            exitSystemScope();
        }
    }

    public static void runAsSystem(Runnable action) {
        callAsSystem(() -> {
            action.run();
            return null;
        });
    }

    private static void enterSystemScope() {
        SYSTEM_SCOPE_DEPTH.set(SYSTEM_SCOPE_DEPTH.get() + 1);
    }

    private static void exitSystemScope() {
        int depth = SYSTEM_SCOPE_DEPTH.get() - 1;
        if (depth <= 0) {
            SYSTEM_SCOPE_DEPTH.remove();
        } else {
            SYSTEM_SCOPE_DEPTH.set(depth);
        }
    }

    public static void clear() {
        TENANT_ID.remove();
        SYSTEM_SCOPE_DEPTH.remove();
    }
}
