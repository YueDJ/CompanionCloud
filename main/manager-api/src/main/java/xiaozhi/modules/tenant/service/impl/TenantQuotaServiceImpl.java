package xiaozhi.modules.tenant.service.impl;

import java.util.Date;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.common.tenant.TenantContext;
import xiaozhi.modules.security.user.SecurityUser;
import xiaozhi.modules.tenant.dao.TenantDao;
import xiaozhi.modules.tenant.dao.TenantQuotaDao;
import xiaozhi.modules.tenant.entity.TenantEntity;
import xiaozhi.modules.tenant.service.TenantQuotaService;
import xiaozhi.modules.tenant.vo.TenantQuotaSnapshot;

@Service
public class TenantQuotaServiceImpl implements TenantQuotaService {
    private final TenantDao tenantDao;
    private final TenantQuotaDao quotaDao;

    public TenantQuotaServiceImpl(TenantDao tenantDao, TenantQuotaDao quotaDao) {
        this.tenantDao = tenantDao;
        this.quotaDao = quotaDao;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TenantQuotaSnapshot lockAndSnapshot(String tenantId) {
        TenantEntity tenant = tenantDao.selectByIdForUpdate(tenantId);
        if (tenant == null || !Integer.valueOf(1).equals(tenant.getStatus())) {
            throw new RenException(ErrorCode.TENANT_NOT_FOUND);
        }
        return TenantContext.callAsSystem(() -> new TenantQuotaSnapshot(
                tenantId,
                tenant.getMaxDevices() == null ? 0 : tenant.getMaxDevices(),
                quotaDao.countDevices(tenantId),
                tenant.getMaxAgents() == null ? 0 : tenant.getMaxAgents(),
                quotaDao.countAgents(tenantId)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void requireAgentCapacity(String tenantId) {
        TenantQuotaSnapshot snapshot = lockAndSnapshot(tenantId);
        if (snapshot.agentCount() >= snapshot.maxAgents()) {
            throw new RenException(ErrorCode.TENANT_AGENT_QUOTA_EXCEEDED);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void requireDeviceCapacity(String tenantId) {
        TenantQuotaSnapshot snapshot = lockAndSnapshot(tenantId);
        if (snapshot.deviceCount() >= snapshot.maxDevices()) {
            throw new RenException(ErrorCode.TENANT_DEVICE_QUOTA_EXCEEDED);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TenantQuotaSnapshot updateLimits(String tenantId, int maxDevices, int maxAgents) {
        TenantQuotaSnapshot current = lockAndSnapshot(tenantId);
        if (maxAgents < current.agentCount()) {
            throw new RenException(ErrorCode.TENANT_AGENT_QUOTA_BELOW_USAGE);
        }
        if (maxDevices < current.deviceCount()) {
            throw new RenException(ErrorCode.TENANT_DEVICE_QUOTA_BELOW_USAGE);
        }
        TenantEntity tenant = new TenantEntity();
        tenant.setId(tenantId);
        tenant.setMaxDevices(maxDevices);
        tenant.setMaxAgents(maxAgents);
        Long actorUserId = SecurityUser.getUserId();
        tenant.setUpdater(String.valueOf(actorUserId));
        tenant.setUpdateDate(new Date());
        tenantDao.updateById(tenant);
        return new TenantQuotaSnapshot(
                tenantId, maxDevices, current.deviceCount(), maxAgents, current.agentCount());
    }
}
