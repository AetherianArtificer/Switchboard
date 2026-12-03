package com.aetherianartificer.switchboard.net;

import com.aetherianartificer.switchboard.core.Wire;
import net.minecraft.network.FriendlyByteBuf;
//? if neoforge {
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/** Server to client: open the wizard (see Wire.Open). */
//? if neoforge {
public record OpenS2C(String json) implements CustomPacketPayload {
//?} else {
/*public record OpenS2C(String json) {
*///?}

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(json, Wire.MAX_LENGTH);
    }

    public static OpenS2C read(FriendlyByteBuf buf) {
        return new OpenS2C(buf.readUtf(Wire.MAX_LENGTH));
    }

    //? if neoforge {
    public static final Type<OpenS2C> TYPE = new Type<>(SwitchboardNet.id("open"));
    public static final StreamCodec<FriendlyByteBuf, OpenS2C> STREAM_CODEC = StreamCodec.of((buf, payload) -> payload.write(buf), OpenS2C::read);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
    //?}
}
