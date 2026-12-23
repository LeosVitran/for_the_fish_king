package com.forthefishking.journal;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FishingJournalDataTest {

    private static SpecimenData makeCatch(String species, float lengthCm, float weightGrams, FishTier tier, long day) {
        return new SpecimenData(
                new ResourceLocation(species),
                lengthCm, weightGrams, tier, "LeosVitran", day,
                new ResourceLocation("minecraft", "ocean"), false
        );
    }

    @Test
    void tracksSeparateLongestAndHeaviestRecordsAndNewSpeciesDiscovery() {
        FishingJournalData journal = FishingJournalData.empty();

        var o1 = journal.recordCatch(makeCatch("minecraft:cod", 60.0f, 2200.0f, FishTier.COMMON, 1L));
        assertTrue(o1.isNewSpecies());
        assertFalse(o1.brokeLength());
        assertFalse(o1.brokeWeight());
        assertTrue(o1.isNotableDiscovery());
        journal = o1.updated();

        var o2 = journal.recordCatch(makeCatch("minecraft:cod", 64.0f, 2100.0f, FishTier.COMMON, 2L));
        assertFalse(o2.isNewSpecies());
        assertTrue(o2.brokeLength());
        assertFalse(o2.brokeWeight());
        journal = o2.updated();
        assertEquals(64.0f, journal.getRecord(new ResourceLocation("minecraft", "cod")).orElseThrow().bestLengthCm());
        assertEquals(2200.0f, journal.getRecord(new ResourceLocation("minecraft", "cod")).orElseThrow().bestWeightGrams());

        var o3 = journal.recordCatch(makeCatch("minecraft:cod", 62.0f, 2650.0f, FishTier.LARGE, 3L));
        assertFalse(o3.brokeLength());
        assertTrue(o3.brokeWeight());
        journal = o3.updated();

        var o4 = journal.recordCatch(makeCatch("minecraft:cod", 132.5f, 24800.0f, FishTier.FISH_KING, 4L));
        assertTrue(o4.brokeLength());
        assertTrue(o4.brokeWeight());
        journal = o4.updated();

        var rec = journal.getRecord(new ResourceLocation("minecraft", "cod")).orElseThrow();
        assertEquals(4, rec.catchCount());
        assertEquals(1, rec.fishKingCount());
        assertEquals(FishTier.FISH_KING, rec.bestTier());
        assertEquals(1L, rec.firstCaughtDay());
        assertEquals(1, journal.discoveredSpeciesCount());
        assertEquals(4, journal.totalCatchCount());
        assertEquals(1, journal.totalFishKingCount());
    }

    @Test
    void codecTagAndNetworkRoundTripCleanly() {
        FishingJournalData journal = FishingJournalData.empty()
                .recordCatch(makeCatch("minecraft:cod", 125.0f, 21500.0f, FishTier.FISH_KING, 5L)).updated()
                .recordCatch(makeCatch("bettervannilafishes:galeocerdo_cuvier", 310.0f, 290000.0f, FishTier.GIANT, 9L)).updated();

        JsonElement json = FishingJournalData.CODEC.encodeStart(JsonOps.INSTANCE, journal)
                .getOrThrow(false, msg -> { throw new AssertionError(msg); });
        FishingJournalData fromJson = FishingJournalData.CODEC.parse(JsonOps.INSTANCE, json)
                .getOrThrow(false, msg -> { throw new AssertionError(msg); });
        assertEquals(journal, fromJson);

        assertEquals(journal, FishingJournalData.fromTag(journal.toTag()));

        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        journal.toNetwork(buf);
        FishingJournalData fromBuf = FishingJournalData.fromNetwork(buf);
        assertEquals(journal, fromBuf);
        assertEquals(0, buf.readableBytes());
        buf.release();
    }
}
