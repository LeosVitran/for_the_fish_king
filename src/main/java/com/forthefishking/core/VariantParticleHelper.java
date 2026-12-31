package com.forthefishking.core;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import com.mojang.math.Vector3f;

/**
 * Shared, lightweight client-side particle helper for colorful, rare-morph, and fantasy fish variants.
 * Keeps particle counts intentionally subtle so fish silhouettes stay 100% clear across wall mounts,
 * aquariums, and first-/third-person handheld showcasing.
 */
public final class VariantParticleHelper {

    private VariantParticleHelper() {}

    /**
     * Tick interval between subtle ambient particles on wall mounts and swimming aquarium fish.
     */
    public static int ambientIntervalTicks(FishVariant variant) {
        if (variant == null || !variant.hasAmbientParticles()) {
            return Integer.MAX_VALUE;
        }
        return switch (variant.category()) {
            case FANTASY -> 18;
            case REALISTIC -> 28;
            case COMMON_COLOR -> 46;
            default -> Integer.MAX_VALUE;
        };
    }

    /**
     * Tick interval between subtle particles around a player holding or right-click showcasing a specimen.
     */
    public static int handheldIntervalTicks(FishVariant variant, boolean showcasing) {
        if (variant == null || !variant.hasAmbientParticles()) {
            return Integer.MAX_VALUE;
        }
        return switch (variant.category()) {
            case FANTASY -> showcasing ? 9 : 18;
            case REALISTIC -> showcasing ? 14 : 26;
            case COMMON_COLOR -> showcasing ? 20 : 38;
            default -> Integer.MAX_VALUE;
        };
    }

    /**
     * Spawns a single subtle variant-themed sparkle or tinted mote at {@code (x, y, z)}.
     */
    public static void spawnSubtleVariantParticle(Level level, FishVariant variant, double x, double y, double z) {
        if (level == null || !level.isClientSide || variant == null || !variant.hasAmbientParticles()) {
            return;
        }

        switch (variant) {
            case STARLIGHT -> {
                if (level.random.nextFloat() < 0.45f) {
                    level.addParticle(ParticleTypes.END_ROD, x, y, z, 0.0, 0.010, 0.0);
                } else {
                    float hue = ((level.getGameTime() * 0.018f) + level.random.nextFloat() * 0.25f) % 1.0f;
                    level.addParticle(new DustParticleOptions(hsvToVector3f(hue, 0.55f, 1.0f), 0.62f),
                            x, y, z, 0.0, 0.008, 0.0);
                }
            }
            case ABYSSAL -> {
                if (level.random.nextFloat() < 0.55f) {
                    level.addParticle(ParticleTypes.REVERSE_PORTAL, x, y, z, 0.0, 0.006, 0.0);
                } else {
                    level.addParticle(new DustParticleOptions(rgbToVector3f(0x9A5CFF), 0.65f),
                            x, y, z, 0.0, 0.007, 0.0);
                }
            }
            case CELESTIAL -> {
                float r = level.random.nextFloat();
                if (r < 0.40f) {
                    level.addParticle(ParticleTypes.END_ROD, x, y, z, 0.0, 0.012, 0.0);
                } else if (r < 0.72f) {
                    level.addParticle(ParticleTypes.WAX_ON, x, y, z, 0.0, 0.010, 0.0);
                } else {
                    level.addParticle(new DustParticleOptions(rgbToVector3f(0xFFF099), 0.65f),
                            x, y, z, 0.0, 0.009, 0.0);
                }
            }
            case GOLDEN -> {
                if (level.random.nextFloat() < 0.35f) {
                    level.addParticle(ParticleTypes.WAX_ON, x, y, z, 0.0, 0.009, 0.0);
                } else {
                    level.addParticle(new DustParticleOptions(rgbToVector3f(0xFFD24C), 0.60f),
                            x, y, z, 0.0, 0.008, 0.0);
                }
            }
            case ALBINO -> {
                if (level.random.nextFloat() < 0.30f) {
                    level.addParticle(ParticleTypes.GLOW, x, y, z, 0.0, 0.008, 0.0);
                } else {
                    level.addParticle(new DustParticleOptions(rgbToVector3f(0xFFF0F4), 0.56f),
                            x, y, z, 0.0, 0.007, 0.0);
                }
            }
            case MELANISTIC -> level.addParticle(
                    new DustParticleOptions(rgbToVector3f(0x30364A), 0.62f),
                    x, y, z, 0.0, 0.006, 0.0
            );
            case CRIMSON -> level.addParticle(
                    new DustParticleOptions(rgbToVector3f(0xEB4D4B), 0.60f),
                    x, y, z, 0.0, 0.008, 0.0
            );
            default -> {
                // Everyday colorful variants (Silver, Azure, Verdant, Amber, Coral, Indigo, Bronze):
                // single tiny tinted shimmer mote
                level.addParticle(
                        new DustParticleOptions(rgbToVector3f(variant.colorRgb()), 0.50f),
                        x, y, z, 0.0, 0.007, 0.0
                );
            }
        }
    }

    private static Vector3f rgbToVector3f(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255.0f;
        float g = ((rgb >> 8) & 0xFF) / 255.0f;
        float b = (rgb & 0xFF) / 255.0f;
        return new Vector3f(r, g, b);
    }

    private static Vector3f hsvToVector3f(float hue, float sat, float val) {
        int rgb = Mth.hsvToRgb(Mth.positiveModulo(hue, 1.0f), sat, val);
        return rgbToVector3f(rgb);
    }
}
