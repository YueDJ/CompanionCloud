package xiaozhi.modules.tenant.enums;

import java.util.Locale;

public enum TenantRole {
    OWNER("owner"),
    ADMIN("admin"),
    MEMBER("member");

    private final String value;

    TenantRole(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }

    public static TenantRole from(String value) {
        if (value == null) {
            return MEMBER;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "owner" -> OWNER;
            case "admin" -> ADMIN;
            case "member" -> MEMBER;
            default -> throw new IllegalArgumentException("Unknown tenant role: " + value);
        };
    }

    public boolean canManageResources() {
        return this == OWNER || this == ADMIN;
    }

    public boolean canManageMembers() {
        return this == OWNER;
    }
}
