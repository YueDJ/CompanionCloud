package xiaozhi.modules.auth.vo;

import java.io.Serializable;
import java.util.Date;

import lombok.Data;

@Data
public class TenantScopeVO implements Serializable {
    public static final String MEMBER_SCOPE = "member_scope";
    public static final String PLATFORM_SCOPE = "platform_scope";

    private String scopeId;
    private Long userId;
    private String tenantId;
    private String tenantName;
    private String scopeType;
    private String role;
    private Integer membershipVersion;
    private Date createdAt;
    private Date expiresAt;
}
