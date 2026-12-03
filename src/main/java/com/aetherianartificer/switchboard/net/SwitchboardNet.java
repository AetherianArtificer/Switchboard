package com.aetherianartificer.switchboard.net;

import com.aetherianartificer.switchboard.api.v1.Switchboard;
import com.aetherianartificer.switchboard.server.SwitchboardServer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
//? if neoforge {
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
//?} else {
/*import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.Optional;
*///?}

/**
 * Switchboard's packets, on either loader. Client handlers go through {@code ClientHandlers}, named only
 * inside the lambdas, so a dedicated server never loads client classes.
 */
public final class SwitchboardNet {
    private SwitchboardNet() {}

    private static final String VERSION = "1";

    public static ResourceLocation id(String path) {
        //? if neoforge {
        return ResourceLocation.fromNamespaceAndPath(Switchboard.MOD_ID, path);
        //?} else {
        /*return new ResourceLocation(Switchboard.MOD_ID, path);
        *///?}
    }

    //? if neoforge {
    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent event) -> {
            PayloadRegistrar registrar = event.registrar(VERSION).optional();
            registrar.playToClient(SyncS2C.TYPE, SyncS2C.STREAM_CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> com.aetherianartificer.switchboard.client.ClientHandlers.onSync(p.json())));
            registrar.playToClient(OpenS2C.TYPE, OpenS2C.STREAM_CODEC,
                    (p, ctx) -> ctx.enqueueWork(() -> com.aetherianartificer.switchboard.client.ClientHandlers.onOpen(p.json())));
            registrar.playToServer(SaveC2S.TYPE, SaveC2S.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) SwitchboardServer.handleSave(player, p.json());
            }));
            registrar.playToServer(RequestC2S.TYPE, RequestC2S.STREAM_CODEC, (p, ctx) -> ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer player) SwitchboardServer.handleRequest(player, p.json());
            }));
        });
    }

    public static void send(ServerPlayer player, net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
        // A client without Switchboard can still join; it just never hears from it.
        if (player.connection.hasChannel(payload.type())) PacketDistributor.sendToPlayer(player, payload);
    }

    public static void toServer(net.minecraft.network.protocol.common.custom.CustomPacketPayload payload) {
        PacketDistributor.sendToServer(payload);
    }
    //?} else {
    /*// A client or server without Switchboard can still connect; it just never hears from it.
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(id("main"), () -> VERSION,
            v -> VERSION.equals(v) || NetworkRegistry.ABSENT.version().equals(v) || NetworkRegistry.ACCEPTVANILLA.equals(v),
            v -> VERSION.equals(v) || NetworkRegistry.ABSENT.version().equals(v) || NetworkRegistry.ACCEPTVANILLA.equals(v));

    public static void register() {
        CHANNEL.registerMessage(0, SyncS2C.class, SyncS2C::write, SyncS2C::read, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> com.aetherianartificer.switchboard.client.ClientHandlers.onSync(msg.json()));
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(1, OpenS2C.class, OpenS2C::write, OpenS2C::read, (msg, ctx) -> {
            ctx.get().enqueueWork(() -> com.aetherianartificer.switchboard.client.ClientHandlers.onOpen(msg.json()));
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(2, SaveC2S.class, SaveC2S::write, SaveC2S::read, (msg, ctx) -> {
            ServerPlayer sender = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (sender != null) SwitchboardServer.handleSave(sender, msg.json());
            });
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(3, RequestC2S.class, RequestC2S::write, RequestC2S::read, (msg, ctx) -> {
            ServerPlayer sender = ctx.get().getSender();
            ctx.get().enqueueWork(() -> {
                if (sender != null) SwitchboardServer.handleRequest(sender, msg.json());
            });
            ctx.get().setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
    }

    public static void send(ServerPlayer player, Object payload) {
        if (CHANNEL.isRemotePresent(player.connection.connection)) {
            CHANNEL.sendTo(payload, player.connection.connection, NetworkDirection.PLAY_TO_CLIENT);
        }
    }

    public static void toServer(Object payload) {
        CHANNEL.sendToServer(payload);
    }
    *///?}
}
