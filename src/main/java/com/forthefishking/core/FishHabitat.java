package com.forthefishking.core;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

import java.util.function.IntFunction;

/**
 * Ecological fluid habitat supported by v1.1 aquariums.
 */
public enum FishHabitat implements StringRepresentable {
    WATER("water", ChatFormatting.AQUA, 0xFF39B7E5),
    LAVA("lava", ChatFormatting.GOLD, 0xFFFF7A26);

    public static final Codec<FishHabitat> CODEC = StringRepresentable.fromEnum(FishHabitat::values);
    private static final IntFunction<FishHabitat> BY_ID =
            ByIdMap.continuous(FishHabitat::ordinal, values(), ByIdMap.OutOfBoundsStrategy.CLAMP);
    public static final StreamCodec<ByteBuf, FishHabitat> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, FishHabitat::ordinal);

    private final String serializedName;
    private final ChatFormatting chatFormatting;
    private final int accentRgb;

    FishHabitat(String serializedName, ChatFormatting chatFormatting, int accentRgb) {
        this.serializedName = serializedName;
        this.chatFormatting = chatFormatting;
        this.accentRgb = accentRgb;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public ChatFormatting chatFormatting() {
        return chatFormatting;
    }

    public int accentRgb() {
        return accentRgb;
    }

    public String translationKey() {
        return "habitat.forthefishking." + serializedName;
    }

    public MutableComponent displayName() {
        return Component.translatable(translationKey()).withStyle(chatFormatting);
    }

    public static FishHabitat byName(String name) {
        if ("lava".equalsIgnoreCase(name)) {
            return LAVA;
        }
        return WATER;
    }

    /**
     * Automatically infers default habitat from a fish item's namespace when not explicitly declared in FishSpec JSON.
     * Ensures Nether Depths Upgrade lava fish work out-of-the-box without editing existing 150+ spec files.
     */
    public static FishHabitat defaultForItem(ResourceLocation itemId) {
        if (itemId != null && "netherdepthsupgrade".equals(itemId.getNamespace())) {
            return LAVA;
        }
        return WATER;
    }
}
