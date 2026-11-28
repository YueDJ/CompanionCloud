package xiaozhi.modules.platform.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UpdateTenantQuotaDTO {
    @NotNull(message = "伙伴配额不能为空")
    @Min(value = 1, message = "伙伴配额至少为1")
    @Max(value = 100000, message = "伙伴配额过大")
    private Integer maxDevices;

    @NotNull(message = "人格配额不能为空")
    @Min(value = 1, message = "人格配额至少为1")
    @Max(value = 100000, message = "人格配额过大")
    private Integer maxAgents;
}
