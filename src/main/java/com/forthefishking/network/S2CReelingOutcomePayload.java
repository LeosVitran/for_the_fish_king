package com.forthefishking.network;

import com.forthefishking.core.FishTier;
import com.forthefishking.fishing.reeling.ReelingOutcome;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Server -> Client terminal reeling outcome notification (for snap / escape / catch feedback banners).
 */
public record S2CReelingOutcomePayload(
        ReelingOutcome outcome,
        FishTier tier
) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeEnum(outcome);
        buf.writeEnum(tier);
    }

    public static S2CReelingOutcomePayload decode(FriendlyByteBuf buf) {
        return new S2CReelingOutcomePayload(buf.readEnum(ReelingOutcome.class),
                buf.readEnum(FishTier.class));
    }
}
