package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Notifies nearby clients that a player sprinkled fish food into an aquarium,
 * triggering surface particles and a 4-6s fish flocking response.
 */
public record S2CAquariumFeedPayload(
        BlockPos controllerPos,
        double feedX,
        double feedY,
        double feedZ,
        long feedGameTime,
        boolean lavaHabitat
) implements CustomPacketPayload {
    public static final Type<S2CAquariumFeedPayload> TYPE =
            new Type<>(ForTheFishKing.id("aquarium_feed"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2CAquariumFeedPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeBlockPos(payload.controllerPos);
                buf.writeDouble(payload.feedX);
                buf.writeDouble(payload.feedY);
                buf.writeDouble(payload.feedZ);
                buf.writeVarLong(payload.feedGameTime);
                buf.writeBoolean(payload.lavaHabitat);
            },
            buf -> new S2CAquariumFeedPayload(
                    buf.readBlockPos(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readVarLong(),
                    buf.readBoolean()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
