package com.forthefishking.fishing;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;

import java.util.function.IntFunction;

public enum CatchDecision {
    KEEP_SPECIMEN,
    FILLET,
    KEEP_LIVE;

    private static final IntFunction<CatchDecision> BY_ID =
            ByIdMap.continuous(CatchDecision::ordinal, values(), ByIdMap.OutOfBoundsStrategy.CLAMP);

    public static final StreamCodec<ByteBuf, CatchDecision> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, CatchDecision::ordinal);
}
