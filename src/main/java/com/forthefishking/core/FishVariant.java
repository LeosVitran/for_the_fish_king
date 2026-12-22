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

import java.util.Random;
import java.util.function.IntFunction;

/**
 * Universal morph / variant system that works across EVERY vanilla and modded fish species
 * without modifying any mod's loot tables.
 * <p>
 * Combines two tiers of variants:
 * <ul>
 *   <li><b>Realistic morphs (~10% base total)</b>: Albino, Melanistic, Golden (xanthochromic), Plump, Slender.</li>
 *   <li><b>Ultra-rare Fantasy morphs (~0.5% base total)</b>: Starlight, Abyssal, Celestial.</li>
 * </ul>
 */
public enum FishVariant implements StringRepresentable {
    NORMAL(
            "normal", Category.NONE, 0.0,
            1.0f, 1.0f, 1.0f,
            1.0f, 1.0f, 1.0f, 0.0f, false,
            0xFFFFFF, ChatFormatting.WHITE
    ),

    // ---- Realistic Morphs (写实变种：自然色差与体型品相) ----
    PLUMP(
            "plump", Category.REALISTIC, 0.028,
            1.20f, 1.16f, 1.18f,
            1.0f, 1.0f, 1.0f, 0.0f, false,
            0xE6B87A, ChatFormatting.GOLD
    ),
    SLENDER(
            "slender", Category.REALISTIC, 0.024,
            0.90f, 0.86f, 0.86f,
            1.0f, 1.0f, 1.0f, 0.0f, false,
            0x7FD6C2, ChatFormatting.AQUA
    ),
    ALBINO(
            "albino", Category.REALISTIC, 0.018,
            1.00f, 1.00f, 1.00f,
            1.00f, 0.93f, 0.95f, 0.62f, false,
            0xFFF0F4, ChatFormatting.WHITE
    ),
    MELANISTIC(
            "melanistic", Category.REALISTIC, 0.018,
            1.02f, 1.00f, 1.00f,
            0.38f, 0.40f, 0.46f, 0.0f, false,
            0x6E788E, ChatFormatting.DARK_GRAY
    ),
    GOLDEN(
            "golden", Category.REALISTIC, 0.012,
            1.05f, 1.00f, 1.00f,
            1.00f, 0.84f, 0.34f, 0.14f, false,
            0xFFD24C, ChatFormatting.YELLOW
    ),

    // ---- Ultra-Rare Fantasy Morphs (极稀有奇幻异变：全服珍品) ----
    STARLIGHT(
            "starlight", Category.FANTASY, 0.0024,
            1.08f, 1.02f, 1.02f,
            0.78f, 0.90f, 1.00f, 0.24f, true,
            0x9BE7FF, ChatFormatting.AQUA
    ),
    ABYSSAL(
            "abyssal", Category.FANTASY, 0.0018,
            1.12f, 1.04f, 1.04f,
            0.54f, 0.36f, 0.88f, 0.08f, true,
            0xB06CFF, ChatFormatting.DARK_PURPLE
    ),
    CELESTIAL(
            "celestial", Category.FANTASY, 0.0008,
            1.15f, 1.05f, 1.05f,
            1.00f, 0.92f, 0.62f, 0.44f, true,
            0xFFF099, ChatFormatting.GOLD
    );

    public enum Category {
        NONE,
        REALISTIC,
        FANTASY
    }

