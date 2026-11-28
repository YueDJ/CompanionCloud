package xiaozhi.modules.platform.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class CreatePlatformTenantDTO {
    @NotBlank(message = "空间名称不能为空")
    @Size(max = 100, message = "空间名称过长")
    private String name;

    @NotBlank(message = "owner 用户名不能为空")
    @Size(max = 50, message = "owner 用户名过长")
    private String ownerUsername;

    @Min(value = 1, message = "伙伴配额至少为1")
    @Max(value = 100000, message = "伙伴配额过大")
    @NotNull(message = "伙伴配额不能为空")
    private Integer maxDevices = 100;

    @Min(value = 1, message = "人格配额至少为1")
    @Max(value = 100000, message = "人格配额过大")
    @NotNull(message = "人格配额不能为空")
    private Integer maxAgents = 100;
}
