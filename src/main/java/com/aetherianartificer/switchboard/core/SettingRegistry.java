package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every setting of the installed stages, built in stage order.
 *
 * <p>A stage's own settings must use its id as namespace. A {@code shared:} setting can be declared by
 * many stages; the first in wizard order owns it (shows it editable), the rest show it read-only with a
 * link back. A later declaration with a different type is dropped with a warning.</p>
 */
public final class SettingRegistry {
    public static final SettingRegistry EMPTY = new SettingRegistry(Map.of(), Map.of());

    private final Map<String, SettingKey<?>> keys;
    private final Map<String, List<String>> users;

    private SettingRegistry(Map<String, SettingKey<?>> keys, Map<String, List<String>> users) {
        this.keys = keys;
        this.users = users;
    }

    public record Result(SettingRegistry registry, List<String> warnings) {}

    public static Result build(List<Stage> ordered) {
        Map<String, SettingKey<?>> keys = new LinkedHashMap<>();
        Map<String, List<String>> users = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        for (Stage stage : ordered) {
            for (SettingKey<?> key : stage.settings()) {
                if (!key.isShared() && !key.namespace().equals(stage.id())) {
                    warnings.add(stage.id() + " declares " + key.id() + ", outside its own namespace; ignored");
                    continue;
                }
                SettingKey<?> existing = keys.get(key.id());
                if (existing == null) {
                    keys.put(key.id(), key);
                    users.put(key.id(), new ArrayList<>(List.of(stage.id())));
                } else if (!existing.type().equals(key.type())) {
                    warnings.add(stage.id() + " declares " + key.id() + " as " + key.type().describe() + " but "
                            + users.get(key.id()).get(0) + " declared it as " + existing.type().describe() + "; ignored");
                } else if (!users.get(key.id()).contains(stage.id())) {
                    users.get(key.id()).add(stage.id());
                }
            }
        }
        Map<String, List<String>> frozen = new LinkedHashMap<>();
        users.forEach((id, list) -> frozen.put(id, List.copyOf(list)));
        return new Result(new SettingRegistry(Collections.unmodifiableMap(keys), Collections.unmodifiableMap(frozen)), List.copyOf(warnings));
    }

    /** The key with this id, or null. */
    public SettingKey<?> key(String id) {
        return keys.get(id);
    }

    public boolean isKnown(String id) {
        return keys.containsKey(id);
    }

    public Collection<SettingKey<?>> all() {
        return keys.values();
    }

    /** The stage that shows this setting editable, or null when unknown. */
    public String owner(String id) {
        List<String> list = users.get(id);
        return list == null ? null : list.get(0);
    }

    /** Every stage that declares this setting, owner first. */
    public List<String> users(String id) {
        return users.getOrDefault(id, List.of());
    }

    /** The typed value of {@code json} for this setting, or null when the id is unknown or the value does not fit. */
    public Object parse(String id, JsonElement json) {
        SettingKey<?> key = keys.get(id);
        return key == null ? null : key.type().parse(json);
    }
}
