package xiaozhi.modules.tenant.dao;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface TenantQuotaDao {
    @Select("SELECT COUNT(*) FROM ai_agent WHERE tenant_id = #{tenantId}")
    long countAgents(@Param("tenantId") String tenantId);

    @Select("SELECT COUNT(*) FROM ai_device WHERE tenant_id = #{tenantId}")
    long countDevices(@Param("tenantId") String tenantId);
}
