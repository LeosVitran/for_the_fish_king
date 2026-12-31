package com.forthefishking.fishing.reeling;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

import java.util.function.IntFunction;

/**
 * Behavioral phase of a hooked fish during the 3D line-tension reeling fight.
 */
public enum FishBehaviorState {
    /** Calm / yielding phase: safe white-line window to reel fast. */
    RESTING,
    /** Lateral swimming pull: yellow-line phase rewarding counter-pulling and feathering reel. */
    PULLING,
    /** Violent sprint / headshake burst: red-line danger phase requiring slack release. */
    THRASHING,
    /** Stamina depleted: fish is exhausted and yields smoothly to the shore. */
    EXHAUSTED;

    private static final IntFunction<FishBehaviorState> BY_ID =
            ByIdMap.continuous(FishBehaviorState::ordinal, values(), ByIdMap.OutOfBoundsStrategy.CLAMP);

    public static final StreamCodec<ByteBuf, FishBehaviorState> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, FishBehaviorState::ordinal);
}
