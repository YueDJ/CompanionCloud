package xiaozhi.modules.platform.dao;

import org.apache.ibatis.annotations.Mapper;

import xiaozhi.common.dao.BaseDao;
import xiaozhi.modules.platform.entity.PlatformAuditEntity;

@Mapper
public interface PlatformAuditDao extends BaseDao<PlatformAuditEntity> {
}
