package com.forthefishking.network;

import com.forthefishking.core.FishTier;
import com.forthefishking.fishing.reeling.FishBehaviorState;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Server -> Client authoritative snapshot of an active (or ended) 3D line-tension reeling session.
 */
public record S2CReelingStatePayload(
        int hookEntityId,
        boolean active,
        float tension,
        float staminaRatio,
        float distance,
        float maxDistance,
        float overstressRatio,
        FishBehaviorState behaviorState,
        int lateralSign,
        float counterBonus,
        FishTier tier
) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(hookEntityId);
        buf.writeBoolean(active);
        buf.writeFloat(tension);
        buf.writeFloat(staminaRatio);
        buf.writeFloat(distance);
        buf.writeFloat(maxDistance);
        buf.writeFloat(overstressRatio);
        buf.writeEnum(behaviorState);
        buf.writeVarInt(lateralSign);
        buf.writeFloat(counterBonus);
        buf.writeEnum(tier);
    }

    public static S2CReelingStatePayload decode(FriendlyByteBuf buf) {
        return new S2CReelingStatePayload(buf.readVarInt(),
                buf.readBoolean(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readEnum(FishBehaviorState.class),
                buf.readVarInt(),
                buf.readFloat(),
                buf.readEnum(FishTier.class));
    }
}
