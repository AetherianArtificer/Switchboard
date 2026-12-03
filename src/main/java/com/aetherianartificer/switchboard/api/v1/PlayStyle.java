package com.aetherianartificer.switchboard.api.v1;

import java.util.List;

/**
 * The play styles offered on the wizard's Welcome step. Picking one applies every stage's own values for
 * it ({@link Stage.Builder#style}), so one choice sets the tone across all mods. A stage that maps no
 * values for a style is left as it is. Styles no stage maps are not offered.
 */
public final class PlayStyle {
    private PlayStyle() {}

    /** Everything on, at full strength. */
    public static final String FULL = "full";
    /** Gentle: nothing that kills or punishes hard. */
    public static final String COZY = "cozy";
    /** Harsher needs and consequences. */
    public static final String HARD = "hard";
    /** Only the lightest touches. */
    public static final String LIGHT = "light";
    /** Every system off. */
    public static final String OFF = "off";

    /** In the order the Welcome step cycles through them. */
    public static final List<String> ALL = List.of(FULL, COZY, HARD, LIGHT, OFF);

    public static String nameKey(String style) {
        return "switchboard.style." + style;
    }
}
