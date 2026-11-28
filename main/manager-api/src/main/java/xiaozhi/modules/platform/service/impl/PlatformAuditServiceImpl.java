package xiaozhi.modules.platform.service.impl;

import java.util.Collections;
import java.util.Date;
import java.util.Map;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.common.utils.HttpContextUtils;
import xiaozhi.common.utils.IpUtils;
import xiaozhi.common.utils.JsonUtils;
import xiaozhi.modules.platform.dao.PlatformAuditDao;
import xiaozhi.modules.platform.entity.PlatformAuditEntity;
import xiaozhi.modules.platform.service.PlatformAuditService;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.entity.TenantEntity;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

@Slf4j
@Service
public class PlatformAuditServiceImpl implements PlatformAuditService {
    private final PlatformAuditDao auditDao;
    private final TenantDao tenantDao;

    public PlatformAuditServiceImpl(PlatformAuditDao auditDao, TenantDao tenantDao) {
        this.auditDao = auditDao;
        this.tenantDao = tenantDao;
    }

    @Override
    public void requireRecord(String action, String tenantId, String result, Map<String, ?> details) {
        Long userId = SecurityUser.getUserId();
        String username = SecurityUser.getUser().getUsername();
        String role = SecurityUser.isPlatformAdmin() ? "platform_super_admin"
                : SecurityUser.getTenantRole();
        record(action, userId, username, role, tenantId, result, details);
    }

    @Override
    public void record(String action, Long actorUserId, String actorUsername, String actorRole,
            String tenantId, String result, Map<String, ?> details) {
        PlatformAuditEntity entity = new PlatformAuditEntity();
        entity.setActorUserId(actorUserId);
        entity.setActorUsername(actorUsername);
        entity.setActorPlatformRole(actorRole);
        entity.setTenantId(StringUtils.trimToNull(tenantId));
        if (StringUtils.isNotBlank(tenantId)) {
            TenantEntity tenant = tenantDao.selectById(tenantId);
            if (tenant != null) {
                entity.setTenantName(tenant.getName());
            }
        }
        entity.setAction(action);
        entity.setResult(result);
        entity.setDetailsJson(details == null || details.isEmpty()
                ? null
                : JsonUtils.toJsonString(details));
        entity.setCreatedAt(new Date());

        HttpServletRequest request = HttpContextUtils.getHttpServletRequest();
        if (request != null) {
            entity.setRequestId(request.getHeader("X-Request-Id"));
            entity.setRequestMethod(request.getMethod());
            entity.setRequestPath(request.getRequestURI());
            entity.setClientIp(IpUtils.getIpAddr(request));
        }
        try {
            auditDao.insert(entity);
        } catch (RuntimeException exception) {
            log.error("Platform audit write failed: action={}, tenantId={}", action, tenantId, exception);
            throw new RenException(ErrorCode.AUDIT_WRITE_FAILED);
        }
    }

    @Override
    public List<PlatformAuditEntity> listRecent(int limit, String tenantId, String action) {
        int boundedLimit = Math.max(1, Math.min(500, limit));
        return auditDao.selectList(new LambdaQueryWrapper<PlatformAuditEntity>()
                .eq(StringUtils.isNotBlank(tenantId), PlatformAuditEntity::getTenantId, tenantId)
                .eq(StringUtils.isNotBlank(action), PlatformAuditEntity::getAction, action)
                .orderByDesc(PlatformAuditEntity::getCreatedAt)
                .last("LIMIT " + boundedLimit));
    }
}
