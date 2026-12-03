package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.Stage;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Stages mods registered, kept until the first world starts; after that the set is fixed. */
public final class Registrations {
    private Registrations() {}

    private static final List<Stage> STAGES = new ArrayList<>();
    private static final List<Stage> STAND_INS = new ArrayList<>();
    private static boolean frozen;

    /**
     * A stage that only takes part when no real one has its id: the dev demo's stand-ins. They join when
     * the set is fixed, so they never hide a mod's own stage whatever order mods load in.
     */
    public static synchronized void addStandIn(Stage stage) {
        Objects.requireNonNull(stage, "stage");
        if (!frozen) STAND_INS.add(stage);
    }

    public static synchronized void add(Stage stage) {
        Objects.requireNonNull(stage, "stage");
        if (frozen) {
            Log.warn("stage " + stage.id() + " registered after the first world started; ignored. Register during mod construction.");
            return;
        }
        for (Stage existing : STAGES) {
            if (existing.id().equals(stage.id())) {
                Log.warn("stage " + stage.id() + " registered twice; keeping the first");
                return;
            }
        }
        STAGES.add(stage);
    }

    /** Fixes the set and returns it. Later calls return the same set. */
    public static synchronized List<Stage> freeze() {
        if (!frozen) {
            for (Stage standIn : STAND_INS) {
                if (STAGES.stream().noneMatch(s -> s.id().equals(standIn.id()))) STAGES.add(standIn);
            }
            STAND_INS.clear();
        }
        frozen = true;
        return List.copyOf(STAGES);
    }

    public static synchronized List<Stage> all() {
        return List.copyOf(STAGES);
    }

    /** For tests only. */
    public static synchronized void resetForTests() {
        STAGES.clear();
        STAND_INS.clear();
        frozen = false;
    }
}
