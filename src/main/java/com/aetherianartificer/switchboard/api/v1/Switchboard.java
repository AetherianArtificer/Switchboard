package com.aetherianartificer.switchboard.api.v1;

import com.aetherianartificer.switchboard.core.Hooks;
import com.aetherianartificer.switchboard.core.PlayerSettings;
import com.aetherianartificer.switchboard.core.Registrations;
import com.aetherianartificer.switchboard.core.ValueStore;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The way in for mods. Register a {@link Stage} while your mod is being constructed, then read settings
 * with {@link #get} anywhere on the server (and on clients, which receive the values in effect).
 *
 * <pre>{@code
 * static final SettingKey<Boolean> GORE = SettingKey.shared("gore", SettingType.bool(), true);
 * static final SettingKey<Boolean> HUNGER = SettingKey.backedBy("townstead:needs.hunger", SettingType.bool(), MyConfig.HUNGER::get);
 *
 * Switchboard.register(Stage.builder("townstead").rank(Ranks.PEOPLE).after("abouttime")
 *         .page(Page.of("main", "townstead.switchboard.main", Element.toggle(HUNGER), Element.toggle(GORE)))
 *         .build());
 * }</pre>
 */
public final class Switchboard {
    private Switchboard() {}

    public static final String MOD_ID = "switchboard";
    public static final int API_VERSION = 1;

    /** Adds a stage. Call it during mod construction; stages registered after the first world starts are ignored. */
    public static void register(Stage stage) {
        for (SettingKey<?> key : stage.settings()) {
            if (key.isPlayer()) throw new IllegalArgumentException(key + " is a player's setting; it goes on a stage given to registerPlayer");
        }
        Registrations.add(stage);
    }

    /**
     * Client side: adds a stage of players' own settings ({@link SettingKey#player}), shown on its own screen that
     * anyone can open, in a world or not. One per mod; it can share its id with the mod's world stage.
     */
    public static void registerPlayer(Stage stage) {
        for (SettingKey<?> key : stage.settings()) {
            if (!key.isPlayer()) throw new IllegalArgumentException(key + " is a world setting; it goes on a stage given to register");
        }
        PlayerSettings.register(stage);
    }

    /**
     * Client side: the players' settings screen at the given stage (or the first, when null), as a
     * {@code net.minecraft.client.gui.screens.Screen} for a mod's config button. Closing it goes back to
     * {@code parent}, a Screen or null. Null when no such stage is registered.
     */
    public static Object playerScreen(String stageId, Object parent) {
        return Hooks.playerScreen(stageId, parent);
    }

    /** The value in effect: modpack lock, then the world's own choice, then the modpack default, then the key's fallback. */
    public static <T> T get(SettingKey<T> key) {
        return ValueStore.get(key);
    }

    /** Reads the values in effect. */
    public static SettingView view() {
        return ValueStore.VIEW;
    }

    /** Runs after every change of the values in effect, with the ids that changed, on whichever thread applied them. */
    public static void onChange(ChangeListener listener) {
        ValueStore.listen(listener);
    }

    /**
     * Server side: opens the wizard for an online player who may configure the world, at the given stage
     * (or the first, when null). For a mod's own command, like {@code /townstead switchboard}.
     * Returns false when the player is not online, may not configure, or no world is running.
     */
    public static boolean openFor(UUID player, String stageId) {
        return Hooks.openFor(player, stageId);
    }

    /**
     * Client side: asks the server to open the wizard at the given stage (or the first, when null), as from
     * a button on a mod's config screen. Does nothing outside a world.
     */
    public static void requestOpen(String stageId) {
        Hooks.requestOpen(stageId);
    }

    /**
     * Server side: the running world's own values and setup progress, or empty when no world is running.
     * For a mod's commands; to migrate old settings when a world loads, use {@link #onWorldStart}.
     */
    public static Optional<WorldSetup> world() {
        return Hooks.world();
    }

    /**
     * Server side: runs each time a world starts, after Switchboard has read the modpack file and before
     * the values take effect or anyone joins. The place to move a mod's old per-world settings into
     * Switchboard: check {@link WorldSetup#isFirstLoad()}, {@link WorldSetup#set} the old values and
     * {@link WorldSetup#markSetUp} the stage if the old setup was already done.
     */
    public static void onWorldStart(Consumer<WorldSetup> listener) {
        Hooks.onWorldStart(listener);
    }

    /**
     * Client side: lets the new-world wizard open on top of a screen that another mod shows on first
     * join, instead of waiting for it to close. That screen comes back when the wizard closes.
     * The test receives the screen on display (a {@code net.minecraft.client.gui.screens.Screen}).
     * <pre>{@code Switchboard.openOver(screen -> screen instanceof DestinyScreen);}</pre>
     */
    public static void openOver(Predicate<Object> screen) {
        Hooks.openOver(screen);
    }

    @FunctionalInterface
    public interface ChangeListener {
        void changed(Set<String> keys);
    }
}
