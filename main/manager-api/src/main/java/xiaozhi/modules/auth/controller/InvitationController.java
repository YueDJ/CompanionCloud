package xiaozhi.modules.auth.controller;

import org.apache.commons.lang3.StringUtils;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import lombok.AllArgsConstructor;
import xiaozhi.common.constant.Constant;
import xiaozhi.common.utils.Result;
import xiaozhi.modules.tenant.dto.AcceptInvitationDTO;
import xiaozhi.modules.tenant.service.TenantInvitationService;
import xiaozhi.modules.tenant.vo.InvitationInfoVO;
import xiaozhi.modules.tenant.vo.TenantInfoVO;

@RestController
@RequestMapping("/auth/invitations")
@AllArgsConstructor
public class InvitationController {
    private final TenantInvitationService invitationService;

    @GetMapping("/{token}")
    public Result<InvitationInfoVO> info(@PathVariable String token) {
        return new Result<InvitationInfoVO>().ok(invitationService.getInfo(token));
    }

    @PostMapping("/{token}/accept")
    public Result<TenantInfoVO> accept(@PathVariable String token,
            @RequestHeader(value = Constant.AUTHORIZATION, required = false) String authorization,
            @RequestBody @Validated AcceptInvitationDTO dto) {
        String bearer = authorization != null && authorization.startsWith("Bearer ")
                ? authorization.substring("Bearer ".length())
                : null;
        return new Result<TenantInfoVO>().ok(invitationService.accept(
                token, bearer, dto.getUsername(), dto.getPassword()));
    }
}
