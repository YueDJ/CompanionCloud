package xiaozhi.modules.tenant.service;

import xiaozhi.modules.tenant.vo.UserCandidateSearchVO;

public interface UserCandidateSearchService {
    UserCandidateSearchVO search(Long actorUserId, String keyword, String scopeId);
}
