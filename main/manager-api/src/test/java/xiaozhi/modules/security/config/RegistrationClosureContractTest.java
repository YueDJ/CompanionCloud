package xiaozhi.modules.security.config;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;

import xiaozhi.modules.security.controller.LoginController;

class RegistrationClosureContractTest {

    @Test
    void loginControllerNoLongerExposesPublicRegistration() {
        assertThrows(NoSuchMethodException.class,
                () -> LoginController.class.getMethod("register",
                        xiaozhi.modules.security.dto.LoginDTO.class));
    }

    @Test
    void hardwareRegistrationRemainsOwnedByDeviceControllerOnly() throws Exception {
        Method method = Class.forName("xiaozhi.modules.device.controller.DeviceController")
                .getMethod("registerDevice",
                        Class.forName("xiaozhi.modules.device.dto.DeviceRegisterDTO"));
        org.junit.jupiter.api.Assertions.assertNotNull(method);
    }
}
