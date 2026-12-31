package com.forthefishking.data;

import com.forthefishking.core.FishHabitat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Rarity;

import java.util.Optional;

/**
 * Datapack-driven specification for any vanilla or modded fish species.
 * Supports a 4-tier 3D trophy rendering pipeline:
 * <ol>
 *   <li>Live 3D Entity rendering (explicit {@code entity_type} or zero-config auto-discovery; supports GeckoLib)</li>
 *   <li>Dedicated or template Blockbench 3D JSON {@code model}</li>
 *   <li>External 3D {@code display_item} model</li>
 *   <li>2D extruded item fallback</li>
 * </ol>
 */
public record FishSpec(
        float minLengthCm,
        float avgLengthCm,
        float maxLengthCm,
        double densityK,
        Optional<ResourceLocation> model,
        float baseModelLengthCm,
        Optional<ResourceLocation> entityType,
        boolean preferEntityRender,
        Optional<ResourceLocation> displayItem,
        float renderScaleMultiplier,
        float yawOffset,
        float pitchOffset,
        float yOffset,
        float zOffset,
        Optional<FishHabitat> habitat,
        float swimYawOffset,
        float swimPitchOffset
) {
    /**
     * Convenience constructor for simple specs without custom entity/display/aquarium offsets.
     */
    public FishSpec(
            float minLengthCm,
            float avgLengthCm,
            float maxLengthCm,
            double densityK,
            Optional<ResourceLocation> model,
            float baseModelLengthCm
    ) {
        this(minLengthCm, avgLengthCm, maxLengthCm, densityK, model, baseModelLengthCm,
                Optional.empty(), true, Optional.empty(), 1.0f, 0.0f, 0.0f, 0.0f, 0.0f,
                Optional.empty(), 0.0f, 0.0f);
    }

    /**
     * Backwards-compatible v1.0 14-arg constructor defaulting aquarium habitat/swim offsets.
     */
    public FishSpec(
            float minLengthCm,
            float avgLengthCm,
            float maxLengthCm,
            double densityK,
            Optional<ResourceLocation> model,
            float baseModelLengthCm,
            Optional<ResourceLocation> entityType,
            boolean preferEntityRender,
            Optional<ResourceLocation> displayItem,
            float renderScaleMultiplier,
            float yawOffset,
            float pitchOffset,
            float yOffset,
            float zOffset
    ) {
        this(minLengthCm, avgLengthCm, maxLengthCm, densityK, model, baseModelLengthCm,
                entityType, preferEntityRender, displayItem, renderScaleMultiplier,
                yawOffset, pitchOffset, yOffset, zOffset,
                Optional.empty(), 0.0f, 0.0f);
    }

    private record AquariumHints(
            Optional<FishHabitat> habitat,
            float swimYawOffset,
            float swimPitchOffset
    ) {
        static final MapCodec<AquariumHints> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                FishHabitat.CODEC.optionalFieldOf("habitat").forGetter(AquariumHints::habitat),
                Codec.FLOAT.optionalFieldOf("swim_yaw_offset", 0.0f).forGetter(AquariumHints::swimYawOffset),
                Codec.FLOAT.optionalFieldOf("swim_pitch_offset", 0.0f).forGetter(AquariumHints::swimPitchOffset)
        ).apply(instance, AquariumHints::new));
    }

    public static final Codec<FishSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.FLOAT.fieldOf("min_length").forGetter(FishSpec::minLengthCm),
            Codec.FLOAT.fieldOf("avg_length").forGetter(FishSpec::avgLengthCm),
            Codec.FLOAT.fieldOf("max_length").forGetter(FishSpec::maxLengthCm),
            Codec.DOUBLE.optionalFieldOf("density_k", 0.011).forGetter(FishSpec::densityK),
            ResourceLocation.CODEC.optionalFieldOf("model").forGetter(FishSpec::model),
            Codec.FLOAT.optionalFieldOf("base_model_length_cm", 50.0f).forGetter(FishSpec::baseModelLengthCm),
            ResourceLocation.CODEC.optionalFieldOf("entity_type").forGetter(FishSpec::entityType),
            Codec.BOOL.optionalFieldOf("prefer_entity_render", true).forGetter(FishSpec::preferEntityRender),
            ResourceLocation.CODEC.optionalFieldOf("display_item").forGetter(FishSpec::displayItem),
            Codec.FLOAT.optionalFieldOf("render_scale_multiplier", 1.0f).forGetter(FishSpec::renderScaleMultiplier),
            Codec.FLOAT.optionalFieldOf("yaw_offset", 0.0f).forGetter(FishSpec::yawOffset),
            Codec.FLOAT.optionalFieldOf("pitch_offset", 0.0f).forGetter(FishSpec::pitchOffset),
            Codec.FLOAT.optionalFieldOf("y_offset", 0.0f).forGetter(FishSpec::yOffset),
            Codec.FLOAT.optionalFieldOf("z_offset", 0.0f).forGetter(FishSpec::zOffset),
            AquariumHints.MAP_CODEC.forGetter(spec -> new AquariumHints(spec.habitat, spec.swimYawOffset, spec.swimPitchOffset))
    ).apply(instance, (minL, avgL, maxL, k, model, baseL, entityType, preferEnt, displayItem, scaleMul, yaw, pitch, yOff, zOff, aq) ->
            new FishSpec(minL, avgL, maxL, k, model, baseL, entityType, preferEnt, displayItem, scaleMul,
                    yaw, pitch, yOff, zOff, aq.habitat(), aq.swimYawOffset(), aq.swimPitchOffset())
    ));

    public static final StreamCodec<RegistryFriendlyByteBuf, FishSpec> STREAM_CODEC = StreamCodec.of(
            (buf, spec) -> {
                buf.writeFloat(spec.minLengthCm);
                buf.writeFloat(spec.avgLengthCm);
                buf.writeFloat(spec.maxLengthCm);
                buf.writeDouble(spec.densityK);
                buf.writeOptional(spec.model, FriendlyByteBuf::writeResourceLocation);
                buf.writeFloat(spec.baseModelLengthCm);
                buf.writeOptional(spec.entityType, FriendlyByteBuf::writeResourceLocation);
                buf.writeBoolean(spec.preferEntityRender);
                buf.writeOptional(spec.displayItem, FriendlyByteBuf::writeResourceLocation);
                buf.writeFloat(spec.renderScaleMultiplier);
                buf.writeFloat(spec.yawOffset);
                buf.writeFloat(spec.pitchOffset);
                buf.writeFloat(spec.yOffset);
                buf.writeFloat(spec.zOffset);
                buf.writeOptional(spec.habitat, (b, h) -> FishHabitat.STREAM_CODEC.encode(b, h));
                buf.writeFloat(spec.swimYawOffset);
                buf.writeFloat(spec.swimPitchOffset);
            },
            buf -> new FishSpec(
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readDouble(),
                    buf.readOptional(FriendlyByteBuf::readResourceLocation),
                    buf.readFloat(),
                    buf.readOptional(FriendlyByteBuf::readResourceLocation),
                    buf.readBoolean(),
                    buf.readOptional(FriendlyByteBuf::readResourceLocation),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readOptional(FishHabitat.STREAM_CODEC::decode),
                    buf.readFloat(),
                    buf.readFloat()
            )
    );

    public FishSpec {
        minLengthCm = Math.max(1.0f, minLengthCm);
        maxLengthCm = Math.max(minLengthCm + 2.0f, maxLengthCm);
        float minAvg = minLengthCm + 0.5f;
        float maxAvg = maxLengthCm - 0.5f;
        avgLengthCm = Math.max(minAvg, Math.min(maxAvg, avgLengthCm));
        densityK = Math.max(0.0005, densityK);
        if (model == null) {
            model = Optional.empty();
        }
        baseModelLengthCm = Math.max(5.0f, baseModelLengthCm);
        if (entityType == null) {
            entityType = Optional.empty();
        }
        if (displayItem == null) {
            displayItem = Optional.empty();
        }
        if (renderScaleMultiplier <= 0.05f || Float.isNaN(renderScaleMultiplier)) {
            renderScaleMultiplier = 1.0f;
        }
        if (habitat == null) {
            habitat = Optional.empty();
        }
        if (!Float.isFinite(swimYawOffset)) {
            swimYawOffset = 0.0f;
        }
        if (!Float.isFinite(swimPitchOffset)) {
            swimPitchOffset = 0.0f;
        }
    }

    /**
     * Resolves the effective habitat for a fish item: explicit JSON {@code habitat} wins,
     * otherwise auto-derives ({@code netherdepthsupgrade -> LAVA}, everything else -> {@code WATER}).
     */
    public FishHabitat resolveHabitat(ResourceLocation itemId) {
        return habitat.orElseGet(() -> FishHabitat.defaultForItem(itemId));
    }

    /**
     * True 1:1 Minecraft metric scale: 100 cm = 1.0 block nose-to-tail across all vanilla and modded species.
     */
    public static final float CM_PER_BLOCK = 100.0f;
    public static final float MIN_METRIC_BLOCKS = 0.22f;
    public static final float MAX_METRIC_BLOCKS = 4.50f;

    /**
     * Converts a caught fish's physical length in centimeters into its unified world-space target length
     * in blocks ({@code 100 cm = 1.0 block}), completely independent of species or model origin.
     */
    public static float computeMetricLengthBlocks(float actualLengthCm) {
        if (Float.isNaN(actualLengthCm) || actualLengthCm <= 0.0f) {
            return MIN_METRIC_BLOCKS;
        }
        return Math.max(MIN_METRIC_BLOCKS, Math.min(MAX_METRIC_BLOCKS, actualLengthCm / CM_PER_BLOCK));
    }

    public float computeWallScale(float actualLengthCm) {
        return computeMetricLengthBlocks(actualLengthCm);
    }

    public static FishSpec fallbackForRarity(Rarity rarity) {
        return switch (rarity) {
            case COMMON -> new FishSpec(20.0f, 45.0f, 110.0f, 0.0110, Optional.empty(), 45.0f);
            case UNCOMMON -> new FishSpec(28.0f, 65.0f, 155.0f, 0.0115, Optional.empty(), 60.0f);
            case RARE -> new FishSpec(40.0f, 90.0f, 210.0f, 0.0120, Optional.empty(), 80.0f);
            case EPIC -> new FishSpec(55.0f, 125.0f, 280.0f, 0.0125, Optional.empty(), 100.0f);
        };
    }
}
