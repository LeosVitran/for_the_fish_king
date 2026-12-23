package com.forthefishking.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Rarity;

import java.util.Optional;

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
        float zOffset
) {
    public static final float CM_PER_BLOCK = 100.0f;
    public static final float MIN_METRIC_BLOCKS = 0.22f;
    public static final float MAX_METRIC_BLOCKS = 4.50f;

    public FishSpec(
            float minLengthCm,
            float avgLengthCm,
            float maxLengthCm,
            double densityK,
            Optional<ResourceLocation> model,
            float baseModelLengthCm
    ) {
        this(minLengthCm, avgLengthCm, maxLengthCm, densityK, model, baseModelLengthCm,
                Optional.empty(), true, Optional.empty(), 1.0f, 0.0f, 0.0f, 0.0f, 0.0f);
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
            Codec.FLOAT.optionalFieldOf("z_offset", 0.0f).forGetter(FishSpec::zOffset)
    ).apply(instance, FishSpec::new));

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
    }

    public void toNetwork(FriendlyByteBuf buf) {
        buf.writeFloat(minLengthCm);
        buf.writeFloat(avgLengthCm);
        buf.writeFloat(maxLengthCm);
        buf.writeDouble(densityK);
        buf.writeOptional(model, FriendlyByteBuf::writeResourceLocation);
        buf.writeFloat(baseModelLengthCm);
        buf.writeOptional(entityType, FriendlyByteBuf::writeResourceLocation);
        buf.writeBoolean(preferEntityRender);
        buf.writeOptional(displayItem, FriendlyByteBuf::writeResourceLocation);
        buf.writeFloat(renderScaleMultiplier);
        buf.writeFloat(yawOffset);
        buf.writeFloat(pitchOffset);
        buf.writeFloat(yOffset);
        buf.writeFloat(zOffset);
    }

    public static FishSpec fromNetwork(FriendlyByteBuf buf) {
        return new FishSpec(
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
                buf.readFloat()
        );
    }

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
