package com.aetherianartificer.switchboard.api.v1;

/**
 * Suggested ranks, so stages land in a sensible order without knowing about each other. Lower goes first.
 * Anything between the bands is fine; ties are settled by stage id. {@code after}/{@code before}
 * constraints on a {@link Stage} win over rank.
 */
public final class Ranks {
    private Ranks() {}

    /** Time, calendar, seasons, climate: what other stages build on. */
    public static final int TIME_AND_WORLD = 100;
    /** Villagers, peoples, cultures, speech. */
    public static final int PEOPLE = 200;
    /** Bodies, mess, sickness, needs that touch the whole world. */
    public static final int WORLD_SYSTEMS = 300;
    /** Fights, wars, raids. */
    public static final int CONFLICT = 400;
    /** Festivities, decoration, extras. */
    public static final int FLAVOR = 500;
    /** For a stage that does not pick one. */
    public static final int DEFAULT = 1000;
}
