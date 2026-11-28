package xiaozhi.modules.platform.bootstrap;

import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;
import xiaozhi.modules.platform.service.PlatformAdminService;

/**
 * Controlled deployment hook for the first platform administrator.
 *
 * <p>The credential is supplied through environment variables so it does not appear in
 * command-line process listings. Public HTTP registration cannot create a platform admin.</p>
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "companion.bootstrap.enabled", havingValue = "true")
public class PlatformAdminBootstrapRunner implements ApplicationRunner {
    private final PlatformAdminService platformAdminService;

    public PlatformAdminBootstrapRunner(PlatformAdminService platformAdminService) {
        this.platformAdminService = platformAdminService;
    }

    @Override
    public void run(ApplicationArguments args) {
        String username = System.getenv("COMPANION_BOOTSTRAP_USERNAME");
        String password = System.getenv("COMPANION_BOOTSTRAP_PASSWORD");
        if (StringUtils.isAnyBlank(username, password)) {
            throw new IllegalStateException(
                    "COMPANION_BOOTSTRAP_USERNAME and COMPANION_BOOTSTRAP_PASSWORD are required");
        }
        platformAdminService.initializeFirstAdmin(username.trim(), password, null);
        log.info("Controlled platform administrator bootstrap completed for {}", username.trim());
    }
}
