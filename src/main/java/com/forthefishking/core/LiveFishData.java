package com.forthefishking.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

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

    public static final StreamCodec<RegistryFriendlyByteBuf, LiveFishData> STREAM_CODEC = StreamCodec.of(
            (buf, data) -> {
                SpecimenData.STREAM_CODEC.encode(buf, data.specimen);
                FishOrigin.STREAM_CODEC.encode(buf, data.origin);
                buf.writeVarInt(data.generation);
            },
            buf -> new LiveFishData(
                    SpecimenData.STREAM_CODEC.decode(buf),
                    FishOrigin.STREAM_CODEC.decode(buf),
                    buf.readVarInt()
            )
    );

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
