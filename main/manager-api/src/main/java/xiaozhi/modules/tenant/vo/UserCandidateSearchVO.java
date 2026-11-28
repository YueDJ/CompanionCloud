package xiaozhi.modules.tenant.vo;

import java.util.List;

import lombok.Data;

@Data
public class UserCandidateSearchVO {
    private String scope;
    private List<UserCandidateVO> items;
}
