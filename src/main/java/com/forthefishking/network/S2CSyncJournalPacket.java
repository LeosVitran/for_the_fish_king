package com.forthefishking.network;

import com.forthefishking.journal.FishingJournalData;
import net.minecraft.network.FriendlyByteBuf;

public record S2CSyncJournalPacket(FishingJournalData journal, boolean delta) {
    public S2CSyncJournalPacket(FishingJournalData journal) {
        this(journal, false);
    }

    public void encode(FriendlyByteBuf buf) {
        buf.writeBoolean(delta);
        journal.toNetwork(buf);
    }

    public static S2CSyncJournalPacket decode(FriendlyByteBuf buf) {
        boolean delta = buf.readBoolean();
        return new S2CSyncJournalPacket(FishingJournalData.fromNetwork(buf), delta);
    }
}
