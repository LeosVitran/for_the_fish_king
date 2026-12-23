package com.forthefishking.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
import java.util.Optional;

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
    private static final ResourceLocation DEFAULT_BIOME = new ResourceLocation("minecraft", "plains");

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

    public CompoundTag toTag() {
        CompoundTag tag = new CompoundTag();
        tag.putString("source_item", sourceItem.toString());
        tag.putFloat("length_cm", lengthCm);
        tag.putFloat("weight_grams", weightGrams);
        tag.putString("tier", tier.getSerializedName());
        tag.putString("catcher_name", catcherName);
        tag.putLong("caught_game_day", caughtGameDay);
        tag.putString("biome_id", biomeId.toString());
        tag.putBoolean("is_personal_record", isPersonalRecord);
        tag.putString("variant", variant.getSerializedName());
        return tag;
    }

    public static Optional<SpecimenData> fromTag(CompoundTag tag) {
        if (tag == null || !tag.contains("source_item")) {
            return Optional.empty();
        }
        ResourceLocation item = ResourceLocation.tryParse(tag.getString("source_item"));
        if (item == null) {
            return Optional.empty();
        }
        float len = tag.getFloat("length_cm");
        float weight = tag.getFloat("weight_grams");
        FishTier tier = FishTier.byName(tag.getString("tier"));
        String catcher = tag.getString("catcher_name");
        long day = tag.getLong("caught_game_day");
        ResourceLocation biome = ResourceLocation.tryParse(tag.getString("biome_id"));
        boolean personalRecord = tag.getBoolean("is_personal_record");
        FishVariant variant = tag.contains("variant") ? FishVariant.byName(tag.getString("variant")) : FishVariant.NORMAL;
        return Optional.of(new SpecimenData(item, len, weight, tier, catcher, day, biome != null ? biome : DEFAULT_BIOME, personalRecord, variant));
    }

    public void toNetwork(FriendlyByteBuf buf) {
        buf.writeResourceLocation(sourceItem);
        buf.writeFloat(lengthCm);
        buf.writeFloat(weightGrams);
        tier.toNetwork(buf);
        buf.writeUtf(catcherName, 64);
        buf.writeVarLong(caughtGameDay);
        buf.writeResourceLocation(biomeId);
        buf.writeBoolean(isPersonalRecord);
        variant.toNetwork(buf);
    }

    public static SpecimenData fromNetwork(FriendlyByteBuf buf) {
        return new SpecimenData(
                buf.readResourceLocation(),
                buf.readFloat(),
                buf.readFloat(),
                FishTier.fromNetwork(buf),
                buf.readUtf(64),
                buf.readVarLong(),
                buf.readResourceLocation(),
                buf.readBoolean(),
                FishVariant.fromNetwork(buf)
        );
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
