package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Element;
import com.aetherianartificer.switchboard.api.v1.Page;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * "World Basics": one step, right after Welcome, holding every setting that mods share ({@code shared:*}),
 * so a player sets Seasons or Gore once, in plain view, without knowing which mod it lives in. Being
 * first, it owns those settings; each mod's own step shows them read-only with a way back here.
 * It only appears when the wizard has two or more mods and at least one shared setting among them.
 */
public final class Basics {
    private Basics() {}

    public static final String ID = "switchboard";

    /** The World Basics stage for these mods, or null when there is nothing shared to put on it. */
    public static Stage of(List<Stage> stages) {
        Map<String, SettingKey<?>> shared = new LinkedHashMap<>();
        for (Stage stage : stages) {
            for (SettingKey<?> key : stage.settings()) if (key.isShared()) shared.putIfAbsent(key.id(), key);
        }
        if (shared.isEmpty()) return null;
        List<Element> elements = new ArrayList<>();
        for (SettingKey<?> key : shared.values()) elements.add(element(key));
        return Stage.builder(ID)
                .rank(Integer.MIN_VALUE)
                .title("switchboard.basics.title")
                .description("switchboard.basics.description")
                .tab(new Page("basics", "switchboard.basics.title", elements))
                .build();
    }

    @SuppressWarnings("unchecked")
    private static Element element(SettingKey<?> key) {
        SettingType<?> type = key.type();
        if (type instanceof SettingType.Bool) return Element.toggle((SettingKey<Boolean>) key);
        if (type instanceof SettingType.Choice || type instanceof SettingType.DynamicChoice) return Element.cycle((SettingKey<String>) key);
        if (type instanceof SettingType.IntRange || type instanceof SettingType.DecimalRange) {
            return Element.slider((SettingKey<? extends Number>) key);
        }
        return Element.field(key);
    }

    public static boolean is(Stage stage) {
        return stage != null && ID.equals(stage.id());
    }
}
