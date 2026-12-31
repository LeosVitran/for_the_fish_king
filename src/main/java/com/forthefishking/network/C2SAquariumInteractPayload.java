package com.forthefishking.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.InteractionHand;

import java.util.Optional;
import java.util.UUID;

/**
 * Optional crosshair target for the following vanilla use-on packet with an empty bag.
 * This packet alone must never perform an extraction.
 */
public record C2SAquariumInteractPayload(
        BlockPos controllerPos,
        BlockPos clickedPos,
        InteractionHand hand,
        Optional<UUID> aimedEntryId
) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeBlockPos(controllerPos);
        buf.writeBlockPos(clickedPos);
        buf.writeEnum(hand);
        buf.writeOptional(aimedEntryId, FriendlyByteBuf::writeUUID);
    }

    public static C2SAquariumInteractPayload decode(FriendlyByteBuf buf) {
        return new C2SAquariumInteractPayload(buf.readBlockPos(),
                buf.readBlockPos(),
                buf.readEnum(InteractionHand.class),
                buf.readOptional(FriendlyByteBuf::readUUID));
    }
}
