package com.aetherianartificer.switchboard.net;

import com.aetherianartificer.switchboard.core.Wire;
import net.minecraft.network.FriendlyByteBuf;
//? if neoforge {
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/** Server to client: the values in effect, as JSON. */
//? if neoforge {
public record SyncS2C(String json) implements CustomPacketPayload {
//?} else {
/*public record SyncS2C(String json) {
*///?}

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(json, Wire.MAX_LENGTH);
    }

    public static SyncS2C read(FriendlyByteBuf buf) {
        return new SyncS2C(buf.readUtf(Wire.MAX_LENGTH));
    }

    //? if neoforge {
    public static final Type<SyncS2C> TYPE = new Type<>(SwitchboardNet.id("sync"));
    public static final StreamCodec<FriendlyByteBuf, SyncS2C> STREAM_CODEC = StreamCodec.of((buf, payload) -> payload.write(buf), SyncS2C::read);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
    //?}
}
