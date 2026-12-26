package com.aetherianartificer.switchboard.client;

import com.aetherianartificer.switchboard.api.v1.Stage;
import com.aetherianartificer.switchboard.core.Draft;
import com.aetherianartificer.switchboard.core.Flow;
import com.aetherianartificer.switchboard.core.Hooks;
import com.aetherianartificer.switchboard.core.PlayerSettings;
import com.aetherianartificer.switchboard.core.PlayerStore;
import com.aetherianartificer.switchboard.core.Registrations;
import com.aetherianartificer.switchboard.core.Session;
import com.aetherianartificer.switchboard.core.SettingRegistry;
import com.aetherianartificer.switchboard.core.StageOrder;
import com.aetherianartificer.switchboard.core.ValueStore;
import com.aetherianartificer.switchboard.core.Wire;
import com.aetherianartificer.switchboard.net.RequestC2S;
import com.aetherianartificer.switchboard.net.SwitchboardNet;
import com.aetherianartificer.switchboard.server.SwitchboardServer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What the client does with Switchboard's packets, and when a first-run wizard may take the screen. */
public final class ClientHandlers {
    private ClientHandlers() {}

    private static SettingRegistry registry;
    private static Session pending;

    public static void init() {
        PlayerStore.load(SwitchboardServer.configDir().resolve("player.json"));
        Hooks.setPlayerScreen((stageId, parent) -> {
            Session session = PlayerSettings.open(stageId);
            return session == null ? null : WizardScreen.forPlayer(session).returnTo((Screen) parent);
        });
        Hooks.setClientRequest(stageId -> {
            if (Minecraft.getInstance().getConnection() == null) return;
            SwitchboardNet.toServer(new RequestC2S(stageId == null ? "" : stageId));
        });
    }

    /** Every stage this client knows, ordered as the server would without a modpack file; enough to read values. */
    private static SettingRegistry registry() {
        if (registry == null) registry = SettingRegistry.build(StageOrder.sort(Registrations.freeze()).order()).registry();
        return registry;
    }

    public static void onSync(String json) {
        // In singleplayer the server already filled the same store, in this same game.
        if (Minecraft.getInstance().getSingleplayerServer() != null) return;
        ValueStore.apply(registry(), Wire.decodeValues(json));
    }

    public static void onOpen(String json) {
        Wire.Open open = Wire.decodeOpen(json);
        Map<String, Stage> known = new HashMap<>();
        // With the settings the server found at run time as ordinary rows.
        for (Stage stage : com.aetherianartificer.switchboard.core.Expand.all(Registrations.freeze(), open.found())) known.put(stage.id(), stage);
        List<Stage> ordered = new ArrayList<>();
        for (String id : open.order()) {
            Stage stage = known.get(id);
            if (stage != null) ordered.add(stage);
        }
        List<Flow.Step> steps = Flow.of(ordered, open.only());
        if (steps.isEmpty()) return;
        SettingRegistry reg = SettingRegistry.build(ordered).registry();
        Draft draft = new Draft(reg, open.world(), open.pack(), open.locked());
        // A choice the server could not list (a dedicated server has no resource packs) is listed here instead.
        Map<String, List<com.aetherianartificer.switchboard.api.v1.Choices.Option>> choices = new java.util.LinkedHashMap<>(open.choices());
        for (var key : reg.all()) {
            if (choices.containsKey(key.id()) || !(key.type() instanceof com.aetherianartificer.switchboard.api.v1.SettingType.DynamicChoice dynamic)) continue;
            try {
                var found = dynamic.source().options();
                if (found != null && !found.isEmpty()) choices.put(key.id(), List.copyOf(found));
            } catch (RuntimeException | LinkageError e) {
                // Left to any id, as before.
            }
        }
        draft.setFoundChoices(choices);
        Session session = new Session(steps, draft, open.firstRun(), open.openAt());
        if (open.firstRun()) {
            // Wait for the world to be on screen, and for any other first-join screen to close.
            pending = session;
            tick();
        } else {
            Minecraft.getInstance().setScreen(new WizardScreen(session));
        }
    }

    public static void tick() {
        DemoShots.clientTick();
        if (pending == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            if (mc.getConnection() == null) pending = null;
            return;
        }
        // Wait for any other first-join screen to close, unless a mod lets the wizard go on top of it.
        if (mc.screen != null && !Hooks.mayOpenOver(mc.screen)) return;
        Session session = pending;
        pending = null;
        mc.setScreen(new WizardScreen(session).returnTo(mc.screen));
    }

    public static void loggedOut() {
        pending = null;
        if (Minecraft.getInstance().getSingleplayerServer() == null) ValueStore.clear();
    }
}
