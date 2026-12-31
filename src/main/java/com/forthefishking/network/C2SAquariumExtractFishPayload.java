package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/**
 * Sent from {@code AquariumScreen} to extract a specific fish into an empty live fish bag.
 */
public record C2SAquariumExtractFishPayload(
        int containerId,
        BlockPos controllerPos,
        UUID entryId
) implements CustomPacketPayload {
    public static final Type<C2SAquariumExtractFishPayload> TYPE =
            new Type<>(ForTheFishKing.id("aquarium_extract_fish"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2SAquariumExtractFishPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.containerId);
                buf.writeBlockPos(payload.controllerPos);
                buf.writeUUID(payload.entryId);
            },
            buf -> new C2SAquariumExtractFishPayload(
                    buf.readVarInt(),
                    buf.readBlockPos(),
                    buf.readUUID()
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
