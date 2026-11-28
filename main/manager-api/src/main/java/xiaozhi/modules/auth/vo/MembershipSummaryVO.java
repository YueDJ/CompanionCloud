package xiaozhi.modules.auth.vo;

import lombok.Data;

@Data
public class MembershipSummaryVO {
    private String tenantId;
    private String tenantName;
    private String role;
    private String status;
}
