package xiaozhi.modules.platform.vo;

import java.util.Date;

import lombok.Data;

@Data
public class PlatformAdminVO {
    private Long id;
    private Long userId;
    private String username;
    private String status;
    private Long grantedBy;
    private Date grantedAt;
    private Integer accountStatus;
}
