package com.aetherianartificer.switchboard.api.v1;

import com.google.gson.JsonElement;

import java.util.Map;

/**
 * The running world's own Switchboard values and setup progress, for code rather than the wizard:
 * migrating a mod's old settings into Switchboard, or a mod's own commands. Server side only.
 * Get it from {@link Switchboard#world()}, or receive it in {@link Switchboard#onWorldStart}.
 */
public interface WorldSetup {

    enum Result { OK, UNKNOWN, INVALID, LOCKED }

    /** The values this world chose itself (not the modpack's or the config's), by setting id. */
    Map<String, JsonElement> values();

    /** Sets the world's own value. Refused for unknown settings, values that do not fit, and modpack locks. */
    Result set(String settingId, JsonElement value);

    /** Drops the world's own value, so the setting reads the modpack's or its fallback again. */
    Result reset(String settingId);

    /** Whether a stage has been through setup in this world. */
    boolean isSetUp(String stageId);

    /** Marks a stage as set up, so the wizard does not open for it on join. */
    void markSetUp(String stageId);

    /** True when this world had no Switchboard data before this session: a new world, or one from before Switchboard. */
    boolean isFirstLoad();
}
