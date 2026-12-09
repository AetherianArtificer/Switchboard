package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.Map;

/**
 * Every setting of the installed stages, built in stage order.
 *
 * <p>A stage's own settings must use its id as namespace. A {@code shared:} setting can be declared by
 * many stages; the first in wizard order owns it (shows it editable), the rest show it read-only with a
 * link back. A later declaration with a different type is dropped with a warning.</p>
 */
public final class SettingRegistry {
    public static final SettingRegistry EMPTY = new SettingRegistry(Map.of(), Map.of(), Map.of());

    private final Map<String, SettingKey<?>> keys;
    /** The stage that declared each setting first. */
    private final Map<String, String> owners;
    /** Every stage that declares a setting, owner first, kept only for settings declared more than once. */
    private final Map<String, List<String>> shared;

    private SettingRegistry(Map<String, SettingKey<?>> keys, Map<String, String> owners, Map<String, List<String>> shared) {
        this.keys = keys;
        this.owners = owners;
        this.shared = shared;
    }

    public record Result(SettingRegistry registry, List<String> warnings) {}

    public static Result build(List<Stage> ordered) {
        Map<String, SettingKey<?>> keys = new LinkedHashMap<>();
        Map<String, String> owners = new HashMap<>();
        Map<String, Set<String>> shared = new LinkedHashMap<>();
        List<String> warnings = new ArrayList<>();
        for (Stage stage : ordered) {
            for (SettingKey<?> key : stage.settings()) {
                if (!key.isShared() && !key.namespace().equals(stage.id())) {
                    warnings.add(stage.id() + " declares " + key.id() + ", outside its own namespace; ignored");
                    continue;
                }
                SettingKey<?> existing = keys.putIfAbsent(key.id(), key);
                if (existing == null) {
                    owners.put(key.id(), stage.id());
                } else if (!existing.type().equals(key.type())) {
                    warnings.add(stage.id() + " declares " + key.id() + " as " + key.type().describe() + " but "
                            + owners.get(key.id()) + " declared it as " + existing.type().describe() + "; ignored");
                } else {
                    String owner = owners.get(key.id());
                    if (!owner.equals(stage.id())) {
                        shared.computeIfAbsent(key.id(), id -> new LinkedHashSet<>(List.of(owner))).add(stage.id());
                    }
                }
            }
        }
        Map<String, List<String>> frozen = new HashMap<>();
        shared.forEach((id, set) -> frozen.put(id, List.copyOf(set)));
        return new Result(new SettingRegistry(Collections.unmodifiableMap(keys), owners, frozen), List.copyOf(warnings));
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
        return owners.get(id);
    }

    /** Every stage that declares this setting, owner first. */
    public List<String> users(String id) {
        List<String> many = shared.get(id);
        if (many != null) return many;
        String owner = owners.get(id);
        return owner == null ? List.of() : List.of(owner);
    }

    /** The typed value of {@code json} for this setting, or null when the id is unknown or the value does not fit. */
    public Object parse(String id, JsonElement json) {
        SettingKey<?> key = keys.get(id);
        return key == null ? null : key.type().parse(json);
    }
}
