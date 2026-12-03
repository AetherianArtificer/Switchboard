package com.aetherianartificer.switchboard.client;

//? if neoforge {
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
//?} else {
/*import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
*///?}

/** Client-only setup, loaded only on a client. */
public final class SwitchboardClient {
    private SwitchboardClient() {}

    public static void init() {
        ClientHandlers.init();
        //? if neoforge {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientTickEvent.Post e) -> ClientHandlers.tick());
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ClientHandlers.loggedOut());
        //?} else {
        /*var bus = MinecraftForge.EVENT_BUS;
        bus.addListener((TickEvent.ClientTickEvent e) -> {
            if (e.phase == TickEvent.Phase.END) ClientHandlers.tick();
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> ClientHandlers.loggedOut());
        *///?}
    }
}
