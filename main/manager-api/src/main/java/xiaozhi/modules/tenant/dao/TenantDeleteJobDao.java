package xiaozhi.modules.tenant.dao;

import org.apache.ibatis.annotations.Mapper;

import xiaozhi.common.dao.BaseDao;
import xiaozhi.modules.tenant.entity.TenantDeleteJobEntity;

@Mapper
public interface TenantDeleteJobDao extends BaseDao<TenantDeleteJobEntity> {
}
