package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.core.FishTier;
import com.forthefishking.fishing.reeling.FishBehaviorState;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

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
) implements CustomPacketPayload {
    public static final Type<S2CReelingStatePayload> TYPE =
            new Type<>(ForTheFishKing.id("reeling_state"));

    public static final StreamCodec<ByteBuf, S2CReelingStatePayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public S2CReelingStatePayload decode(ByteBuf buf) {
            int hookEntityId = ByteBufCodecs.VAR_INT.decode(buf);
            boolean active = ByteBufCodecs.BOOL.decode(buf);
            float tension = ByteBufCodecs.FLOAT.decode(buf);
            float staminaRatio = ByteBufCodecs.FLOAT.decode(buf);
            float distance = ByteBufCodecs.FLOAT.decode(buf);
            float maxDistance = ByteBufCodecs.FLOAT.decode(buf);
            float overstressRatio = ByteBufCodecs.FLOAT.decode(buf);
            FishBehaviorState behaviorState = FishBehaviorState.STREAM_CODEC.decode(buf);
            int lateralSign = ByteBufCodecs.VAR_INT.decode(buf);
            float counterBonus = ByteBufCodecs.FLOAT.decode(buf);
            FishTier tier = FishTier.STREAM_CODEC.decode(buf);
            return new S2CReelingStatePayload(
                    hookEntityId, active, tension, staminaRatio, distance, maxDistance,
                    overstressRatio, behaviorState, lateralSign, counterBonus, tier
            );
        }

        @Override
        public void encode(ByteBuf buf, S2CReelingStatePayload value) {
            ByteBufCodecs.VAR_INT.encode(buf, value.hookEntityId);
            ByteBufCodecs.BOOL.encode(buf, value.active);
            ByteBufCodecs.FLOAT.encode(buf, value.tension);
            ByteBufCodecs.FLOAT.encode(buf, value.staminaRatio);
            ByteBufCodecs.FLOAT.encode(buf, value.distance);
            ByteBufCodecs.FLOAT.encode(buf, value.maxDistance);
            ByteBufCodecs.FLOAT.encode(buf, value.overstressRatio);
            FishBehaviorState.STREAM_CODEC.encode(buf, value.behaviorState);
            ByteBufCodecs.VAR_INT.encode(buf, value.lateralSign);
            ByteBufCodecs.FLOAT.encode(buf, value.counterBonus);
            FishTier.STREAM_CODEC.encode(buf, value.tier);
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
