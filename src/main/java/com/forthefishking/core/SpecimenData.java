package com.forthefishking.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;

public record SpecimenData(
        ResourceLocation sourceItem,
        float lengthCm,
        float weightGrams,
        FishTier tier,
        String catcherName,
        long caughtGameDay,
        ResourceLocation biomeId,
        boolean isPersonalRecord,
        FishVariant variant
) {
    private static final ResourceLocation DEFAULT_BIOME = ResourceLocation.withDefaultNamespace("plains");

    /**
     * Backwards-compatible constructor defaulting {@link #variant} to {@link FishVariant#NORMAL}.
     */
    public SpecimenData(
            ResourceLocation sourceItem,
            float lengthCm,
            float weightGrams,
            FishTier tier,
            String catcherName,
            long caughtGameDay,
            ResourceLocation biomeId,
            boolean isPersonalRecord
    ) {
        this(sourceItem, lengthCm, weightGrams, tier, catcherName, caughtGameDay, biomeId, isPersonalRecord, FishVariant.NORMAL);
    }

    public static final Codec<SpecimenData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("source_item").forGetter(SpecimenData::sourceItem),
            Codec.FLOAT.fieldOf("length_cm").forGetter(SpecimenData::lengthCm),
            Codec.FLOAT.fieldOf("weight_grams").forGetter(SpecimenData::weightGrams),
            FishTier.CODEC.fieldOf("tier").forGetter(SpecimenData::tier),
            Codec.STRING.optionalFieldOf("catcher_name", "").forGetter(SpecimenData::catcherName),
            Codec.LONG.optionalFieldOf("caught_game_day", 0L).forGetter(SpecimenData::caughtGameDay),
            ResourceLocation.CODEC.optionalFieldOf("biome_id", DEFAULT_BIOME).forGetter(SpecimenData::biomeId),
            Codec.BOOL.optionalFieldOf("is_personal_record", false).forGetter(SpecimenData::isPersonalRecord),
            FishVariant.CODEC.optionalFieldOf("variant", FishVariant.NORMAL).forGetter(SpecimenData::variant)
    ).apply(instance, SpecimenData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, SpecimenData> STREAM_CODEC = StreamCodec.of(
            (buf, data) -> {
                buf.writeResourceLocation(data.sourceItem);
                buf.writeFloat(data.lengthCm);
                buf.writeFloat(data.weightGrams);
                FishTier.STREAM_CODEC.encode(buf, data.tier);
                buf.writeUtf(data.catcherName, 64);
                buf.writeVarLong(data.caughtGameDay);
                buf.writeResourceLocation(data.biomeId);
                buf.writeBoolean(data.isPersonalRecord);
                FishVariant.STREAM_CODEC.encode(buf, data.variant);
            },
            buf -> new SpecimenData(
                    buf.readResourceLocation(),
                    buf.readFloat(),
                    buf.readFloat(),
                    FishTier.STREAM_CODEC.decode(buf),
                    buf.readUtf(64),
                    buf.readVarLong(),
                    buf.readResourceLocation(),
                    buf.readBoolean(),
                    FishVariant.STREAM_CODEC.decode(buf)
            )
    );

    public SpecimenData {
        if (lengthCm < 0.1f) {
            lengthCm = 0.1f;
        }
        if (weightGrams < 0.1f) {
            weightGrams = 0.1f;
        }
        if (catcherName == null) {
            catcherName = "";
        }
        if (biomeId == null) {
            biomeId = DEFAULT_BIOME;
        }
        if (tier == null) {
            tier = FishTier.COMMON;
        }
        if (variant == null) {
            variant = FishVariant.NORMAL;
        }
    }

    public SpecimenData withPersonalRecord(boolean personalRecord) {
        return new SpecimenData(sourceItem, lengthCm, weightGrams, tier, catcherName, caughtGameDay, biomeId, personalRecord, variant);
    }

    public SpecimenData withVariant(FishVariant newVariant) {
        return new SpecimenData(sourceItem, lengthCm, weightGrams, tier, catcherName, caughtGameDay, biomeId, isPersonalRecord, newVariant);
    }

    public String formattedLength() {
        return String.format(Locale.ROOT, "%.1f cm", lengthCm);
    }

    public String formattedWeight() {
        if (weightGrams >= 1000.0f) {
            return String.format(Locale.ROOT, "%.2f kg", weightGrams / 1000.0f);
        }
        if (weightGrams >= 100.0f) {
            return String.format(Locale.ROOT, "%.0f g", weightGrams);
        }
        return String.format(Locale.ROOT, "%.1f g", weightGrams);
    }
}
