package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Ranks;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Plain headings for the side list of mods, by rank band ({@link Ranks}): "Time & World" over About Time,
 * "People" over Let's Talk and Townstead, and so on. Each mod keeps its own row; a heading only marks
 * where a band starts. Welcome and Review sit outside any band, and a list that stays in one band shows no
 * headings at all.
 */
public final class Sections {
    private Sections() {}

    /** The band a rank falls in, or {@code other} for ranks past the named bands. Each band runs to halfway to the next. */
    public static String of(int rank) {
        if (rank < (Ranks.TIME_AND_WORLD + Ranks.PEOPLE) / 2) return "time_and_world";
        if (rank < (Ranks.PEOPLE + Ranks.WORLD_SYSTEMS) / 2) return "people";
        if (rank < (Ranks.WORLD_SYSTEMS + Ranks.CONFLICT) / 2) return "world_systems";
        if (rank < (Ranks.CONFLICT + Ranks.FLAVOR) / 2) return "conflict";
        if (rank < (Ranks.FLAVOR + Ranks.DEFAULT) / 2) return "flavor";
        return "other";
    }

    /** A stage's heading: its chosen topic, else its rank band. Welcome, Review and World Basics have none. */
    public static String bandOf(com.aetherianartificer.switchboard.api.v1.Stage stage) {
        if (stage == null || Basics.is(stage)) return null;
        return stage.topic() != null ? stage.topic() : of(stage.rank());
    }

    public static String nameKey(String band) {
        return "switchboard.section." + band;
    }

    /** A side-list row: a heading (band set, step -1) or a step (band null). */
    public record Row(String band, int step) {
        public boolean heading() {
            return band != null;
        }
    }

    /** The side list's rows: every step, with a heading where a new band starts. */
    public static List<Row> rows(List<Flow.Step> steps) {
        List<String> bands = new ArrayList<>();
        for (Flow.Step step : steps) bands.add(bandOf(step.stage()));
        boolean headed = bands.stream().filter(Objects::nonNull).distinct().count() > 1;
        List<Row> out = new ArrayList<>();
        String last = null;
        for (int i = 0; i < steps.size(); i++) {
            String band = bands.get(i);
            if (headed && band != null && !band.equals(last)) out.add(new Row(band, -1));
            if (band != null) last = band;
            out.add(new Row(null, i));
        }
        return out;
    }
}
