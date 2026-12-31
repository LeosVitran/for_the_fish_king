package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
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
) implements CustomPacketPayload {
    public static final Type<C2SAquariumInteractPayload> TYPE =
            new Type<>(ForTheFishKing.id("aquarium_interact"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2SAquariumInteractPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeBlockPos(payload.controllerPos);
                buf.writeBlockPos(payload.clickedPos);
                buf.writeEnum(payload.hand);
                buf.writeOptional(payload.aimedEntryId, (b, id) -> b.writeUUID(id));
            },
            buf -> new C2SAquariumInteractPayload(
                    buf.readBlockPos(),
                    buf.readBlockPos(),
                    buf.readEnum(InteractionHand.class),
                    buf.readOptional(b -> b.readUUID())
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
