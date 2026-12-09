package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/** The players' settings Switchboard keeps itself: one file on their computer. Ids of mods not installed are kept. */
public final class PlayerStore {
    private PlayerStore() {}

    private static final Map<String, JsonElement> VALUES = new TreeMap<>();
    /** Parsed values, by id, with the type that parsed them: a player setting can be read every frame. */
    private static final Map<String, Parsed> PARSED = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Parsed MISSING = new Parsed(null, null);

    private record Parsed(SettingType<?> type, Object value) {}
    private static Path file;
    private static boolean dirty;

    public static synchronized void load(Path from) {
        file = from;
        VALUES.clear();
        PARSED.clear();
        dirty = false;
        if (!Files.isRegularFile(from)) return;
        try {
            JsonElement json = JsonParser.parseString(Files.readString(from, StandardCharsets.UTF_8));
            if (json.isJsonObject()) json.getAsJsonObject().entrySet().forEach(e -> VALUES.put(e.getKey(), e.getValue()));
        } catch (IOException | RuntimeException e) {
            Log.warn("could not read " + from, e);
        }
    }

    /** The stored value, or null when there is none or it no longer fits. */
    @SuppressWarnings("unchecked")
    public static <T> T get(String id, SettingType<T> type) {
        Parsed hit = PARSED.get(id);
        if (hit != null && (hit == MISSING || hit.type.equals(type))) return hit == MISSING ? null : (T) hit.value;
        synchronized (PlayerStore.class) {
            JsonElement json = VALUES.get(id);
            if (json == null) {
                PARSED.put(id, MISSING);
                return null;
            }
            T value = type.parse(json);
            if (value != null) PARSED.put(id, new Parsed(type, value));
            return value;
        }
    }

    public static synchronized void put(String id, JsonElement value) {
        PARSED.remove(id);
        if (!value.equals(VALUES.put(id, value))) dirty = true;
    }

    public static synchronized void flush() {
        if (!dirty || file == null) return;
        JsonObject out = new JsonObject();
        VALUES.forEach(out::add);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(out) + "\n", StandardCharsets.UTF_8);
            dirty = false;
        } catch (IOException e) {
            Log.warn("could not write " + file, e);
        }
    }
}
