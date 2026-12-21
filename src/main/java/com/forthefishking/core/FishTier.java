package com.forthefishking.core;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

import java.util.function.IntFunction;

public enum FishTier implements StringRepresentable {
    TINY("tiny", ChatFormatting.AQUA, 0x55FFFF, 0.00, 0.05),
    COMMON("common", ChatFormatting.WHITE, 0xFFFFFF, 0.05, 0.70),
    LARGE("large", ChatFormatting.GREEN, 0x55FF55, 0.70, 0.90),
    GIANT("giant", ChatFormatting.LIGHT_PURPLE, 0xFF55FF, 0.90, 0.98),
    FISH_KING("fish_king", ChatFormatting.GOLD, 0xFFAA00, 0.98, 1.00);

    public static final Codec<FishTier> CODEC = StringRepresentable.fromEnum(FishTier::values);
    private static final IntFunction<FishTier> BY_ID =
            ByIdMap.continuous(FishTier::ordinal, values(), ByIdMap.OutOfBoundsStrategy.CLAMP);
    public static final StreamCodec<ByteBuf, FishTier> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, FishTier::ordinal);

    private final String serializedName;
    private final ChatFormatting chatFormatting;
    private final int colorRgb;
    private final double minPercentile;
    private final double maxPercentile;

    FishTier(String serializedName, ChatFormatting chatFormatting, int colorRgb, double minPercentile, double maxPercentile) {
        this.serializedName = serializedName;
        this.chatFormatting = chatFormatting;
        this.colorRgb = colorRgb;
        this.minPercentile = minPercentile;
        this.maxPercentile = maxPercentile;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public ChatFormatting chatFormatting() {
        return chatFormatting;
    }

    public int colorRgb() {
        return colorRgb;
    }

    public double minPercentile() {
        return minPercentile;
    }

    public double maxPercentile() {
        return maxPercentile;
    }

    public boolean isLargeOrAbove() {
        return this == LARGE || this == GIANT || this == FISH_KING;
    }

    public boolean isFishKing() {
        return this == FISH_KING;
    }

    public String translationKey() {
        return "tier.forthefishking." + serializedName;
    }

    public MutableComponent displayName() {
        return Component.translatable(translationKey()).withStyle(chatFormatting);
    }

    public static FishTier fromPercentile(double percentile) {
        double p = Math.max(0.0, Math.min(1.0, percentile));
        if (p < 0.05) {
            return TINY;
        }
        if (p < 0.70) {
            return COMMON;
        }
        if (p < 0.90) {
            return LARGE;
        }
        if (p < 0.98) {
            return GIANT;
        }
        return FISH_KING;
    }
}
