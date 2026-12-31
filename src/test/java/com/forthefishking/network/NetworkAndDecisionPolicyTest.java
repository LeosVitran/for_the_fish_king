package com.forthefishking.network;

import com.forthefishking.client.gui.CatchDecisionPolicy;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.fishing.CatchDecision;
import io.netty.buffer.Unpooled;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class NetworkAndDecisionPolicyTest {

    private static SpecimenData makeData(FishTier tier, boolean personalRecord) {
        return new SpecimenData(
                ResourceLocation.withDefaultNamespace("cod"),
                85.5f, 6500.0f, tier, "LeosVitran", 12L,
                ResourceLocation.withDefaultNamespace("ocean"), personalRecord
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
    void allPayloadStreamCodecsRoundTripCleanly() {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null, ConnectionType.NEOFORGE);

        // 1. S2CSyncFishSpecsPayload
        FishSpec codSpec = new FishSpec(25f, 60f, 150f, 0.0105,
                Optional.of(ResourceLocation.fromNamespaceAndPath("forthefishking", "specimen/cod")), 60f);
        S2CSyncFishSpecsPayload syncIn = new S2CSyncFishSpecsPayload(Map.of(ResourceLocation.withDefaultNamespace("cod"), codSpec));
        S2CSyncFishSpecsPayload.STREAM_CODEC.encode(buf, syncIn);
        S2CSyncFishSpecsPayload syncOut = S2CSyncFishSpecsPayload.STREAM_CODEC.decode(buf);
        assertEquals(syncIn, syncOut);

        // 2. S2CPendingCatchPayload
        S2CPendingCatchPayload pendingIn = new S2CPendingCatchPayload(UUID.randomUUID(), makeData(FishTier.FISH_KING, true), 160);
        S2CPendingCatchPayload.STREAM_CODEC.encode(buf, pendingIn);
        S2CPendingCatchPayload pendingOut = S2CPendingCatchPayload.STREAM_CODEC.decode(buf);
        assertEquals(pendingIn, pendingOut);

        // 3. C2SCatchDecisionPayload
        C2SCatchDecisionPayload decisionIn = new C2SCatchDecisionPayload(pendingIn.catchId(), CatchDecision.KEEP_SPECIMEN);
        C2SCatchDecisionPayload.STREAM_CODEC.encode(buf, decisionIn);
        C2SCatchDecisionPayload decisionOut = C2SCatchDecisionPayload.STREAM_CODEC.decode(buf);
        assertEquals(decisionIn, decisionOut);

        // 4. S2CBiteHintPayload
        S2CBiteHintPayload biteIn = new S2CBiteHintPayload(42, FishTier.GIANT);
        S2CBiteHintPayload.STREAM_CODEC.encode(buf, biteIn);
        S2CBiteHintPayload biteOut = S2CBiteHintPayload.STREAM_CODEC.decode(buf);
        assertEquals(biteIn, biteOut);

        assertEquals(0, buf.readableBytes());
        buf.release();
    }

    @Test
    void settlementAcknowledgementPreservesIdRewardAndFallback() {
        for (CatchDecision decision : CatchDecision.values()) {
            var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null, ConnectionType.NEOFORGE);
            try {
                var result = new S2CCatchResultPayload(UUID.randomUUID(), decision, true);
                S2CCatchResultPayload.STREAM_CODEC.encode(buf, result);
                assertEquals(result, S2CCatchResultPayload.STREAM_CODEC.decode(buf));
                assertFalse(buf.isReadable());
            } finally {
                buf.release();
            }
        }
    }
}
