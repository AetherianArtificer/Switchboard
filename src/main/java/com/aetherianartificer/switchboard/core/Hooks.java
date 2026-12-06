package com.aetherianartificer.switchboard.core;

import com.aetherianartificer.switchboard.api.v1.WorldSetup;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Lets the API reach the server and client without naming game classes: those layers fill these in. */
public final class Hooks {
    private Hooks() {}

    private static volatile BiPredicate<UUID, String> serverOpen = (player, stage) -> false;
    private static volatile Consumer<String> clientRequest = stage -> {};
    private static volatile Supplier<Optional<WorldSetup>> world = Optional::empty;
    private static volatile java.util.function.BiFunction<String, Object, Object> playerScreen = (stage, parent) -> null;
    private static volatile Predicate<String> modLoaded = id -> false;
    private static final List<Consumer<WorldSetup>> WORLD_START = new CopyOnWriteArrayList<>();
    private static final List<Predicate<Object>> OPEN_OVER = new CopyOnWriteArrayList<>();

    public static void setServerOpen(BiPredicate<UUID, String> opener) {
        serverOpen = opener;
    }

    public static void setClientRequest(Consumer<String> request) {
        clientRequest = request;
    }

    public static void setWorld(Supplier<Optional<WorldSetup>> supplier) {
        world = supplier;
    }

    public static void setPlayerScreen(java.util.function.BiFunction<String, Object, Object> opener) {
        playerScreen = opener;
    }

    public static Object playerScreen(String stageId, Object parent) {
        return playerScreen.apply(stageId, parent);
    }

    public static void setModLoaded(Predicate<String> test) {
        modLoaded = test;
    }

    public static boolean modLoaded(String modId) {
        return modLoaded.test(modId);
    }

    public static boolean openFor(UUID player, String stageId) {
        return serverOpen.test(player, stageId);
    }

    public static void requestOpen(String stageId) {
        clientRequest.accept(stageId);
    }

    public static Optional<WorldSetup> world() {
        return world.get();
    }

    public static void onWorldStart(Consumer<WorldSetup> listener) {
        WORLD_START.add(listener);
    }

    /** Runs every world-start listener; one that throws is logged and the rest still run. */
    public static void worldStarted(WorldSetup setup) {
        for (Consumer<WorldSetup> listener : WORLD_START) {
            try {
                listener.accept(setup);
            } catch (RuntimeException e) {
                Log.warn("a Switchboard world-start listener failed", e);
            }
        }
    }

    public static void openOver(Predicate<Object> screen) {
        OPEN_OVER.add(screen);
    }

    /** Whether a first-run wizard may open on top of this screen instead of waiting for it to close. */
    public static boolean mayOpenOver(Object screen) {
        for (Predicate<Object> p : OPEN_OVER) {
            try {
                if (p.test(screen)) return true;
            } catch (RuntimeException e) {
                Log.warn("a Switchboard open-over test failed", e);
            }
        }
        return false;
    }
}
