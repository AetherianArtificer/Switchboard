package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.PlayStyle;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.Stage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The global play style on the Welcome step, merged from every stage in the wizard. A style is offered
 * when at least one stage maps values for it. The draft "is" a style when every mapped value matches;
 * otherwise it reads as Custom.
 */
public final class Styles {
    private Styles() {}

    /** The styles offered, in {@link PlayStyle#ALL} order, each with every stage's values merged. Earlier stages win a clash. */
    public static Map<String, Map<SettingKey<?>, Object>> merged(List<Stage> stages) {
        Map<String, Map<SettingKey<?>, Object>> out = new LinkedHashMap<>();
        for (String style : PlayStyle.ALL) {
            Map<SettingKey<?>, Object> values = new LinkedHashMap<>();
            for (Stage stage : stages) {
                Map<SettingKey<?>, Object> mine = stage.styles().get(style);
                if (mine != null) mine.forEach(values::putIfAbsent);
            }
            if (!values.isEmpty()) out.put(style, values);
        }
        return out;
    }

    /** The style the draft matches, or null for Custom. */
    public static String current(Draft draft, Map<String, Map<SettingKey<?>, Object>> merged) {
        for (Map.Entry<String, Map<SettingKey<?>, Object>> style : merged.entrySet()) {
            boolean match = true;
            for (Map.Entry<SettingKey<?>, Object> e : style.getValue().entrySet()) {
                if (!draft.registry().isKnown(e.getKey().id())) continue;
                if (!Objects.equals(draft.get(e.getKey()), e.getValue())) {
                    match = false;
                    break;
                }
            }
            if (match) return style.getKey();
        }
        return null;
    }

    /** Applies a style; locked settings keep their value. */
    public static void apply(Draft draft, Map<SettingKey<?>, Object> values) {
        draft.applyValues(values);
    }

    /** The style after {@code current} in cycling order (the first when current is Custom). */
    public static String next(String current, Map<String, Map<SettingKey<?>, Object>> merged) {
        List<String> ids = new ArrayList<>(merged.keySet());
        if (ids.isEmpty()) return null;
        int i = current == null ? -1 : ids.indexOf(current);
        return ids.get((i + 1) % ids.size());
    }
}
