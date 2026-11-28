package xiaozhi.modules.tenant.vo;

import lombok.Data;

@Data
public class UserCandidateVO {
    private Long userId;
    private String username;
    private Integer accountStatus;
    private String tenantRole;
}
