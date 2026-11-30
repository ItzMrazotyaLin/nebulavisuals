package me.itzmr.nebulavisuals.config;

/**
 * Доступные темы оформления интерфейса Nebula Visuals ({@code Dark} и {@code Light}).
 */
public enum ClientTheme {
    DARK("dark", "Dark"),
    LIGHT("light", "Light");

    public final String id;
    public final String displayName;

    ClientTheme(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public static ClientTheme fromId(String raw, ClientTheme fallback) {
        if (raw == null) {
            return fallback;
        }
        String trimmed = raw.trim();
        for (ClientTheme theme : values()) {
            if (theme.id.equalsIgnoreCase(trimmed) || theme.displayName.equalsIgnoreCase(trimmed)) {
                return theme;
            }
        }
        return fallback;
    }
}
