package com.forthefishking.core;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.StringRepresentable;

/**
 * Tracks whether a live fish was caught in the wild or bred in captivity (reserved for v1.2 breeding).
 */
public enum FishOrigin implements StringRepresentable {
    WILD("wild", ChatFormatting.GREEN),
    BRED("bred", ChatFormatting.LIGHT_PURPLE);

    public static final Codec<FishOrigin> CODEC = StringRepresentable.fromEnum(FishOrigin::values);

    private final String serializedName;
    private final ChatFormatting chatFormatting;

    FishOrigin(String serializedName, ChatFormatting chatFormatting) {
        this.serializedName = serializedName;
        this.chatFormatting = chatFormatting;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public String translationKey() {
        return "origin.forthefishking." + serializedName;
    }

    public MutableComponent displayName() {
        return Component.translatable(translationKey()).withStyle(chatFormatting);
    }
}
