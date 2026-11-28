package xiaozhi.modules.platform.entity;

import java.util.Date;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

@Data
@TableName("sys_platform_admin")
public class PlatformAdminEntity {
    public static final String ACTIVE = "active";
    public static final String SUSPENDED = "suspended";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;
    private Long userId;
    private String status;
    private Long grantedBy;
    private Date grantedAt;
    private Date updatedAt;
}
