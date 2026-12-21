package com.forthefishking.registry;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.journal.FishingJournalData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModAttachments {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENT_TYPES =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, ForTheFishKing.MOD_ID);

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<FishingJournalData>> FISHING_JOURNAL =
            ATTACHMENT_TYPES.register("fishing_journal", () -> AttachmentType.builder(FishingJournalData::empty)
                    .serialize(FishingJournalData.CODEC)
                    .copyOnDeath()
                    .sync((holder, toPlayer) -> holder == toPlayer, FishingJournalData.STREAM_CODEC)
                    .build());

    private ModAttachments() {}

    public static void register(IEventBus modEventBus) {
        ATTACHMENT_TYPES.register(modEventBus);
    }
}
