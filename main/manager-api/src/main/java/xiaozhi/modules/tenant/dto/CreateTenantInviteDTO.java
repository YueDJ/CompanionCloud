package xiaozhi.modules.tenant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreateTenantInviteDTO {
    @NotBlank(message = "邀请目标不能为空")
    @Size(max = 128, message = "邀请目标过长")
    private String target;

    @Pattern(regexp = "username|email|phone", message = "邀请目标类型不合法")
    private String targetType = "username";

    @NotBlank(message = "空间角色不能为空")
    @Pattern(regexp = "admin|member", message = "空间邀请角色只能是admin或member")
    private String role;
}
