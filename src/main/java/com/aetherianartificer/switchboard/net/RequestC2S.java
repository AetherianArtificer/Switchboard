package com.aetherianartificer.switchboard.net;

import com.aetherianartificer.switchboard.core.Wire;
import net.minecraft.network.FriendlyByteBuf;
//? if neoforge {
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/** Client to server: an operator asks to open the wizard at a stage (empty for the first). */
//? if neoforge {
public record RequestC2S(String json) implements CustomPacketPayload {
//?} else {
/*public record RequestC2S(String json) {
*///?}

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(json, Wire.MAX_LENGTH);
    }

    public static RequestC2S read(FriendlyByteBuf buf) {
        return new RequestC2S(buf.readUtf(Wire.MAX_LENGTH));
    }

    //? if neoforge {
    public static final Type<RequestC2S> TYPE = new Type<>(SwitchboardNet.id("request"));
    public static final StreamCodec<FriendlyByteBuf, RequestC2S> STREAM_CODEC = StreamCodec.of((buf, payload) -> payload.write(buf), RequestC2S::read);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
    //?}
}
