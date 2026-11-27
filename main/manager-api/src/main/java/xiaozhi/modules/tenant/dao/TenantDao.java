package xiaozhi.modules.tenant.dao;

import org.apache.ibatis.annotations.Mapper;

import xiaozhi.common.dao.BaseDao;
import xiaozhi.modules.tenant.entity.TenantEntity;

@Mapper
public interface TenantDao extends BaseDao<TenantEntity> {
}
