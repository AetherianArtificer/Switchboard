package com.aetherianartificer.switchboard.api.v1;

/**
 * Side-list headings a mod can pick with {@link Stage.Builder#topic}. A mod may also name its own topic;
 * mods that pick none are filed by their rank band, which uses these same names.
 */
public final class Topics {
    private Topics() {}

    public static final String TIME_AND_WORLD = "time_and_world";
    public static final String PEOPLE = "people";
    public static final String WORLD_SYSTEMS = "world_systems";
    public static final String CONFLICT = "conflict";
    public static final String FLAVOR = "flavor";
    public static final String OTHER = "other";
}
