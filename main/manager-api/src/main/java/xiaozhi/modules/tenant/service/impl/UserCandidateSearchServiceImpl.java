package xiaozhi.modules.tenant.service.impl;

import java.util.List;
import java.util.Locale;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.modules.auth.vo.TenantScopeVO;
import xiaozhi.modules.platform.service.PlatformAdminService;
import xiaozhi.modules.tenant.dao.UserCandidateDao;
import xiaozhi.modules.tenant.enums.TenantRole;
import xiaozhi.modules.tenant.service.TenantScopeService;
import xiaozhi.modules.tenant.service.UserCandidateSearchService;
import xiaozhi.modules.tenant.vo.UserCandidateSearchVO;

@Service
public class UserCandidateSearchServiceImpl implements UserCandidateSearchService {
    public static final String SYSTEM = "SYSTEM";
    public static final String CURRENT_TENANT = "CURRENT_TENANT";
    private static final int RESULT_LIMIT = 20;

    private final UserCandidateDao candidateDao;
    private final TenantScopeService scopeService;
    private final PlatformAdminService platformAdminService;

    public UserCandidateSearchServiceImpl(UserCandidateDao candidateDao,
            TenantScopeService scopeService, PlatformAdminService platformAdminService) {
        this.candidateDao = candidateDao;
        this.scopeService = scopeService;
        this.platformAdminService = platformAdminService;
    }

    @Override
    public UserCandidateSearchVO search(Long actorUserId, String keyword, String scopeId) {
        if (actorUserId == null) {
            throw new RenException(ErrorCode.UNAUTHORIZED);
        }
        TenantScopeVO validatedScope = StringUtils.isBlank(scopeId)
                ? null
                : scopeService.resolveAndValidate(scopeId);
        boolean systemScope = platformAdminService.isActive(actorUserId);
        boolean currentTenantScope = !systemScope
                && validatedScope != null
                && TenantScopeVO.MEMBER_SCOPE.equals(validatedScope.getScopeType())
                && TenantRole.OWNER.value().equals(validatedScope.getRole());
        if (!systemScope && !currentTenantScope) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }

        String normalizedKeyword = StringUtils.trimToEmpty(keyword).toLowerCase(Locale.ROOT);
        UserCandidateSearchVO result = new UserCandidateSearchVO();
        result.setScope(systemScope ? SYSTEM : CURRENT_TENANT);
        if (normalizedKeyword.isEmpty()) {
            result.setItems(List.of());
            return result;
        }

        String currentTenantId = validatedScope == null ? null : validatedScope.getTenantId();
        result.setItems(systemScope
                ? candidateDao.searchSystem(normalizedKeyword, currentTenantId, RESULT_LIMIT)
                : candidateDao.searchCurrentTenant(
                        validatedScope.getTenantId(), normalizedKeyword, RESULT_LIMIT));
        return result;
    }
}
