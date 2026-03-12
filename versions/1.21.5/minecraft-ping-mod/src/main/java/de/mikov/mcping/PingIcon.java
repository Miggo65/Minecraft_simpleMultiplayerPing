package de.mikov.mcping;

import java.util.Locale;

public enum PingIcon {
    STANDARD("Standard"),
    CIRCLE("Circle"),
    DIAMOND("Diamond"),
    STAR("Star"),
    ARROW("Arrow"),
    CUSTOM("Custom");

    private final String displayName;

    PingIcon(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }

    public String wireValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static PingIcon fromWire(String value) {
        if (value == null || value.isBlank()) return STANDARD;
        return switch (value.trim().toLowerCase(Locale.ROOT)) {
            case "circle" -> CIRCLE;
            case "diamond" -> DIAMOND;
            case "star" -> STAR;
            case "arrow" -> ARROW;
            case "custom" -> CUSTOM;
            default -> STANDARD;
        };
    }

    /** Returns the next standard (non-CUSTOM) icon in cycle order. */
    public PingIcon nextStandard() {
        PingIcon[] values = values();
        int next = (this.ordinal() + 1) % values.length;
        if (values[next] == CUSTOM) next = 0;
        return values[next];
    }
}
