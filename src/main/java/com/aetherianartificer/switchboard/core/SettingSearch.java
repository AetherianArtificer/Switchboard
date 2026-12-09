package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.Stage;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;

/**
 * The side list's search: settings across every mod in the wizard whose name (as the player reads it),
 * id, or mod name contains every word typed. Only settings that show on some page are found, since a hit
 * opens that page. A shared setting is found once, under the step that owns it.
 */
public final class SettingSearch {
    private SettingSearch() {}

    public record Hit(String stageId, String settingId) {}

    /** What one setting is found by, lowercased once. */
    private record Entry(String stageId, String settingId, String text) {}

    /**
     * The text of every setting that shows on a page, in wizard order, made once per wizard so each keystroke
     * only compares strings. A shared setting is listed under every stage that shows it.
     */
    public static final class Index {
        private final List<Entry> entries;

        private Index(List<Entry> entries) {
            this.entries = entries;
        }
    }

    public static Index index(List<Flow.Step> steps, Function<SettingKey<?>, String> label, Function<Stage, String> stageName) {
        List<Entry> entries = new ArrayList<>();
        for (Flow.Step step : steps) {
            Stage stage = step.stage();
            if (stage == null) continue;
            String mod = stageName.apply(stage).toLowerCase(Locale.ROOT);
            for (SettingKey<?> key : stage.settings()) {
                if (!Locate.shown(stage, key.id())) continue;
                entries.add(new Entry(stage.id(), key.id(), (label.apply(key) + " " + key.id() + " " + mod).toLowerCase(Locale.ROOT)));
            }
        }
        return new Index(List.copyOf(entries));
    }

    public static List<Hit> find(List<Flow.Step> steps, String query, Function<SettingKey<?>, String> label,
                                 Function<Stage, String> stageName, int limit) {
        return find(index(steps, label, stageName), query, limit);
    }

    /** Settings whose text holds every word of the query, each found once (under the first stage that matches). */
    public static List<Hit> find(Index index, String query, int limit) {
        String[] words = query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        if (words.length == 0 || words[0].isEmpty()) return List.of();
        List<Hit> hits = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Entry e : index.entries) {
            if (seen.contains(e.settingId())) continue;
            boolean all = true;
            for (String w : words) {
                if (!e.text().contains(w)) {
                    all = false;
                    break;
                }
            }
            if (!all) continue;
            seen.add(e.settingId());
            hits.add(new Hit(e.stageId(), e.settingId()));
            if (hits.size() >= limit) return hits;
        }
        return hits;
    }
}
