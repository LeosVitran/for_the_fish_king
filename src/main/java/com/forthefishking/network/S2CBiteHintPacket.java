package com.forthefishking.network;

import com.forthefishking.core.FishTier;
import net.minecraft.network.FriendlyByteBuf;

public record S2CBiteHintPacket(int hookEntityId, FishTier tier) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(hookEntityId);
        tier.toNetwork(buf);
    }

    public static S2CBiteHintPacket decode(FriendlyByteBuf buf) {
        return new S2CBiteHintPacket(buf.readVarInt(), FishTier.fromNetwork(buf));
    }
}
