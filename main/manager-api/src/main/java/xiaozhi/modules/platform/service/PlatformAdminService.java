package xiaozhi.modules.platform.service;

import java.util.List;

import xiaozhi.modules.platform.vo.PlatformAdminVO;

public interface PlatformAdminService {
    boolean isActive(long userId);

    void requirePlatformAdmin();

    List<PlatformAdminVO> listAdmins();

    PlatformAdminVO grant(String username);

    void revoke(long userId);

    void restore(long userId);

    boolean wouldRemoveLastActiveAdmin(long userId);

    void initializeFirstAdmin(String username, String password, Long deployActorId);
}
