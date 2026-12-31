package com.forthefishking.journal;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FishingJournalDataTest {

    private static SpecimenData makeCatch(String species, float lengthCm, float weightGrams, FishTier tier, long day) {
        return new SpecimenData(
                ResourceLocation.parse(species),
                lengthCm, weightGrams, tier, "LeosVitran", day,
                ResourceLocation.withDefaultNamespace("ocean"), false
        );
    }

    @Test
    void tracksSeparateLongestAndHeaviestRecordsAndNewSpeciesDiscovery() {
        FishingJournalData journal = FishingJournalData.empty();

        // First catch unlocks species
        var o1 = journal.recordCatch(makeCatch("minecraft:cod", 60.0f, 2200.0f, FishTier.COMMON, 1L));
        assertTrue(o1.isNewSpecies());
        assertFalse(o1.brokeLength());
        assertFalse(o1.brokeWeight());
        assertTrue(o1.isNotableDiscovery());
        journal = o1.updated();

        // Longer but leaner fish breaks ONLY Longest record
        var o2 = journal.recordCatch(makeCatch("minecraft:cod", 64.0f, 2100.0f, FishTier.COMMON, 2L));
        assertFalse(o2.isNewSpecies());
        assertTrue(o2.brokeLength());
        assertFalse(o2.brokeWeight());
        journal = o2.updated();
        assertEquals(64.0f, journal.getRecord(ResourceLocation.withDefaultNamespace("cod")).orElseThrow().bestLengthCm());
        assertEquals(2200.0f, journal.getRecord(ResourceLocation.withDefaultNamespace("cod")).orElseThrow().bestWeightGrams());

        // Shorter but plumper fish breaks ONLY Heaviest record
        var o3 = journal.recordCatch(makeCatch("minecraft:cod", 62.0f, 2650.0f, FishTier.LARGE, 3L));
        assertFalse(o3.brokeLength());
        assertTrue(o3.brokeWeight());
        journal = o3.updated();

        // Fish King breaks BOTH records simultaneously
        var o4 = journal.recordCatch(makeCatch("minecraft:cod", 132.5f, 24800.0f, FishTier.FISH_KING, 4L));
        assertTrue(o4.brokeLength());
        assertTrue(o4.brokeWeight());
        journal = o4.updated();

        var rec = journal.getRecord(ResourceLocation.withDefaultNamespace("cod")).orElseThrow();
        assertEquals(4, rec.catchCount());
        assertEquals(1, rec.fishKingCount());
        assertEquals(FishTier.FISH_KING, rec.bestTier());
        assertEquals(1L, rec.firstCaughtDay());
        assertEquals(1, journal.discoveredSpeciesCount());
        assertEquals(4, journal.totalCatchCount());
        assertEquals(1, journal.totalFishKingCount());
    }

    @Test
    void codecAndStreamCodecRoundTripCleanly() {
        FishingJournalData journal = FishingJournalData.empty()
                .recordCatch(makeCatch("minecraft:cod", 125.0f, 21500.0f, FishTier.FISH_KING, 5L)).updated()
                .recordCatch(makeCatch("bettervannilafishes:galeocerdo_cuvier", 310.0f, 290000.0f, FishTier.GIANT, 9L)).updated();

        JsonElement json = FishingJournalData.CODEC.encodeStart(JsonOps.INSTANCE, journal).getOrThrow();
        FishingJournalData fromJson = FishingJournalData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(journal, fromJson);

        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null, ConnectionType.NEOFORGE);
        FishingJournalData.STREAM_CODEC.encode(buf, journal);
        FishingJournalData fromBuf = FishingJournalData.STREAM_CODEC.decode(buf);
        assertEquals(journal, fromBuf);
        assertEquals(0, buf.readableBytes());
        buf.release();
    }

    @Test
    void singleSpeciesDeltaPreservesOtherSpeciesAndReconnectReceivesFullSnapshot() {
        var server = FishingJournalData.empty();
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null, ConnectionType.NEOFORGE);
        try {
            server.recordCatch(makeCatch("minecraft:cod", 40, 400, FishTier.COMMON, 1));
            server.recordCatch(makeCatch("minecraft:salmon", 80, 800, FishTier.LARGE, 1));
            FishingJournalData.SYNC.write(buf, server, false);
            var client = FishingJournalData.SYNC.read(null, buf, null);
            assertEquals(server, client);
            long revision = client.revision();
            server.recordCatch(makeCatch("minecraft:cod", 42, 380, FishTier.COMMON, 2));
            FishingJournalData.SYNC.write(buf, server, false);
            int deltaBytes = buf.readableBytes();
            assertSame(client, FishingJournalData.SYNC.read(null, buf, client));
            assertTrue(client.revision() > revision);
            assertEquals(server, client);
            FishingJournalData.SYNC.write(buf, server, true);
            assertTrue(buf.readableBytes() > deltaBytes);
            assertEquals(server, FishingJournalData.SYNC.read(null, buf, null));
            assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }
}
