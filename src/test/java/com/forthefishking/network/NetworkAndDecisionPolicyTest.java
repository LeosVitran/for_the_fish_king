package com.forthefishking.network;

import com.forthefishking.client.gui.CatchDecisionPolicy;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.fishing.CatchDecision;
import com.forthefishking.journal.FishingJournalData;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NetworkAndDecisionPolicyTest {

    private static SpecimenData makeData(FishTier tier, boolean personalRecord) {
        return new SpecimenData(
                new ResourceLocation("minecraft", "cod"),
                85.5f, 6500.0f, tier, "LeosVitran", 12L,
                new ResourceLocation("minecraft", "ocean"), personalRecord
        );
    }

    @Test
    void smartPromptModePromptsOnlyForLargeOrPersonalRecord() {
        assertEquals(CatchDecisionPolicy.Action.AUTO_FILLET,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, makeData(FishTier.TINY, false)));
        assertEquals(CatchDecisionPolicy.Action.AUTO_FILLET,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, makeData(FishTier.COMMON, false)));
        assertEquals(CatchDecisionPolicy.Action.PROMPT,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, makeData(FishTier.COMMON, true)));
        assertEquals(CatchDecisionPolicy.Action.PROMPT,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, makeData(FishTier.LARGE, false)));
        assertEquals(CatchDecisionPolicy.Action.PROMPT,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, makeData(FishTier.GIANT, false)));
        assertEquals(CatchDecisionPolicy.Action.PROMPT,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, makeData(FishTier.FISH_KING, false)));
    }

    @Test
    void alwaysPromptAndAutoTrophyModesBehaveAsDesigned() {
        for (FishTier tier : FishTier.values()) {
            assertEquals(CatchDecisionPolicy.Action.PROMPT,
                    CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.ALWAYS_PROMPT, makeData(tier, false)));
        }

        assertEquals(CatchDecisionPolicy.Action.AUTO_FILLET,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.AUTO_TROPHY_ONLY, makeData(FishTier.LARGE, false)));
        assertEquals(CatchDecisionPolicy.Action.AUTO_FILLET,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.AUTO_TROPHY_ONLY, makeData(FishTier.GIANT, false)));
        assertEquals(CatchDecisionPolicy.Action.AUTO_KEEP_SPECIMEN,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.AUTO_TROPHY_ONLY, makeData(FishTier.FISH_KING, false)));
        assertEquals(CatchDecisionPolicy.Action.AUTO_KEEP_SPECIMEN,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.AUTO_TROPHY_ONLY, makeData(FishTier.COMMON, true)));
    }

    @Test
    void allPacketsRoundTripCleanly() {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());

        FishSpec codSpec = new FishSpec(25f, 60f, 150f, 0.0105,
                Optional.of(new ResourceLocation("forthefishking", "specimen/cod")), 60f);
        S2CSyncFishSpecsPacket syncIn = new S2CSyncFishSpecsPacket(Map.of(new ResourceLocation("minecraft", "cod"), codSpec));
        syncIn.encode(buf);
        assertEquals(syncIn, S2CSyncFishSpecsPacket.decode(buf));

        S2CPendingCatchPacket pendingIn = new S2CPendingCatchPacket(UUID.randomUUID(), makeData(FishTier.FISH_KING, true), 160);
        pendingIn.encode(buf);
        assertEquals(pendingIn, S2CPendingCatchPacket.decode(buf));

        C2SCatchDecisionPacket decisionIn = new C2SCatchDecisionPacket(pendingIn.catchId(), CatchDecision.KEEP_SPECIMEN);
        decisionIn.encode(buf);
        assertEquals(decisionIn, C2SCatchDecisionPacket.decode(buf));

        S2CBiteHintPacket biteIn = new S2CBiteHintPacket(42, FishTier.GIANT);
        biteIn.encode(buf);
        assertEquals(biteIn, S2CBiteHintPacket.decode(buf));

        S2CSyncJournalPacket journalIn = new S2CSyncJournalPacket(
                FishingJournalData.empty().recordCatch(makeData(FishTier.FISH_KING, true)).updated()
        );
        journalIn.encode(buf);
        assertEquals(journalIn, S2CSyncJournalPacket.decode(buf));

        assertEquals(0, buf.readableBytes());
        buf.release();
    }
}
