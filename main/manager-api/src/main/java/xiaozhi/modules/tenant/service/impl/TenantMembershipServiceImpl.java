package xiaozhi.modules.tenant.service.impl;

import static xiaozhi.modules.tenant.entity.TenantMemberEntity.ACTIVE;
import static xiaozhi.modules.tenant.entity.TenantMemberEntity.REMOVED;

import java.util.Date;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Lazy;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import xiaozhi.common.exception.ErrorCode;
import xiaozhi.common.exception.RenException;
import xiaozhi.modules.tenant.dao.TenantMemberDao;
import xiaozhi.modules.tenant.entity.TenantMemberEntity;
import xiaozhi.modules.tenant.enums.TenantRole;
import xiaozhi.modules.tenant.service.TenantMembershipService;
import xiaozhi.modules.tenant.service.TenantScopeService;

@Service
public class TenantMembershipServiceImpl implements TenantMembershipService {
    private final TenantMemberDao memberDao;
    private final TenantScopeService tenantScopeService;

    public TenantMembershipServiceImpl(TenantMemberDao memberDao,
            @Lazy TenantScopeService tenantScopeService) {
        this.memberDao = memberDao;
        this.tenantScopeService = tenantScopeService;
    }

    @Override
    public TenantMemberEntity requireActive(String tenantId, Long userId) {
        TenantMemberEntity member = findActive(tenantId, userId);
        if (member == null) {
            throw new RenException(ErrorCode.TENANT_MEMBER_NOT_FOUND);
        }
        return member;
    }

    @Override
    public TenantMemberEntity findActive(String tenantId, Long userId) {
        return memberDao.selectOne(new LambdaQueryWrapper<TenantMemberEntity>()
                .eq(TenantMemberEntity::getTenantId, tenantId)
                .eq(TenantMemberEntity::getUserId, userId)
                .eq(TenantMemberEntity::getStatus, ACTIVE));
    }

    @Override
    public List<TenantMemberEntity> listActiveForUser(Long userId) {
        return memberDao.selectList(new LambdaQueryWrapper<TenantMemberEntity>()
                .eq(TenantMemberEntity::getUserId, userId)
                .eq(TenantMemberEntity::getStatus, ACTIVE)
                .orderByAsc(TenantMemberEntity::getJoinedAt));
    }

    @Override
    public List<TenantMemberEntity> listActiveForTenant(String tenantId) {
        return memberDao.selectList(new LambdaQueryWrapper<TenantMemberEntity>()
                .eq(TenantMemberEntity::getTenantId, tenantId)
                .eq(TenantMemberEntity::getStatus, ACTIVE)
                .orderByAsc(TenantMemberEntity::getJoinedAt));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TenantMemberEntity addOrReactivate(String tenantId, Long userId, String role, Long actorUserId) {
        TenantRole parsed = TenantRole.from(role);
        TenantMemberEntity existing = memberDao.selectOne(new LambdaQueryWrapper<TenantMemberEntity>()
                .eq(TenantMemberEntity::getTenantId, tenantId)
                .eq(TenantMemberEntity::getUserId, userId)
                .eq(TenantMemberEntity::getStatus, ACTIVE));
        if (existing != null) {
            if (!existing.getRole().equals(parsed.value())) {
                existing.setRole(parsed.value());
                existing.setVersion(existing.getVersion() + 1);
                existing.setUpdatedAt(new Date());
                memberDao.updateById(existing);
                tenantScopeService.invalidateUserTenant(userId, tenantId);
            }
            return existing;
        }

        TenantMemberEntity member = new TenantMemberEntity();
        member.setTenantId(tenantId);
        member.setUserId(userId);
        member.setRole(parsed.value());
        member.setStatus(ACTIVE);
        member.setVersion(1);
        member.setJoinedAt(new Date());
        member.setCreatedAt(new Date());
        member.setUpdatedAt(new Date());
        memberDao.insert(member);
        tenantScopeService.invalidateUserTenant(userId, tenantId);
        return member;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeRole(String tenantId, Long userId, String role, Long actorUserId) {
        TenantRole parsed = TenantRole.from(role);
        if (parsed == TenantRole.OWNER) {
            throw new RenException(ErrorCode.NO_PERMISSION);
        }
        TenantMemberEntity member = requireActive(tenantId, userId);
        if (TenantRole.OWNER.value().equals(member.getRole())) {
            throw new RenException(ErrorCode.TENANT_OWNER_PROTECTED);
        }
        member.setRole(parsed.value());
        member.setVersion(member.getVersion() + 1);
        member.setUpdatedAt(new Date());
        memberDao.updateById(member);
        tenantScopeService.invalidateUserTenant(userId, tenantId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void remove(String tenantId, Long userId, Long actorUserId) {
        TenantMemberEntity member = findActive(tenantId, userId);
        if (member == null) {
            return;
        }
        if (TenantRole.OWNER.value().equals(member.getRole())) {
            throw new RenException(ErrorCode.TENANT_OWNER_PROTECTED);
        }
        member.setStatus(REMOVED);
        member.setVersion(member.getVersion() + 1);
        member.setRemovedAt(new Date());
        member.setRemovedBy(actorUserId);
        member.setUpdatedAt(new Date());
        memberDao.updateById(member);
        tenantScopeService.invalidateUserTenant(userId, tenantId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transferOwner(String tenantId, Long oldOwnerUserId, Long newOwnerUserId, Long actorUserId) {
        TenantMemberEntity newOwner = findActive(tenantId, newOwnerUserId);
        if (newOwner == null) {
            newOwner = new TenantMemberEntity();
            newOwner.setTenantId(tenantId);
            newOwner.setUserId(newOwnerUserId);
            newOwner.setRole(TenantRole.OWNER.value());
            newOwner.setStatus(ACTIVE);
            newOwner.setVersion(1);
            newOwner.setJoinedAt(new Date());
            newOwner.setCreatedAt(new Date());
            newOwner.setUpdatedAt(new Date());
            memberDao.insert(newOwner);
        } else {
            newOwner.setRole(TenantRole.OWNER.value());
            newOwner.setVersion(newOwner.getVersion() + 1);
            newOwner.setUpdatedAt(new Date());
            memberDao.updateById(newOwner);
        }

        if (oldOwnerUserId != null && !oldOwnerUserId.equals(newOwnerUserId)) {
            TenantMemberEntity oldOwner = findActive(tenantId, oldOwnerUserId);
            if (oldOwner != null) {
                oldOwner.setRole(TenantRole.ADMIN.value());
                oldOwner.setVersion(oldOwner.getVersion() + 1);
                oldOwner.setUpdatedAt(new Date());
                memberDao.updateById(oldOwner);
                tenantScopeService.invalidateUserTenant(oldOwnerUserId, tenantId);
            }
        }
        tenantScopeService.invalidateUserTenant(newOwnerUserId, tenantId);
    }
}
