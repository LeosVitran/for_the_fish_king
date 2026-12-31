package com.forthefishking.journal;

import com.forthefishking.core.SpecimenData;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.network.S2CSyncJournalPacket;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Forge persistent player journal storage backed by {@link Player#PERSISTED_NBT_TAG}
 * (preserved across death via {@code PlayerEvent.Clone}) with automatic server-to-client sync.
 */
public final class JournalStorage {
    private static final String KEY_JOURNAL = "forthefishking_journal";

    private static volatile FishingJournalData clientJournal = FishingJournalData.empty();
    private static volatile BiConsumer<ServerPlayer, FishingJournalData> syncDispatcher = (p, data) -> {};

    private JournalStorage() {}

    public static void setSyncDispatcher(BiConsumer<ServerPlayer, FishingJournalData> dispatcher) {
        syncDispatcher = dispatcher != null ? dispatcher : (p, data) -> {};
    }

    public static FishingJournalData getServerJournal(Player player) {
        if (player == null) {
            return FishingJournalData.empty();
        }
        CompoundTag persistent = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!persistent.contains(KEY_JOURNAL, Tag.TAG_COMPOUND)) {
            return FishingJournalData.empty();
        }
        return FishingJournalData.fromTag(persistent.getCompound(KEY_JOURNAL));
    }

    /** The persisted compound is keyed by species, so a catch never needs to decode the whole book. */
    public static FishingJournalData.RecordOutcome recordCatch(ServerPlayer player, SpecimenData catchData) {
        CompoundTag root = player.getPersistentData();
        CompoundTag persistent = root.getCompound(Player.PERSISTED_NBT_TAG);
        CompoundTag journal = persistent.getCompound(KEY_JOURNAL);
        var id = catchData.sourceItem();
        String key = id.toString();
        FishingJournalData single = journal.contains(key, Tag.TAG_COMPOUND)
                ? new FishingJournalData(Map.of(id, FishingJournalData.SpeciesRecord.fromTag(journal.getCompound(key))))
                : FishingJournalData.empty();
        var result = single.recordCatch(catchData);
        journal.put(key, result.updated().entries().get(id).toTag());
        persistent.put(KEY_JOURNAL, journal);
        root.put(Player.PERSISTED_NBT_TAG, persistent);
        ModNetworking.sendToPlayer(player, new S2CSyncJournalPacket(result.updated(), true));
        return result;
    }

    public static void copyOnClone(Player oldPlayer, Player newPlayer) {
        if (oldPlayer == null || newPlayer == null) {
            return;
        }
        CompoundTag oldPersisted = oldPlayer.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (oldPersisted.contains(KEY_JOURNAL, Tag.TAG_COMPOUND)) {
            CompoundTag newRoot = newPlayer.getPersistentData();
            CompoundTag newPersisted = newRoot.getCompound(Player.PERSISTED_NBT_TAG);
            newPersisted.put(KEY_JOURNAL, oldPersisted.getCompound(KEY_JOURNAL).copy());
            newRoot.put(Player.PERSISTED_NBT_TAG, newPersisted);
        }
    }

    public static void syncToClient(ServerPlayer player) {
        syncDispatcher.accept(player, getServerJournal(player));
    }

    public static FishingJournalData getClientJournal() {
        return clientJournal;
    }

    public static void replaceClientJournal(FishingJournalData data) {
        clientJournal = data != null ? data : FishingJournalData.empty();
    }

    public static void clearClientJournal() {
        clientJournal = FishingJournalData.empty();
    }
}
