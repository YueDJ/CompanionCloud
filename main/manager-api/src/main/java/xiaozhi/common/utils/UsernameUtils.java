package xiaozhi.common.utils;

import java.util.Locale;

import org.apache.commons.lang3.StringUtils;

public final class UsernameUtils {
    private UsernameUtils() {
    }

    public static String normalize(String username) {
        return StringUtils.defaultString(username).trim().toLowerCase(Locale.ROOT);
    }
}
