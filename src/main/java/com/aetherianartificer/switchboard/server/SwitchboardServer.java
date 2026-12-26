package com.aetherianartificer.switchboard.server;

import com.aetherianartificer.switchboard.api.v1.Stage;
import com.aetherianartificer.switchboard.api.v1.Switchboard;
import com.aetherianartificer.switchboard.api.v1.WorldSetup;
import com.aetherianartificer.switchboard.core.Expand;
import com.aetherianartificer.switchboard.core.Flow;
import com.aetherianartificer.switchboard.core.Hooks;
import com.aetherianartificer.switchboard.core.Layers;
import com.aetherianartificer.switchboard.core.Log;
import com.aetherianartificer.switchboard.core.PackFile;
import com.aetherianartificer.switchboard.core.Registrations;
import com.aetherianartificer.switchboard.core.SettingRegistry;
import com.aetherianartificer.switchboard.core.StageOrder;
import com.aetherianartificer.switchboard.core.ValueStore;
import com.aetherianartificer.switchboard.core.Wire;
import com.aetherianartificer.switchboard.net.OpenS2C;
import com.aetherianartificer.switchboard.net.SwitchboardNet;
import com.aetherianartificer.switchboard.net.SyncS2C;
import com.google.gson.JsonElement;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
//? if neoforge {
import net.neoforged.fml.loading.FMLPaths;
//?} else {
/*import net.minecraftforge.fml.loading.FMLPaths;
*///?}

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Builds the wizard order and settings once the first world starts, resolves each world's values, keeps
 * {@link ValueStore} and every client in step, and opens and saves the wizard. Precedence: modpack lock,
 * world value, modpack default, fallback.
 */
public final class SwitchboardServer {
    private SwitchboardServer() {}

    public enum Result { OK, UNKNOWN, INVALID, LOCKED }

    /** The order, settings and modpack file in effect while a world runs. */
    public record Snapshot(List<Stage> order, SettingRegistry registry, PackFile.Pack pack, Expand.Found found) {
        public Snapshot(List<Stage> order, SettingRegistry registry, PackFile.Pack pack) {
            this(order, registry, pack, Expand.Found.NONE);
        }

        /** The stages the wizard shows: every stage but those the modpack hides. Hidden ones still apply their settings. */
        public List<Stage> visible() {
            return order.stream().filter(s -> !pack.hidden().contains(s.id())).toList();
        }
    }

    private static volatile Snapshot snapshot;
    private static volatile MinecraftServer running;
    private static volatile ServerWorldSetup setup;

