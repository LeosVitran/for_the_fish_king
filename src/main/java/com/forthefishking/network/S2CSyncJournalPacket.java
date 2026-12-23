package com.forthefishking.network;

import com.forthefishking.journal.FishingJournalData;
import net.minecraft.network.FriendlyByteBuf;

public record S2CSyncJournalPacket(FishingJournalData journal) {
    public void encode(FriendlyByteBuf buf) {
        journal.toNetwork(buf);
    }

    public static S2CSyncJournalPacket decode(FriendlyByteBuf buf) {
        return new S2CSyncJournalPacket(FishingJournalData.fromNetwork(buf));
    }
}
