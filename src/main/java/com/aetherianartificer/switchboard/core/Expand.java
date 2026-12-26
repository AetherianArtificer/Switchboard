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
 * Turns a stage's {@link Element.Found} spots into rows of the settings found there, so the rest of Switchboard
 * (the registry, the draft, review, search, Defaults) sees ordinary settings. The server finds them; the
 * wizard rebuilds the same stage from what the server sent.
 */
public final class Expand {
    private Expand() {}

    /** What each stage found, by stage id, then by the found element's id. */
    public record Found(Map<String, Map<String, List<SettingKey<?>>>> byStage) {
        public static final Found NONE = new Found(Map.of());

        public Map<String, List<SettingKey<?>>> of(String stageId) {
            return byStage.getOrDefault(stageId, Map.of());
        }
    }

    /** Asks every found element of these stages for its settings now, dropping (with a warning) any that can't be. */
    public static Found find(List<Stage> stages) {
        Map<String, Map<String, List<SettingKey<?>>>> out = new LinkedHashMap<>();
        for (Stage stage : stages) {
            for (Page page : stage.pages()) {
                for (Element e : page.elements()) {
                    if (!(e instanceof Element.Found f)) continue;
                    List<SettingKey<?>> found = new ArrayList<>();
                    List<SettingKey<?>> listed;
                    try {
                        listed = f.source().settings();
                    } catch (RuntimeException | LinkageError error) {
                        Log.warn(stage.id() + ": settings for " + f.id() + " could not be found", error);
                        continue;
                    }
                    if (listed == null) continue;
                    for (SettingKey<?> key : listed) {
                        String why = refusal(stage, key);
                        if (why != null) Log.warn(stage.id() + " found " + key + ", which " + why + "; ignored");
                        else if (found.stream().noneMatch(k -> k.id().equals(key.id()))) found.add(key);
                    }
                    out.computeIfAbsent(stage.id(), k -> new LinkedHashMap<>()).put(f.id(), List.copyOf(found));
                }
            }
        }
        return new Found(out);
    }

    private static String refusal(Stage stage, SettingKey<?> key) {
        if (key == null) return "is null";
        if (key.isPlayer()) return "is a player's setting";
        if (key.type() instanceof SettingType.DynamicChoice) return "is a choice found at run time";
        if (!key.isShared() && !key.namespace().equals(stage.id())) return "is outside the stage's namespace";
        return null;
    }

    /** Every stage with its found spots turned into rows; stages without any are returned as they are. */
    public static List<Stage> all(List<Stage> stages, Found found) {
        List<Stage> out = new ArrayList<>(stages.size());
        for (Stage stage : stages) out.add(stage(stage, found.of(stage.id())));
        return out;
    }

    /** The stage with each found spot replaced by a row per setting found there (none when nothing was found). */
    public static Stage stage(Stage stage, Map<String, List<SettingKey<?>>> found) {
        boolean any = false;
        for (Page page : stage.pages()) for (Element e : page.elements()) if (e instanceof Element.Found) any = true;
        if (!any) return stage;
        Stage.Builder b = Stage.builder(stage.id()).rank(stage.rank()).title(stage.titleKey());
        b.after(stage.after().toArray(String[]::new)).before(stage.before().toArray(String[]::new));
        if (stage.descriptionKey() != null) b.description(stage.descriptionKey());
        if (stage.icon() != null) b.icon(stage.icon());
        if (stage.topic() != null) b.topic(stage.topic());
        if (stage.onSave() != null) b.onSave(stage.onSave());
        b.settings(stage.settings().toArray(SettingKey<?>[]::new));
        for (Page page : stage.pages()) {
            List<Element> elements = new ArrayList<>();
            for (Element e : page.elements()) {
                if (!(e instanceof Element.Found f)) {
                    elements.add(e);
                    continue;
                }
                for (SettingKey<?> key : found.getOrDefault(f.id(), List.of())) {
                    b.settings(key);
                    elements.add(visible(Basics.element(key), f));
                }
            }
            Page expanded = new Page(page.id(), page.titleKey(), elements);
            if (stage.tabs().contains(page)) b.tab(expanded);
            else b.page(expanded);
        }
        stage.styles().forEach(b::style);
        return b.build();
    }

    private static Element visible(Element row, Element.Found f) {
        if (row instanceof Element.Toggle t) return t.when(f.visible());
        if (row instanceof Element.Cycle c) return c.when(f.visible());
        if (row instanceof Element.Slider s) return s.when(f.visible());
        if (row instanceof Element.Field x) return x.when(f.visible());
        return row;
    }
}