    static {
        Hooks.setWorld(() -> Optional.ofNullable(setup));
        Hooks.setServerOpen((uuid, stageId) -> {
            MinecraftServer server = running;
            if (server == null) return false;
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player == null || !canConfigure(player)) return false;
            open(player, false, stageId);
            return true;
        });
    }

    public static Snapshot snapshot() {
        Snapshot s = snapshot;
        return s != null ? s : new Snapshot(List.of(), SettingRegistry.EMPTY, PackFile.Pack.EMPTY);
    }

    public static void onServerStarting(MinecraftServer server) {
        running = server;
        build();
        WorldSettingsData data = WorldSettingsData.get(server);
        boolean firstLoad = data.created();
        if (firstLoad && server.overworld().getGameTime() > 0) {
            // A world that already ran before Switchboard skips setup for what is installed now.
            data.markSetUp(snapshot().order().stream().map(Stage::id).toList());
        }
        // Stages the modpack skips count as set up, so the wizard passes them by.
        List<String> skipped = snapshot().order().stream().map(Stage::id).filter(snapshot().pack().skipped()::contains).toList();
        if (!skipped.isEmpty()) data.markSetUp(skipped);
        // Mods move their old per-world settings in here, before the values take effect.
        ServerWorldSetup next = new ServerWorldSetup(server, firstLoad);
        next.starting = true;
        setup = next;
        Hooks.worldStarted(next);
        next.starting = false;
        refresh(server);
    }

    public static void onServerStopping() {
        running = null;
        setup = null;
        snapshot = null;
        ValueStore.clear();
    }

    /** Re-reads the modpack file, asks stages for the settings they find now, and rebuilds the order and settings. */
    private static void build() {
        PackFile.Parsed parsed = PackFile.parse(readPack());
        parsed.warnings().forEach(Log::warn);
        // Settings found at run time (from datapacks, say) become ordinary rows of their stage.
        List<Stage> registered = Registrations.freeze();
        Expand.Found found = Expand.find(registered);
        // Hidden stages stay in the order and the registry, so their settings (and the pack's values for them) apply.
        StageOrder.Result order = StageOrder.sort(Expand.all(registered, found), parsed.pack().ranks(), java.util.Set.of());
        order.warnings().forEach(Log::warn);
        SettingRegistry.Result registry = SettingRegistry.build(order.order());
        registry.warnings().forEach(Log::warn);
        PackFile.Parsed pack = parsed.pack().validated(registry.registry());
        pack.warnings().forEach(Log::warn);
        snapshot = new Snapshot(order.order(), registry.registry(), pack.pack(), found);
    }

    public static Path configDir() {
        return FMLPaths.CONFIGDIR.get().resolve(Switchboard.MOD_ID);
    }

    private static String readPack() {
        Path file = configDir().resolve("pack.json");
        if (!Files.isRegularFile(file)) return "{}";
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.warn("could not read " + file, e);
            return "{}";
        }
    }

    /** Recomputes the values in effect and sends them to every player. */
    public static void refresh(MinecraftServer server) {
        Snapshot s = snapshot();
        WorldSettingsData data = WorldSettingsData.get(server);
        ValueStore.apply(s.registry(), Layers.effective(s.pack().values(), s.pack().locked(), data.values()));
        SyncS2C sync = new SyncS2C(Wire.encodeValues(ValueStore.overrides()));
        for (ServerPlayer player : server.getPlayerList().getPlayers()) SwitchboardNet.send(player, sync);
    }

    public static boolean canConfigure(ServerPlayer player) {
        return player.hasPermissions(2) || player.server.isSingleplayerOwner(player.getGameProfile());
    }

    /** Stage ids still to set up in this world, in wizard order. */
    public static List<String> pending(MinecraftServer server) {
        return Flow.pending(snapshot().visible(), WorldSettingsData.get(server).setUp());
    }

    /**
     * A new world opens the wizard for whoever may set it up. A world that is already set up and has gained
     * a mod does what the modpack says: by default it tells operators in chat, with a link, instead of
     * putting a screen in front of them.
     */
    public static void onLogin(ServerPlayer player) {
        SwitchboardNet.send(player, new SyncS2C(Wire.encodeValues(ValueStore.overrides())));
        PackFile.Pack pack = snapshot().pack();
        if (!pack.showOnNewWorld() || !canConfigure(player)) return;
        List<String> pending = pending(player.server);
        if (pending.isEmpty()) return;
        WorldSettingsData data = WorldSettingsData.get(player.server);
        boolean fresh = snapshot().order().stream().noneMatch(s -> data.setUp().contains(s.id()) && !pack.skipped().contains(s.id()));
        if (fresh) {
            open(player, true, null);
            return;
        }
        switch (pack.newMods()) {
            case OPEN -> open(player, true, null);
            case SKIP -> data.markSetUp(pending);
            case PROMPT -> player.sendSystemMessage(newModsLine(pending));
        }
    }

    /** "Switchboard: Warstead has new world settings. [Set up]", the link opening just those mods. */
    private static net.minecraft.network.chat.Component newModsLine(List<String> pending) {
        net.minecraft.network.chat.MutableComponent names = net.minecraft.network.chat.Component.empty();
        for (int i = 0; i < pending.size(); i++) {
            if (i > 0) names.append(", ");
            String id = pending.get(i);
            Stage stage = snapshot().order().stream().filter(s -> s.id().equals(id)).findFirst().orElse(null);
            names.append(stage == null ? net.minecraft.network.chat.Component.literal(id) : net.minecraft.network.chat.Component.translatable(stage.titleKey()));
        }
        net.minecraft.network.chat.Component link = net.minecraft.network.chat.Component.translatable("switchboard.newmods.link")
                .withStyle(style -> style.withColor(net.minecraft.ChatFormatting.GREEN).withUnderlined(true)
                        .withClickEvent(new net.minecraft.network.chat.ClickEvent(net.minecraft.network.chat.ClickEvent.Action.RUN_COMMAND, "/switchboard setup"))
                        .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT,
                                net.minecraft.network.chat.Component.translatable("switchboard.newmods.hover"))));
        return net.minecraft.network.chat.Component.translatable(pending.size() == 1 ? "switchboard.newmods.one" : "switchboard.newmods", names, link);
    }

    /**
     * Writes {@code config/switchboard/pack.export.json}: the modpack file as it is, with its values replaced by
     * every value in effect in this world, so a modpack maker can set a world up in the wizard and ship that.
     */
    public static Path export(MinecraftServer server) throws IOException {
        Snapshot s = snapshot();
        Map<String, JsonElement> values = Layers.effective(s.pack().values(), s.pack().locked(), WorldSettingsData.get(server).values());
        Path file = configDir().resolve("pack.export.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, PackFile.export(s.pack(), values), StandardCharsets.UTF_8);
        return file;
    }

    /**
     * Sends the wizard to a player.
     *
     * @param firstRun walk only the stages this world has not set up yet, with no Cancel
     * @param openAt   the stage to start on, or null for the first step
     */
    public static void open(ServerPlayer player, boolean firstRun, String openAt) {
        Snapshot s = snapshot();
        WorldSettingsData data = WorldSettingsData.get(player.server);
        List<String> order = s.visible().stream().map(Stage::id).toList();
        // Run-time choices: ask now, with datapacks loaded, and send what was found.
        Map<String, List<com.aetherianartificer.switchboard.api.v1.Choices.Option>> choices = new LinkedHashMap<>();
        for (var key : s.registry().all()) {
            if (key.type() instanceof com.aetherianartificer.switchboard.api.v1.SettingType.DynamicChoice dynamic) {
                try {
                    List<com.aetherianartificer.switchboard.api.v1.Choices.Option> found = dynamic.source().options();
                    if (found != null) choices.put(key.id(), List.copyOf(found));
                } catch (RuntimeException e) {
                    Log.warn("choices for " + key.id() + " could not be listed", e);
                }
            }
        }
        Wire.Open open = new Wire.Open(firstRun, data.values(), s.pack().values(), s.pack().locked(), order,
                firstRun ? pending(player.server) : null, openAt, choices, s.found());
        SwitchboardNet.send(player, new OpenS2C(Wire.encode(open)));
    }

    public static void handleRequest(ServerPlayer player, String openAt) {
        if (canConfigure(player)) open(player, false, openAt == null || openAt.isEmpty() ? null : openAt);
    }

    /** Replaces the world's own values with what the wizard sent, keeping only known, unlocked, valid ones. */
    public static void handleSave(ServerPlayer player, String json) {
        if (!canConfigure(player)) return;
        Snapshot s = snapshot();
        Wire.Save save = Wire.decodeSave(json);
        Map<String, JsonElement> accepted = new LinkedHashMap<>();
        save.world().forEach((key, value) -> {
            if (!s.pack().isLocked(key) && s.registry().parse(key, value) != null) accepted.put(key, value);
        });
        WorldSettingsData data = WorldSettingsData.get(player.server);
        data.replaceAll(accepted);
        List<String> finished = new ArrayList<>();
        for (Stage stage : s.order()) if (save.finished().contains(stage.id())) finished.add(stage.id());
        data.markSetUp(finished);
        refresh(player.server);
    }

    public static void markSetUp(MinecraftServer server, List<String> stageIds) {
        WorldSettingsData.get(server).markSetUp(stageIds);
    }

    public static Result set(MinecraftServer server, String key, JsonElement value) {
        Snapshot s = snapshot();
        if (!s.registry().isKnown(key)) return Result.UNKNOWN;
        if (s.pack().isLocked(key)) return Result.LOCKED;
        if (s.registry().parse(key, value) == null) return Result.INVALID;
        WorldSettingsData.get(server).set(key, value);
        refresh(server);
        return Result.OK;
    }

    public static Result reset(MinecraftServer server, String key) {
        Snapshot s = snapshot();
        if (!s.registry().isKnown(key)) return Result.UNKNOWN;
        if (s.pack().isLocked(key)) return Result.LOCKED;
        WorldSettingsData.get(server).remove(key);
        refresh(server);
        return Result.OK;
    }

    public static Layers.Source sourceOf(MinecraftServer server, String key) {
        PackFile.Pack pack = snapshot().pack();
        return Layers.sourceOf(key, pack.values(), pack.locked(), WorldSettingsData.get(server).values());
    }

    /** Re-reads the modpack file without restarting the world. The set of stages stays as it is. */
    public static void reload(MinecraftServer server) {
        build();
        refresh(server);
    }

    /** Datapacks reloaded: settings found from them may have come or gone. Values set for ones gone are kept. */
    public static void datapacksReloaded(MinecraftServer server) {
        if (running != server) return;
        build();
        refresh(server);
    }

    /** {@link WorldSetup} over the running world. While world-start listeners run, changes wait for one refresh. */
    private static final class ServerWorldSetup implements WorldSetup {
        private final MinecraftServer server;
        private final boolean firstLoad;
        private volatile boolean starting;

        ServerWorldSetup(MinecraftServer server, boolean firstLoad) {
            this.server = server;
            this.firstLoad = firstLoad;
        }

        @Override
        public Map<String, JsonElement> values() {
            return WorldSettingsData.get(server).values();
        }

        @Override
        public WorldSetup.Result set(String settingId, JsonElement value) {
            Snapshot s = snapshot();
            if (!s.registry().isKnown(settingId)) return WorldSetup.Result.UNKNOWN;
            if (s.pack().isLocked(settingId)) return WorldSetup.Result.LOCKED;
            if (value == null || s.registry().parse(settingId, value) == null) return WorldSetup.Result.INVALID;
            WorldSettingsData.get(server).set(settingId, value);
            if (!starting) refresh(server);
            return WorldSetup.Result.OK;
        }

        @Override
        public WorldSetup.Result reset(String settingId) {
            Snapshot s = snapshot();
            if (!s.registry().isKnown(settingId)) return WorldSetup.Result.UNKNOWN;
            if (s.pack().isLocked(settingId)) return WorldSetup.Result.LOCKED;
            WorldSettingsData.get(server).remove(settingId);
            if (!starting) refresh(server);
            return WorldSetup.Result.OK;
        }

        @Override
        public boolean isSetUp(String stageId) {
            return WorldSettingsData.get(server).setUp().contains(stageId);
        }

        @Override
        public void markSetUp(String stageId) {
            WorldSettingsData.get(server).markSetUp(List.of(stageId));
        }

        @Override
        public boolean isFirstLoad() {
            return firstLoad;
        }
    }
}
