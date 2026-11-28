package xiaozhi.modules.platform.vo;

import lombok.Data;

@Data
public class PlatformOverviewVO {
    private long totalTenants;
    private long activeTenants;
    private long suspendedTenants;
    private long pendingDeleteTenants;
    private long totalUsers;
    private long totalMembers;
    private long totalDevices;
    private long totalAgents;
    private long runningDeleteJobs;
    private long failedDeleteJobs;
}
