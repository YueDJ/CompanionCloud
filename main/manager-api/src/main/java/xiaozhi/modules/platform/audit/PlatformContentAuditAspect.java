package xiaozhi.modules.platform.audit;

import java.util.Map;

import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.stereotype.Component;

import xiaozhi.common.tenant.TenantContext;
import xiaozhi.modules.platform.service.PlatformAuditService;

/**
 * Every platform-scoped content request is audited before controller execution.
 * Because the audit insert is synchronous, an audit outage blocks writes and reads fail closed.
 */
@Aspect
@Component
public class PlatformContentAuditAspect {
    private final PlatformAuditService auditService;

    public PlatformContentAuditAspect(PlatformAuditService auditService) {
        this.auditService = auditService;
    }

    @Before("execution(* xiaozhi.modules..controller..*(..))"
            + " && !within(xiaozhi.modules.platform.controller..*)"
            + " && !within(xiaozhi.modules.auth.controller..*)")
    public void auditPlatformContentAccess() {
        if (TenantContext.isPlatformScope()) {
            auditService.requireRecord("PLATFORM_CONTENT_ACCESS",
                    TenantContext.getTenantId(), "started",
                    Map.of("scopeId", String.valueOf(TenantContext.getScopeId())));
        }
    }
}
