package com.aetherianartificer.switchboard.net;

import com.aetherianartificer.switchboard.core.Wire;
import net.minecraft.network.FriendlyByteBuf;
//? if neoforge {
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
//?}

/** Client to server: save the wizard (see Wire.Save). */
//? if neoforge {
public record SaveC2S(String json) implements CustomPacketPayload {
//?} else {
/*public record SaveC2S(String json) {
*///?}

    public void write(FriendlyByteBuf buf) {
        buf.writeUtf(json, Wire.MAX_LENGTH);
    }

    public static SaveC2S read(FriendlyByteBuf buf) {
        return new SaveC2S(buf.readUtf(Wire.MAX_LENGTH));
    }

    //? if neoforge {
    public static final Type<SaveC2S> TYPE = new Type<>(SwitchboardNet.id("save"));
    public static final StreamCodec<FriendlyByteBuf, SaveC2S> STREAM_CODEC = StreamCodec.of((buf, payload) -> payload.write(buf), SaveC2S::read);

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
    //?}
}