    public static final Codec<FishVariant> CODEC = StringRepresentable.fromEnum(FishVariant::values);
    private static final IntFunction<FishVariant> BY_ID =
            ByIdMap.continuous(FishVariant::ordinal, values(), ByIdMap.OutOfBoundsStrategy.CLAMP);
    public static final StreamCodec<ByteBuf, FishVariant> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, FishVariant::ordinal);

    private static final FishVariant[] FANTASY_VARIANTS = {STARLIGHT, ABYSSAL, CELESTIAL};
    private static final FishVariant[] REALISTIC_VARIANTS = {PLUMP, SLENDER, ALBINO, MELANISTIC, GOLDEN};

    private final String serializedName;
    private final Category category;
    private final double baseProbability;
    private final float weightMultiplier;
    private final float heightScale;
    private final float thicknessScale;
    private final float tintR;
    private final float tintG;
    private final float tintB;
    private final float whiteOverlay;
    private final boolean emissiveBoost;
    private final int colorRgb;
    private final ChatFormatting chatFormatting;

    FishVariant(
            String serializedName,
            Category category,
            double baseProbability,
            float weightMultiplier,
            float heightScale,
            float thicknessScale,
            float tintR,
            float tintG,
            float tintB,
            float whiteOverlay,
            boolean emissiveBoost,
            int colorRgb,
            ChatFormatting chatFormatting
    ) {
        this.serializedName = serializedName;
        this.category = category;
        this.baseProbability = baseProbability;
        this.weightMultiplier = weightMultiplier;
        this.heightScale = heightScale;
        this.thicknessScale = thicknessScale;
        this.tintR = tintR;
        this.tintG = tintG;
        this.tintB = tintB;
        this.whiteOverlay = whiteOverlay;
        this.emissiveBoost = emissiveBoost;
        this.colorRgb = colorRgb;
        this.chatFormatting = chatFormatting;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public Category category() {
        return category;
    }

    public boolean isVariant() {
        return category != Category.NONE;
    }

    public boolean isRealistic() {
        return category == Category.REALISTIC;
    }

    public boolean isFantasy() {
        return category == Category.FANTASY;
    }

    public double baseProbability() {
        return baseProbability;
    }

    public float weightMultiplier() {
        return weightMultiplier;
    }

    public float heightScale() {
        return heightScale;
    }

    public float thicknessScale() {
        return thicknessScale;
    }

    public float tintR() {
        return tintR;
    }

    public float tintG() {
        return tintG;
    }

    public float tintB() {
        return tintB;
    }

    public float whiteOverlay() {
        return whiteOverlay;
    }

    public boolean emissiveBoost() {
        return emissiveBoost;
    }

    public boolean hasVisualTint() {
        return tintR < 0.999f || tintG < 0.999f || tintB < 0.999f || whiteOverlay > 0.001f || emissiveBoost;
    }

    public boolean hasAmbientParticles() {
        return isFantasy() || this == GOLDEN || this == ALBINO;
    }

    public int colorRgb() {
        return colorRgb;
    }

    public ChatFormatting chatFormatting() {
        return chatFormatting;
    }

    public String translationKey() {
        return "variant.forthefishking." + serializedName;
    }

    public MutableComponent displayName() {
        MutableComponent base = Component.translatable(translationKey());
        if (isFantasy()) {
            return Component.literal("✦ ").append(base).withStyle(chatFormatting, ChatFormatting.BOLD);
        }
        return base.withStyle(chatFormatting);
    }

    public MutableComponent shortBadge() {
        if (!isVariant()) {
            return Component.empty();
        }
        return displayName();
    }

    public static FishVariant byName(String name) {
        if (name == null) {
            return NORMAL;
        }
        for (FishVariant v : values()) {
            if (v.serializedName.equals(name)) {
                return v;
            }
        }
        return NORMAL;
    }

    /**
     * Rolls a fish variant using bounded luck scaling:
     * <ul>
     *   <li>Base fantasy chance: 0.50% (1 in 200), rising gently up to ~1.06% at high luck.</li>
     *   <li>Base realistic chance: 10.0%, rising gently up to ~16.4% at high luck.</li>
     *   <li>Otherwise {@link #NORMAL} (~89.5% base).</li>
     * </ul>
     */
    public static FishVariant roll(Random random, double totalLuck) {
        double clampedLuck = Math.max(0.0, Math.min(8.0, totalLuck));
        double fantasyMultiplier = 1.0 + 0.14 * clampedLuck;
        double realisticMultiplier = 1.0 + 0.08 * clampedLuck;

        double roll = random.nextDouble();
        double cumulative = 0.0;

        for (FishVariant v : FANTASY_VARIANTS) {
            cumulative += v.baseProbability * fantasyMultiplier;
            if (roll < cumulative) {
                return v;
            }
        }

        for (FishVariant v : REALISTIC_VARIANTS) {
            cumulative += v.baseProbability * realisticMultiplier;
            if (roll < cumulative) {
                return v;
            }
        }

        return NORMAL;
    }
}
