package com.aetherianartificer.switchboard.core;

import com.google.gson.JsonElement;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Where a value in effect comes from. Precedence: a value the modpack locks, then the world's own value,
 * then the modpack default, then the setting's fallback (usually its config file).
 */
public final class Layers {
    private Layers() {}

    public enum Source { LOCKED, WORLD, PACK, DEFAULT }

    /** The overrides in effect: modpack values with the world's unlocked values over them. */
    public static Map<String, JsonElement> effective(Map<String, JsonElement> pack, Set<String> locked, Map<String, JsonElement> world) {
        Map<String, JsonElement> out = new LinkedHashMap<>(pack);
        world.forEach((key, value) -> {
            if (!locked.contains(key)) out.put(key, value);
        });
        return out;
    }

    public static Source sourceOf(String key, Map<String, JsonElement> pack, Set<String> locked, Map<String, JsonElement> world) {
        if (locked.contains(key)) return pack.containsKey(key) ? Source.LOCKED : Source.DEFAULT;
        if (world.containsKey(key)) return Source.WORLD;
        if (pack.containsKey(key)) return Source.PACK;
        return Source.DEFAULT;
    }
}
