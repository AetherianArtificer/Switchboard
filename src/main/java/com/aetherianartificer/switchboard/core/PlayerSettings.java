package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Choices;
import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.SettingType;
import com.aetherianartificer.switchboard.api.v1.Stage;
import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The stages of players' own settings, and the session that edits them. Client only, with no server involved. */
public final class PlayerSettings {
    private PlayerSettings() {}

    private static final List<Stage> STAGES = new ArrayList<>();

    public static synchronized void register(Stage stage) {
        for (Stage existing : STAGES) {
            if (existing.id().equals(stage.id())) {
                Log.warn("player stage " + stage.id() + " registered twice; keeping the first");
                return;
            }
        }
        STAGES.add(stage);
    }

    /** A session over every mod's player settings, open at one of them; null when that one (or any) is missing. */
    public static Session open(String stageId) {
        List<Stage> stages;
        synchronized (PlayerSettings.class) {
            stages = StageOrder.sort(STAGES).order().stream().filter(Stage::hasPages).toList();
        }
        if (stages.isEmpty() || stageId != null && stages.stream().noneMatch(s -> s.id().equals(stageId))) return null;
        SettingRegistry.Result registry = SettingRegistry.build(stages);
        registry.warnings().forEach(Log::warn);
        Map<String, JsonElement> now = new LinkedHashMap<>();
        Map<String, List<Choices.Option>> found = new LinkedHashMap<>();
        for (SettingKey<?> key : registry.registry().all()) {
            JsonElement json = current(key);
            if (json != null) now.put(key.id(), json);
            if (key.type() instanceof SettingType.DynamicChoice choice) {
                try {
                    List<Choices.Option> options = choice.source().options();
                    if (options != null) found.put(key.id(), List.copyOf(options));
                } catch (RuntimeException e) {
                    Log.warn("choices for " + key.id() + " could not be listed", e);
                }
            }
        }
        Draft draft = new Draft(registry.registry(), now, Map.of(), Set.of());
        draft.setFoundChoices(found);
        List<Flow.Step> steps = stages.stream().map(s -> new Flow.Step(Flow.Kind.STAGE, s)).toList();
        return new Session(steps, draft, false, stageId);
    }

    private static <T> JsonElement current(SettingKey<T> key) {
        T value = key.fallback();
        return value == null ? null : key.type().toJson(value);
    }

    /** Writes only what changed, so a value that could not be shown (its pack is off) is never overwritten. */
    public static void save(Session session) {
        Draft draft = session.draft();
        Set<String> changed = draft.changed();
        for (String id : changed) write(draft, draft.registry().key(id));
        for (Flow.Step step : session.steps()) {
            Stage stage = step.stage();
            if (stage == null || stage.onSave() == null || stage.settings().stream().noneMatch(k -> changed.contains(k.id()))) continue;
            try {
                stage.onSave().run();
            } catch (RuntimeException e) {
                Log.warn("saving " + stage.id() + "'s settings failed", e);
            }
        }
        PlayerStore.flush();
    }

    private static <T> void write(Draft draft, SettingKey<T> key) {
        T value = draft.get(key);
        if (value == null) return;
        try {
            key.write(value);
        } catch (RuntimeException e) {
            Log.warn("could not change " + key, e);
        }
    }

    /** For tests only. */
    public static synchronized void resetForTests() {
        STAGES.clear();
    }
}
