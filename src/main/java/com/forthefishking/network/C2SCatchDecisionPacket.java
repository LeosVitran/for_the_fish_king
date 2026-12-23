package com.forthefishking.network;

import com.forthefishking.fishing.CatchDecision;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

public record C2SCatchDecisionPacket(UUID catchId, CatchDecision decision) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(catchId);
        decision.toNetwork(buf);
    }

    public static C2SCatchDecisionPacket decode(FriendlyByteBuf buf) {
        return new C2SCatchDecisionPacket(buf.readUUID(), CatchDecision.fromNetwork(buf));
    }
}
