package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.FishTier;
import com.forthefishking.fishing.reeling.ReelingOutcome;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server -> Client terminal reeling outcome notification (for snap / escape / catch feedback banners).
 */
public record S2CReelingOutcomePayload(
        ReelingOutcome outcome,
        FishTier tier
) implements CustomPacketPayload {
    public static final Type<S2CReelingOutcomePayload> TYPE =
            new Type<>(ForTheFishKing.id("reeling_outcome"));

    public static final StreamCodec<ByteBuf, S2CReelingOutcomePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ReelingOutcome.STREAM_CODEC, S2CReelingOutcomePayload::outcome,
                    FishTier.STREAM_CODEC, S2CReelingOutcomePayload::tier,
                    S2CReelingOutcomePayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
