package xiaozhi.modules.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class TransferTenantOwnerDTO {
    @NotBlank(message = "新 owner 用户名不能为空")
    @Size(max = 50, message = "新 owner 用户名过长")
    private String username;
}
