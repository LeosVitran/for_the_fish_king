package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.FishTier;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Notifies the fishing player's client that a Large/Giant/Fish King just bit their line.
 */
public record S2CBiteHintPayload(
        int hookEntityId,
        FishTier tier
) implements CustomPacketPayload {

    public static final Type<S2CBiteHintPayload> TYPE =
            new Type<>(ForTheFishKing.id("bite_hint"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2CBiteHintPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.hookEntityId);
                FishTier.STREAM_CODEC.encode(buf, payload.tier);
            },
            buf -> new S2CBiteHintPayload(
                    buf.readVarInt(),
                    FishTier.STREAM_CODEC.decode(buf)
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
