package com.forthefishking.journal;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Persistent per-player Fishing Journal recording discovered species, total catches,
 * Fish King counts, discovered realistic/fantasy morph variants, and separate Longest & Heaviest records.
 */
public final class FishingJournalData {
    private final Map<ResourceLocation, SpeciesRecord> records;
    private final Map<ResourceLocation, SpeciesRecord> entries;
    private int revision;

    public FishingJournalData(Map<ResourceLocation, SpeciesRecord> initial) {
        records = initial == null ? new HashMap<>() : new HashMap<>(initial);
        entries = Collections.unmodifiableMap(records);
    }

    public Map<ResourceLocation, SpeciesRecord> entries() {
        return entries;
    }

    public int revision() {
        return revision;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof FishingJournalData journal && entries.equals(journal.entries);
    }

    @Override
    public int hashCode() {
        return entries.hashCode();
    }

    public void merge(FishingJournalData delta) {
        records.putAll(delta.entries);
        revision++;
    }


    public record SpeciesRecord(
            int catchCount,
            float bestLengthCm,
            float bestWeightGrams,
            FishTier bestTier,
            int fishKingCount,
            long firstCaughtDay,
            List<FishVariant> discoveredVariants
    ) {
        public SpeciesRecord(
                int catchCount,
                float bestLengthCm,
                float bestWeightGrams,
                FishTier bestTier,
                int fishKingCount,
                long firstCaughtDay
        ) {
            this(catchCount, bestLengthCm, bestWeightGrams, bestTier, fishKingCount, firstCaughtDay, List.of());
        }

        public SpeciesRecord {
            if (discoveredVariants == null || discoveredVariants.isEmpty()) {
                discoveredVariants = List.of();
            } else {
                Set<FishVariant> unique = new LinkedHashSet<>();
                for (FishVariant v : discoveredVariants) {
                    if (v != null && v.isVariant()) {
                        unique.add(v);
                    }
                }
                discoveredVariants = List.copyOf(unique);
            }
        }

        public static final Codec<SpeciesRecord> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("catch_count").forGetter(SpeciesRecord::catchCount),
                Codec.FLOAT.fieldOf("best_length_cm").forGetter(SpeciesRecord::bestLengthCm),
                Codec.FLOAT.fieldOf("best_weight_grams").forGetter(SpeciesRecord::bestWeightGrams),
                FishTier.CODEC.fieldOf("best_tier").forGetter(SpeciesRecord::bestTier),
                Codec.INT.optionalFieldOf("fish_king_count", 0).forGetter(SpeciesRecord::fishKingCount),
                Codec.LONG.optionalFieldOf("first_caught_day", 1L).forGetter(SpeciesRecord::firstCaughtDay),
                FishVariant.CODEC.listOf().optionalFieldOf("discovered_variants", List.of()).forGetter(SpeciesRecord::discoveredVariants)
        ).apply(instance, SpeciesRecord::new));

        public void toNetwork(FriendlyByteBuf buf) {
            buf.writeVarInt(catchCount);
            buf.writeFloat(bestLengthCm);
            buf.writeFloat(bestWeightGrams);
            bestTier.toNetwork(buf);
            buf.writeVarInt(fishKingCount);
            buf.writeVarLong(firstCaughtDay);
            buf.writeVarInt(discoveredVariants.size());
            for (FishVariant v : discoveredVariants) {
                v.toNetwork(buf);
            }
        }

        public static SpeciesRecord fromNetwork(FriendlyByteBuf buf) {
            int count = buf.readVarInt();
            float len = buf.readFloat();
            float weight = buf.readFloat();
            FishTier tier = FishTier.fromNetwork(buf);
            int kings = buf.readVarInt();
            long firstDay = buf.readVarLong();
            int varCount = buf.readVarInt();
            List<FishVariant> variants = new ArrayList<>(Math.max(0, varCount));
            for (int i = 0; i < varCount; i++) {
                variants.add(FishVariant.fromNetwork(buf));
            }
            return new SpeciesRecord(count, len, weight, tier, kings, firstDay, variants);
        }

        public CompoundTag toTag() {
            CompoundTag tag = new CompoundTag();
            tag.putInt("catch_count", catchCount);
            tag.putFloat("best_length_cm", bestLengthCm);
            tag.putFloat("best_weight_grams", bestWeightGrams);
            tag.putString("best_tier", bestTier.getSerializedName());
            tag.putInt("fish_king_count", fishKingCount);
            tag.putLong("first_caught_day", firstCaughtDay);
            if (!discoveredVariants.isEmpty()) {
                ListTag list = new ListTag();
                for (FishVariant v : discoveredVariants) {
                    list.add(StringTag.valueOf(v.getSerializedName()));
                }
                tag.put("discovered_variants", list);
            }
            return tag;
        }

        public static SpeciesRecord fromTag(CompoundTag tag) {
            List<FishVariant> vars = new ArrayList<>();
            if (tag.contains("discovered_variants", Tag.TAG_LIST)) {
                ListTag list = tag.getList("discovered_variants", Tag.TAG_STRING);
                for (int i = 0; i < list.size(); i++) {
                    FishVariant v = FishVariant.byName(list.getString(i));
                    if (v.isVariant()) {
                        vars.add(v);
                    }
                }
            }
            return new SpeciesRecord(
                    tag.getInt("catch_count"),
                    tag.getFloat("best_length_cm"),
                    tag.getFloat("best_weight_grams"),
                    FishTier.byName(tag.getString("best_tier")),
                    tag.getInt("fish_king_count"),
                    Math.max(1L, tag.getLong("first_caught_day")),
                    vars
            );
        }

        public String formattedBestLength() {
            return String.format(Locale.ROOT, "%.1f cm", bestLengthCm);
        }

        public String formattedBestWeight() {
            if (bestWeightGrams >= 1000.0f) {
                return String.format(Locale.ROOT, "%.2f kg", bestWeightGrams / 1000.0f);
            }
            if (bestWeightGrams >= 100.0f) {
                return String.format(Locale.ROOT, "%.0f g", bestWeightGrams);
            }
            return String.format(Locale.ROOT, "%.1f g", bestWeightGrams);
        }
    }

    public record RecordOutcome(
            FishingJournalData updated,
            boolean isNewSpecies,
            boolean brokeLength,
            boolean brokeWeight
    ) {
        public boolean brokeAnyRecord() {
            return brokeLength || brokeWeight;
        }

        public boolean isNotableDiscovery() {
            return isNewSpecies || brokeLength || brokeWeight;
        }
    }

    public static final Codec<FishingJournalData> CODEC =
            Codec.unboundedMap(ResourceLocation.CODEC, SpeciesRecord.CODEC)
                    .xmap(FishingJournalData::new, FishingJournalData::entries);


    public static FishingJournalData empty() {
        return new FishingJournalData(Collections.emptyMap());
    }

    public void toNetwork(FriendlyByteBuf buf) {
        buf.writeVarInt(entries.size());
        for (Map.Entry<ResourceLocation, SpeciesRecord> entry : entries.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            entry.getValue().toNetwork(buf);
        }
    }

    public static FishingJournalData fromNetwork(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<ResourceLocation, SpeciesRecord> map = new HashMap<>(Math.max(size, 4));
        for (int i = 0; i < size; i++) {
            ResourceLocation id = buf.readResourceLocation();
            SpeciesRecord rec = SpeciesRecord.fromNetwork(buf);
            map.put(id, rec);
        }
        return new FishingJournalData(map);
    }

    public CompoundTag toTag() {
        CompoundTag root = new CompoundTag();
        for (Map.Entry<ResourceLocation, SpeciesRecord> entry : entries.entrySet()) {
            root.put(entry.getKey().toString(), entry.getValue().toTag());
        }
        return root;
    }

    public static FishingJournalData fromTag(CompoundTag root) {
        if (root == null || root.isEmpty()) {
            return empty();
        }
        Map<ResourceLocation, SpeciesRecord> map = new HashMap<>();
        for (String key : root.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null && root.contains(key, Tag.TAG_COMPOUND)) {
                map.put(id, SpeciesRecord.fromTag(root.getCompound(key)));
            }
        }
        return new FishingJournalData(map);
    }

    public Optional<SpeciesRecord> getRecord(ResourceLocation speciesId) {
        return Optional.ofNullable(entries.get(speciesId));
    }

    public int discoveredSpeciesCount() {
        return entries.size();
    }

    public int totalCatchCount() {
        int sum = 0;
        for (SpeciesRecord r : entries.values()) {
            sum += r.catchCount();
        }
        return sum;
    }

    public int totalFishKingCount() {
        int sum = 0;
        for (SpeciesRecord r : entries.values()) {
            sum += r.fishKingCount();
        }
        return sum;
    }

    public int totalVariantDiscoveries() {
        int sum = 0;
        for (SpeciesRecord r : entries.values()) {
            sum += r.discoveredVariants().size();
        }
        return sum;
    }

    public Optional<Map.Entry<ResourceLocation, SpeciesRecord>> longestOverall() {
        return entries.entrySet().stream()
                .max((a, b) -> Float.compare(a.getValue().bestLengthCm(), b.getValue().bestLengthCm()));
    }

    public Optional<Map.Entry<ResourceLocation, SpeciesRecord>> heaviestOverall() {
        return entries.entrySet().stream()
                .max((a, b) -> Float.compare(a.getValue().bestWeightGrams(), b.getValue().bestWeightGrams()));
    }

    public RecordOutcome recordCatch(SpecimenData data) {
        ResourceLocation speciesId = data.sourceItem();
        SpeciesRecord prev = entries.get(speciesId);
        Map<ResourceLocation, SpeciesRecord> nextMap = new HashMap<>(entries);

        List<FishVariant> initialVariants = data.variant().isVariant() ? List.of(data.variant()) : List.of();
        if (prev == null) {
            SpeciesRecord created = new SpeciesRecord(
                    1,
                    data.lengthCm(),
                    data.weightGrams(),
                    data.tier(),
                    data.tier().isFishKing() ? 1 : 0,
                    data.caughtGameDay(),
                    initialVariants
            );
            nextMap.put(speciesId, created);
            return new RecordOutcome(new FishingJournalData(nextMap), true, false, false);
        }

        boolean brokeLength = data.lengthCm() > prev.bestLengthCm();
        boolean brokeWeight = data.weightGrams() > prev.bestWeightGrams();
        FishTier highestTier = data.tier().ordinal() > prev.bestTier().ordinal() ? data.tier() : prev.bestTier();

        List<FishVariant> mergedVariants = prev.discoveredVariants();
        if (data.variant().isVariant() && !mergedVariants.contains(data.variant())) {
            List<FishVariant> nextVars = new ArrayList<>(mergedVariants);
            nextVars.add(data.variant());
            mergedVariants = List.copyOf(nextVars);
        }

        SpeciesRecord updatedRecord = new SpeciesRecord(
                prev.catchCount() + 1,
                Math.max(prev.bestLengthCm(), data.lengthCm()),
                Math.max(prev.bestWeightGrams(), data.weightGrams()),
                highestTier,
                prev.fishKingCount() + (data.tier().isFishKing() ? 1 : 0),
                prev.firstCaughtDay(),
                mergedVariants
        );
        nextMap.put(speciesId, updatedRecord);
        return new RecordOutcome(new FishingJournalData(nextMap), false, brokeLength, brokeWeight);
    }
}
