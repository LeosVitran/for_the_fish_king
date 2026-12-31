package com.forthefishking.fishing.reeling;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

import java.util.function.IntFunction;

/**
 * Terminal outcome of a 3D line-tension reeling session.
 */
public enum ReelingOutcome {
    /** Fish was successfully reeled in and landed. */
    CAUGHT,
    /** Line overstressed in the red zone and snapped (damages rod 2-3, keeps bait). */
    SNAPPED,
    /** Fish ran beyond the maximum line distance and threw the hook. */
    ESCAPED,
    /** Session cancelled (hotbar switch, death, logout, dimension change, or player abort). */
    CANCELLED;

    private static final IntFunction<ReelingOutcome> BY_ID =
            ByIdMap.continuous(ReelingOutcome::ordinal, values(), ByIdMap.OutOfBoundsStrategy.CLAMP);

    public static final StreamCodec<ByteBuf, ReelingOutcome> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, ReelingOutcome::ordinal);
}
