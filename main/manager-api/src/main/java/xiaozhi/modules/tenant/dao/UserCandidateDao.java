package xiaozhi.modules.tenant.dao;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import xiaozhi.modules.tenant.vo.UserCandidateVO;

@Mapper
public interface UserCandidateDao {

    @Select("""
            SELECT u.id AS user_id,
                   u.username AS username,
                   u.status AS account_status,
                   m.role AS tenant_role
            FROM sys_user u
            LEFT JOIN sys_tenant_member m
              ON m.user_id = u.id
             AND m.tenant_id = #{tenantId}
             AND m.status = 'active'
            WHERE LOCATE(LOWER(#{keyword}), LOWER(u.username)) > 0
            ORDER BY CASE
                       WHEN LOWER(u.username) = LOWER(#{keyword}) THEN 0
                       WHEN LOWER(u.username) LIKE CONCAT(LOWER(#{keyword}), '%') THEN 1
                       ELSE 2
                     END,
                     LOWER(u.username)
            LIMIT #{limit}
            """)
    List<UserCandidateVO> searchSystem(@Param("keyword") String keyword,
            @Param("tenantId") String tenantId, @Param("limit") int limit);

    @Select("""
            SELECT u.id AS user_id,
                   u.username AS username,
                   u.status AS account_status,
                   m.role AS tenant_role
            FROM sys_tenant_member m
            JOIN sys_user u ON u.id = m.user_id
            WHERE m.tenant_id = #{tenantId}
              AND m.status = 'active'
              AND LOCATE(LOWER(#{keyword}), LOWER(u.username)) > 0
            ORDER BY CASE
                       WHEN LOWER(u.username) = LOWER(#{keyword}) THEN 0
                       WHEN LOWER(u.username) LIKE CONCAT(LOWER(#{keyword}), '%') THEN 1
                       ELSE 2
                     END,
                     LOWER(u.username)
            LIMIT #{limit}
            """)
    List<UserCandidateVO> searchCurrentTenant(@Param("tenantId") String tenantId,
            @Param("keyword") String keyword, @Param("limit") int limit);
}
