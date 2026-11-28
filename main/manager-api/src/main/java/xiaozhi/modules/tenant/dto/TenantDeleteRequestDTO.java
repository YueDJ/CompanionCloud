package xiaozhi.modules.tenant.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TenantDeleteRequestDTO {
    @Size(max = 500, message = "申请原因不能超过500个字符")
    private String reason;
}
