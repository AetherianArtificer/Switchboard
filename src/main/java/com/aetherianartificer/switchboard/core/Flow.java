package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Stage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * The steps the wizard walks. Only stages with pages make steps. No stages: no wizard. One stage: just
 * that stage, with no Welcome, Review or side list. Two or more: Welcome, World Basics (when the mods
 * share any setting), each stage in order, Review.
 */
public final class Flow {
    private Flow() {}

    public enum Kind { WELCOME, STAGE, REVIEW }

    public record Step(Kind kind, Stage stage) {
        public static final Step WELCOME = new Step(Kind.WELCOME, null);
        public static final Step REVIEW = new Step(Kind.REVIEW, null);

        public String id() {
            return stage != null ? stage.id() : kind.name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** Every stage with pages, for the wizard opened by command. */
    public static List<Step> of(List<Stage> ordered) {
        return of(ordered, null);
    }

    /**
     * The stages still to set up, for the wizard opened when a world is new or has gained mods.
     *
     * @param only stage ids to include, or null for all
     */
    public static List<Step> of(List<Stage> ordered, Collection<String> only) {
        List<Stage> shown = new ArrayList<>();
        for (Stage stage : ordered) {
            if (!stage.hasPages()) continue;
            if (only != null && !only.contains(stage.id())) continue;
            shown.add(stage);
        }
        List<Step> steps = new ArrayList<>(shown.size() + 3);
        if (shown.size() >= 2) {
            steps.add(Step.WELCOME);
            // The settings mods share, in one place before any one mod's step.
            Stage basics = Basics.of(shown);
            if (basics != null) steps.add(new Step(Kind.STAGE, basics));
        }
        for (Stage stage : shown) steps.add(new Step(Kind.STAGE, stage));
        if (shown.size() >= 2) steps.add(Step.REVIEW);
        return List.copyOf(steps);
    }

    /** Stage ids with pages that are not set up yet in this world, in wizard order. */
    public static List<String> pending(List<Stage> ordered, Set<String> done) {
        List<String> out = new ArrayList<>();
        for (Stage stage : ordered) if (stage.hasPages() && !done.contains(stage.id())) out.add(stage.id());
        return List.copyOf(out);
    }
}
