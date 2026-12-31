package com.forthefishking.journal;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import org.jetbrains.annotations.Nullable;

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
 * Fish King counts, discovered realistic/fantasy morph variants, and separate personal Longest & Heaviest records.
 */
public final class FishingJournalData {
    private final Map<ResourceLocation, SpeciesRecord> records;
    private final Map<ResourceLocation, SpeciesRecord> entries;
    private final Set<ResourceLocation> changed = new LinkedHashSet<>();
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

        public static final StreamCodec<RegistryFriendlyByteBuf, SpeciesRecord> STREAM_CODEC = StreamCodec.of(
                (buf, r) -> {
                    buf.writeVarInt(r.catchCount);
                    buf.writeFloat(r.bestLengthCm);
                    buf.writeFloat(r.bestWeightGrams);
                    FishTier.STREAM_CODEC.encode(buf, r.bestTier);
                    buf.writeVarInt(r.fishKingCount);
                    buf.writeVarLong(r.firstCaughtDay);
                    buf.writeVarInt(r.discoveredVariants.size());
                    for (FishVariant v : r.discoveredVariants) {
                        FishVariant.STREAM_CODEC.encode(buf, v);
                    }
                },
                buf -> {
                    int count = buf.readVarInt();
                    float len = buf.readFloat();
                    float weight = buf.readFloat();
                    FishTier tier = FishTier.STREAM_CODEC.decode(buf);
                    int kings = buf.readVarInt();
                    long firstDay = buf.readVarLong();
                    int varCount = buf.readVarInt();
                    List<FishVariant> variants = new ArrayList<>(Math.max(0, varCount));
                    for (int i = 0; i < varCount; i++) {
                        variants.add(FishVariant.STREAM_CODEC.decode(buf));
                    }
                    return new SpeciesRecord(count, len, weight, tier, kings, firstDay, variants);
                }
        );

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

    public static final StreamCodec<RegistryFriendlyByteBuf, FishingJournalData> STREAM_CODEC = StreamCodec.of(
            (buf, data) -> {
                buf.writeVarInt(data.entries.size());
                for (Map.Entry<ResourceLocation, SpeciesRecord> entry : data.entries.entrySet()) {
                    buf.writeResourceLocation(entry.getKey());
                    SpeciesRecord.STREAM_CODEC.encode(buf, entry.getValue());
                }
            },
            buf -> {
                int size = buf.readVarInt();
                Map<ResourceLocation, SpeciesRecord> map = new HashMap<>(Math.max(size, 4));
                for (int i = 0; i < size; i++) {
                    ResourceLocation id = buf.readResourceLocation();
                    SpeciesRecord rec = SpeciesRecord.STREAM_CODEC.decode(buf);
                    map.put(id, rec);
                }
                return new FishingJournalData(map);
            }
    );

    /** Initial view and replacement use complete snapshots. Normal catches transmit only changed species. */
    public static final AttachmentSyncHandler<FishingJournalData> SYNC = new AttachmentSyncHandler<>() {
        @Override
        public boolean sendToPlayer(IAttachmentHolder holder, ServerPlayer to) {
            return holder == to;
        }

        @Override
        public void write(RegistryFriendlyByteBuf buf, FishingJournalData journal, boolean initialSync) {
            boolean delta = !initialSync && !journal.changed.isEmpty();
            buf.writeBoolean(delta);
            if (delta) {
                buf.writeVarInt(journal.changed.size());
                for (ResourceLocation species : journal.changed) {
                    buf.writeResourceLocation(species);
                    SpeciesRecord.STREAM_CODEC.encode(buf, journal.entries.get(species));
                }
                journal.changed.clear();
            } else {
                STREAM_CODEC.encode(buf, journal);
            }
        }

        @Override
        public FishingJournalData read(IAttachmentHolder holder, RegistryFriendlyByteBuf buf,
                                       @Nullable FishingJournalData previous) {
            if (!buf.readBoolean()) return STREAM_CODEC.decode(buf);
            FishingJournalData journal = previous == null ? empty() : previous;
            int count = buf.readVarInt();
            for (int i = 0; i < count; i++) {
                journal.records.put(buf.readResourceLocation(), SpeciesRecord.STREAM_CODEC.decode(buf));
            }
            journal.revision++;
            return journal;
        }
    };

    public static FishingJournalData empty() {
        return new FishingJournalData(Collections.emptyMap());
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

    /**
     * Updates one species on the server thread and reports whether it unlocked a new species
     * or broke the player's Longest and/or Heaviest personal record.
     */
    public RecordOutcome recordCatch(SpecimenData data) {
        ResourceLocation speciesId = data.sourceItem();
        SpeciesRecord prev = entries.get(speciesId);
        changed.add(speciesId);
        revision++;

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
            records.put(speciesId, created);
            return new RecordOutcome(this, true, false, false);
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
        records.put(speciesId, updatedRecord);
        return new RecordOutcome(this, false, brokeLength, brokeWeight);
    }
}
