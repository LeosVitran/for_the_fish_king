package com.forthefishking.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/**
 * Sent from {@code AquariumScreen} to extract a specific fish into an empty live fish bag.
 */
public record C2SAquariumExtractFishPayload(
        int containerId,
        BlockPos controllerPos,
        UUID entryId
) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(containerId);
        buf.writeBlockPos(controllerPos);
        buf.writeUUID(entryId);
    }

    public static C2SAquariumExtractFishPayload decode(FriendlyByteBuf buf) {
        return new C2SAquariumExtractFishPayload(buf.readVarInt(),
                buf.readBlockPos(),
                buf.readUUID());
    }
}
