package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.SettingKey;
import com.aetherianartificer.switchboard.api.v1.Stage;

import java.util.ArrayList;
import java.util.LinkedHashSet;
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

    public static List<Hit> find(List<Flow.Step> steps, String query, Function<SettingKey<?>, String> label,
                                 Function<Stage, String> stageName, int limit) {
        String[] words = query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        if (words.length == 0 || words[0].isEmpty()) return List.of();
        List<Hit> hits = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (Flow.Step step : steps) {
            Stage stage = step.stage();
            if (stage == null) continue;
            String mod = stageName.apply(stage).toLowerCase(Locale.ROOT);
            for (SettingKey<?> key : stage.settings()) {
                if (seen.contains(key.id()) || Locate.find(stage, key.id()) == null) continue;
                String text = (label.apply(key) + " " + key.id() + " " + mod).toLowerCase(Locale.ROOT);
                boolean all = true;
                for (String w : words) {
                    if (!text.contains(w)) {
                        all = false;
                        break;
                    }
                }
                if (!all) continue;
                seen.add(key.id());
                hits.add(new Hit(stage.id(), key.id()));
                if (hits.size() >= limit) return hits;
            }
        }
        return hits;
    }
}
