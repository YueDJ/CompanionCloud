package xiaozhi.modules.auth.vo;

import java.util.List;

import lombok.Data;

@Data
public class AuthContextVO {
    private Long userId;
    private String username;
    private boolean platformAdmin;
    private List<MembershipSummaryVO> memberships;
    private TenantScopeVO currentScope;
}
