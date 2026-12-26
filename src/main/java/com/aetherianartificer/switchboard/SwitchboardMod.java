package com.aetherianartificer.switchboard;

import com.aetherianartificer.switchboard.api.v1.Switchboard;
import com.aetherianartificer.switchboard.core.Log;
import com.aetherianartificer.switchboard.dev.DemoStages;
import com.aetherianartificer.switchboard.net.SwitchboardNet;
import com.aetherianartificer.switchboard.server.SwitchboardCommand;
import com.aetherianartificer.switchboard.server.SwitchboardServer;
import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
//?} else {
/*import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartingEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.loading.FMLEnvironment;
*///?}

/**
 * Switchboard: one world setup wizard shared by every mod that registers a stage. Mods bundle this jar
 * (jar in jar), so the loader keeps a single, newest copy and there is only ever one wizard.
 */
@Mod(Switchboard.MOD_ID)
public final class SwitchboardMod {
    public static final Logger LOGGER = LogUtils.getLogger();

    //? if neoforge {
    public SwitchboardMod(IEventBus modBus, ModContainer container) {
        Log.setSink((message, error) -> LOGGER.warn("[Switchboard] {}", message, error));
        SwitchboardNet.register(modBus);
        com.aetherianartificer.switchboard.core.Hooks.setModLoaded(id -> net.neoforged.fml.ModList.get().isLoaded(id));
        if (FMLEnvironment.dist.isClient()) com.aetherianartificer.switchboard.client.SwitchboardClient.init();
        if (Boolean.getBoolean(DemoStages.PROPERTY)) DemoStages.register();
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((RegisterCommandsEvent e) -> SwitchboardCommand.register(e.getDispatcher()));
        bus.addListener((ServerStartingEvent e) -> SwitchboardServer.onServerStarting(e.getServer()));
        bus.addListener((ServerStoppingEvent e) -> SwitchboardServer.onServerStopping());
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) SwitchboardServer.onLogin(player);
        });
        // After /reload (no player): settings found from datapacks may have changed.
        bus.addListener((net.neoforged.neoforge.event.OnDatapackSyncEvent e) -> {
            if (e.getPlayer() == null) SwitchboardServer.datapacksReloaded(e.getPlayerList().getServer());
        });
    }
    //?} else {
    /*public SwitchboardMod() {
        Log.setSink((message, error) -> LOGGER.warn("[Switchboard] {}", message, error));
        SwitchboardNet.register();
        com.aetherianartificer.switchboard.core.Hooks.setModLoaded(id -> net.minecraftforge.fml.ModList.get().isLoaded(id));
        if (FMLEnvironment.dist.isClient()) com.aetherianartificer.switchboard.client.SwitchboardClient.init();
        if (Boolean.getBoolean(DemoStages.PROPERTY)) DemoStages.register();
        var bus = MinecraftForge.EVENT_BUS;
        bus.addListener((RegisterCommandsEvent e) -> SwitchboardCommand.register(e.getDispatcher()));
        bus.addListener((ServerStartingEvent e) -> SwitchboardServer.onServerStarting(e.getServer()));
        bus.addListener((ServerStoppingEvent e) -> SwitchboardServer.onServerStopping());
        bus.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) SwitchboardServer.onLogin(player);
        });
        bus.addListener((net.minecraftforge.event.OnDatapackSyncEvent e) -> {
            if (e.getPlayer() == null) SwitchboardServer.datapacksReloaded(e.getPlayerList().getServer());
        });
    }
    *///?}
}
