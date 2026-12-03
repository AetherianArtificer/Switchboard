package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingView;
import com.aetherianartificer.switchboard.api.v1.Switchboard;
import com.google.gson.JsonElement;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The values in effect for the world this side is running or connected to. The server fills it on start
 * and on every change; clients fill it from the sync packet. A key with no entry reads its fallback.
 */
public final class ValueStore {
    private ValueStore() {}

    private static volatile Map<String, Object> typed = Map.of();
    private static volatile Map<String, JsonElement> json = Map.of();
    private static final List<Switchboard.ChangeListener> LISTENERS = new CopyOnWriteArrayList<>();

    public static final SettingView VIEW = ValueStore::get;

    @SuppressWarnings("unchecked")
    public static <T> T get(SettingKey<T> key) {
        Object value = typed.get(key.id());
        return value != null && key.type().accepts(value) ? (T) value : key.fallback();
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
        Map<String, Object> nextTyped = new LinkedHashMap<>();
        Map<String, JsonElement> nextJson = new LinkedHashMap<>();
        overrides.forEach((id, value) -> {
            Object parsed = registry.parse(id, value);
            if (parsed == null) return;
            nextTyped.put(id, parsed);
            nextJson.put(id, value);
        });
        Set<String> changed = new TreeSet<>();
        Map<String, Object> before = typed;
        for (String id : before.keySet()) if (!before.get(id).equals(nextTyped.get(id))) changed.add(id);
        for (String id : nextTyped.keySet()) if (!nextTyped.get(id).equals(before.get(id))) changed.add(id);
        typed = Collections.unmodifiableMap(nextTyped);
        json = Collections.unmodifiableMap(nextJson);
        if (!changed.isEmpty()) notifyListeners(Collections.unmodifiableSet(changed));
        return changed;
    }

    public static void clear() {
        Set<String> changed = new TreeSet<>(typed.keySet());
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
