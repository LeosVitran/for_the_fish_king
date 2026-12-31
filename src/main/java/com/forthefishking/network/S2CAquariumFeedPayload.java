package com.forthefishking.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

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
) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(controllerPos);
        buf.writeDouble(feedX);
        buf.writeDouble(feedY);
        buf.writeDouble(feedZ);
        buf.writeVarLong(feedGameTime);
        buf.writeBoolean(lavaHabitat);
    }

    public static S2CAquariumFeedPayload decode(FriendlyByteBuf buf) {
        return new S2CAquariumFeedPayload(buf.readBlockPos(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readDouble(),
                buf.readVarLong(),
                buf.readBoolean());
    }
}
