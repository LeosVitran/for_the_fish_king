package com.forthefishking.data;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Rarity;

import java.util.Optional;

public record FishSpec(
        float minLengthCm,
        float avgLengthCm,
        float maxLengthCm,
        double densityK,
        Optional<ResourceLocation> model,
        float baseModelLengthCm
) {
    public static final Codec<FishSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.FLOAT.fieldOf("min_length").forGetter(FishSpec::minLengthCm),
            Codec.FLOAT.fieldOf("avg_length").forGetter(FishSpec::avgLengthCm),
            Codec.FLOAT.fieldOf("max_length").forGetter(FishSpec::maxLengthCm),
            Codec.DOUBLE.optionalFieldOf("density_k", 0.011).forGetter(FishSpec::densityK),
            ResourceLocation.CODEC.optionalFieldOf("model").forGetter(FishSpec::model),
            Codec.FLOAT.optionalFieldOf("base_model_length_cm", 50.0f).forGetter(FishSpec::baseModelLengthCm)
    ).apply(instance, FishSpec::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, FishSpec> STREAM_CODEC = StreamCodec.of(
            (buf, spec) -> {
                buf.writeFloat(spec.minLengthCm);
                buf.writeFloat(spec.avgLengthCm);
                buf.writeFloat(spec.maxLengthCm);
                buf.writeDouble(spec.densityK);
                buf.writeOptional(spec.model, FriendlyByteBuf::writeResourceLocation);
                buf.writeFloat(spec.baseModelLengthCm);
            },
            buf -> new FishSpec(
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readFloat(),
                    buf.readDouble(),
                    buf.readOptional(FriendlyByteBuf::readResourceLocation),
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
    }

    public float computeWallScale(float actualLengthCm) {
        float raw = actualLengthCm / baseModelLengthCm;
        return Math.max(0.25f, Math.min(4.5f, raw));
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
