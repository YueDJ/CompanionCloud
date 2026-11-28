package xiaozhi.modules.auth.controller;

import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.common.utils.Result;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.tenant.service.UserCandidateSearchService;
import xiaozhi.modules.tenant.vo.UserCandidateSearchVO;

@RestController
@RequestMapping("/auth")
@Validated
@AllArgsConstructor
public class UserCandidateController {
    private final UserCandidateSearchService candidateSearchService;

    @GetMapping("/user-candidates")
    public Result<UserCandidateSearchVO> candidates(
            @RequestParam(defaultValue = "") @Size(max = 50) String keyword,
            @RequestHeader(value = TenantContext.SCOPE_HEADER, required = false) String scopeId) {
        return new Result<UserCandidateSearchVO>().ok(candidateSearchService.search(
                SecurityUser.getUserId(), keyword, scopeId));
    }
}
