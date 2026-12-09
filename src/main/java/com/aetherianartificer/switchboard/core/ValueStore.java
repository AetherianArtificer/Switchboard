package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingView;
import com.aetherianartificer.switchboard.api.v1.Switchboard;
import com.google.gson.JsonElement;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The values in effect for the world this side is running or connected to. The server fills it on start
 * and on every change; clients fill it from the sync packet. A key with no entry reads its fallback.
 */
public final class ValueStore {
    private ValueStore() {}

    /** A value in effect and the registered key that parsed it. */
    private record Entry(SettingKey<?> key, Object value) {}

    private static volatile Map<String, Entry> typed = Map.of();
    private static volatile Map<String, JsonElement> json = Map.of();
    private static final List<Switchboard.ChangeListener> LISTENERS = new CopyOnWriteArrayList<>();

    public static final SettingView VIEW = ValueStore::get;

    @SuppressWarnings("unchecked")
    public static <T> T get(SettingKey<T> key) {
        Entry e = typed.get(key.id());
        if (e == null) return key.fallback();
        // The registered key parsed the value, so it fits that key and any of the same type; mods almost always
        // pass the very key they registered. Only another type under the same id needs the full check.
        if (e.key == key || e.key.type().equals(key.type())) return (T) e.value;
        return key.type().accepts(e.value) ? (T) e.value : key.fallback();
    }

    /** The overrides in effect, as JSON, by id. */
    public static Map<String, JsonElement> overrides() {
        return json;
    }

    public static void listen(Switchboard.ChangeListener listener) {
        LISTENERS.add(listener);
    }

    /**
     * Replaces every override. Unknown ids and values that do not fit are dropped. Listeners hear the ids
     * whose value changed, if any did. Returns those ids.
     */
    public static Set<String> apply(SettingRegistry registry, Map<String, JsonElement> overrides) {
        Map<String, Entry> nextTyped = new HashMap<>(Math.max(16, overrides.size() * 2));
        Map<String, JsonElement> nextJson = new LinkedHashMap<>();
        Map<String, Entry> before = typed;
        Map<String, JsonElement> beforeJson = json;
        overrides.forEach((id, value) -> {
            SettingKey<?> key = registry.key(id);
            if (key == null) return;
            // Most of a sync is values that did not move: keep what was parsed from the same JSON for the same key.
            Entry kept = before.get(id);
            if (kept != null && kept.key == key && value.equals(beforeJson.get(id))) {
                nextTyped.put(id, kept);
                nextJson.put(id, value);
                return;
            }
            Object parsed = key.type().parse(value);
            if (parsed == null) return;
            nextTyped.put(id, new Entry(key, parsed));
            nextJson.put(id, value);
        });
        Set<String> changed = new HashSet<>();
        before.forEach((id, e) -> {
            Entry next = nextTyped.get(id);
            if (next == null || !e.value.equals(next.value)) changed.add(id);
        });
        nextTyped.forEach((id, e) -> {
            if (!before.containsKey(id)) changed.add(id);
        });
        typed = nextTyped; // never changed after this; the volatile write publishes it
        json = Collections.unmodifiableMap(nextJson);
        if (!changed.isEmpty()) notifyListeners(Collections.unmodifiableSet(changed));
        return changed;
    }

    public static void clear() {
        Set<String> changed = new HashSet<>(typed.keySet());
        typed = Map.of();
        json = Map.of();
        if (!changed.isEmpty()) notifyListeners(Collections.unmodifiableSet(changed));
    }

    private static void notifyListeners(Set<String> changed) {
        for (Switchboard.ChangeListener listener : LISTENERS) {
            try {
                listener.changed(changed);
            } catch (RuntimeException e) {
                Log.warn("a Switchboard change listener failed", e);
            }
        }
    }
}
