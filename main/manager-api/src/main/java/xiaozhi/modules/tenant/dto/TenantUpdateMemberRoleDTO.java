package xiaozhi.modules.tenant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class TenantUpdateMemberRoleDTO {
    @NotBlank(message = "租户角色不能为空")
    @Pattern(regexp = "admin|member", message = "租户成员角色只能是admin或member")
    private String role;
}
