package com.forthefishking.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Live fish data component stored on {@code live_fish_bag} and inside {@code AquariumBlockEntity}.
 * Wraps v1.0 {@link SpecimenData} cleanly without polluting wall-mounted specimen data,
 * and uses {@code optionalFieldOf} hooks to guarantee seamless v1.0 -> v1.1 -> v1.2 save migration.
 */
public record LiveFishData(
        SpecimenData specimen,
        FishOrigin origin,
        int generation
) {
    public static final Codec<LiveFishData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            SpecimenData.CODEC.fieldOf("specimen").forGetter(LiveFishData::specimen),
            FishOrigin.CODEC.optionalFieldOf("origin", FishOrigin.WILD).forGetter(LiveFishData::origin),
            Codec.INT.optionalFieldOf("generation", 0).forGetter(LiveFishData::generation)
    ).apply(instance, LiveFishData::new));


    public LiveFishData {
        if (specimen == null) {
            throw new IllegalArgumentException("LiveFishData requires non-null SpecimenData");
        }
        if (origin == null) {
            origin = FishOrigin.WILD;
        }
        if (generation < 0) {
            generation = 0;
        }
    }

    public static LiveFishData wild(SpecimenData specimen) {
        return new LiveFishData(specimen, FishOrigin.WILD, 0);
    }

    public LiveFishData withSpecimen(SpecimenData updated) {
        return new LiveFishData(updated, origin, generation);
    }
}
