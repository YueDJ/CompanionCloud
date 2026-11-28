package xiaozhi.modules.tenant.dao;

import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Mapper;

import xiaozhi.common.dao.BaseDao;
import xiaozhi.modules.tenant.entity.TenantEntity;

@Mapper
public interface TenantDao extends BaseDao<TenantEntity> {
    @Select("SELECT * FROM sys_tenant WHERE id = #{tenantId} FOR UPDATE")
    TenantEntity selectByIdForUpdate(@Param("tenantId") String tenantId);
}
