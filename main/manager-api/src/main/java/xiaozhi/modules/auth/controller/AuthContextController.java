package xiaozhi.modules.auth.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.AllArgsConstructor;
import xiaozhi.common.utils.Result;
import xiaozhi.modules.auth.service.AuthContextService;
import xiaozhi.modules.auth.vo.AuthContextVO;
import xiaozhi.modules.auth.vo.TenantScopeVO;

@RestController
@RequestMapping("/auth")
@AllArgsConstructor
public class AuthContextController {
    private final AuthContextService authContextService;

    @GetMapping("/context")
    public Result<AuthContextVO> context() {
        return new Result<AuthContextVO>().ok(authContextService.getContext());
    }

    @PostMapping("/tenants/{tenantId}/select")
    public Result<TenantScopeVO> select(@PathVariable String tenantId) {
        return new Result<TenantScopeVO>().ok(authContextService.selectTenant(tenantId));
    }

    @PostMapping("/tenant-scope/logout")
    public Result<Void> logout() {
        authContextService.logoutScope();
        return new Result<>();
    }
}
