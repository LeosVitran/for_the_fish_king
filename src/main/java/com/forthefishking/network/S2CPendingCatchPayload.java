package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.SpecimenData;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/**
 * Sent from server to the catching player when a fish awaits a keep-specimen vs fillet decision.
 */
public record S2CPendingCatchPayload(
        UUID catchId,
        SpecimenData specimenData,
        int timeoutTicks
) implements CustomPacketPayload {

    public static final Type<S2CPendingCatchPayload> TYPE =
            new Type<>(ForTheFishKing.id("pending_catch"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2CPendingCatchPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.catchId);
                SpecimenData.STREAM_CODEC.encode(buf, payload.specimenData);
                buf.writeVarInt(payload.timeoutTicks);
            },
            buf -> new S2CPendingCatchPayload(
                    buf.readUUID(),
                    SpecimenData.STREAM_CODEC.decode(buf),
                    buf.readVarInt()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
