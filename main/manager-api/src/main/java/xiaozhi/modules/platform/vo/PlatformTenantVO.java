package xiaozhi.modules.platform.vo;

import java.util.Date;

import lombok.Data;

@Data
public class PlatformTenantVO {
    private String id;
    private String name;
    private String code;
    private Integer status;
    private Long ownerUserId;
    private String ownerUsername;
    private Integer maxDevices;
    private Integer maxAgents;
    private long memberCount;
    private long deviceCount;
    private long agentCount;
    private Date createDate;
    private Date deleteAfter;
    private Date deleteCompletedAt;
    private String deleteJobStatus;
}
