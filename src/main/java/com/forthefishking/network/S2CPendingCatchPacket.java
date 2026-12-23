package com.forthefishking.network;

import com.forthefishking.core.SpecimenData;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

public record S2CPendingCatchPacket(UUID catchId, SpecimenData specimenData, int timeoutTicks) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(catchId);
        specimenData.toNetwork(buf);
        buf.writeVarInt(timeoutTicks);
    }

    public static S2CPendingCatchPacket decode(FriendlyByteBuf buf) {
        return new S2CPendingCatchPacket(
                buf.readUUID(),
                SpecimenData.fromNetwork(buf),
                buf.readVarInt()
        );
    }
}
