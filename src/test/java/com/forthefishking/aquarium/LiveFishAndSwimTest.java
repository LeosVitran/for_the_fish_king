package com.forthefishking.aquarium;

import com.forthefishking.client.aquarium.AquariumSwimSimulator;
import com.forthefishking.client.gui.CatchDecisionPolicy;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishHabitat;
import com.forthefishking.core.FishOrigin;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.LiveFishData;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.fishing.CatchDecision;
import com.forthefishking.network.C2SAquariumExtractFishPayload;
import com.forthefishking.network.C2SAquariumInteractPayload;
import com.forthefishking.network.S2CAquariumFeedPayload;
import com.google.gson.JsonParser;
import com.mojang.math.Axis;
import com.mojang.serialization.JsonOps;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.connection.ConnectionType;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LiveFishAndSwimTest {

    private static SpecimenData sampleSpecimen(FishVariant variant) {
        return new SpecimenData(
                ResourceLocation.withDefaultNamespace("salmon"),
                115.0f, 16400.0f, FishTier.GIANT, "Angler", 15L,
                ResourceLocation.withDefaultNamespace("river"), false, variant
        );
    }

    @Test
    void liveFishDataCodecDefaultsOptionalFieldsForSmoothUpgrades() {
        SpecimenData spec = sampleSpecimen(FishVariant.STARLIGHT);
        LiveFishData live = LiveFishData.wild(spec);

        Tag encoded = LiveFishData.CODEC.encodeStart(NbtOps.INSTANCE, live).getOrThrow();
        LiveFishData decoded = LiveFishData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
        assertEquals(live, decoded);
        assertEquals(FishOrigin.WILD, decoded.origin());
        assertEquals(0, decoded.generation());

        // Simulate minimal legacy/v1.1 JSON omitting optional origin & generation fields
        String minimalJson = """
                {
                  "specimen": {
                    "source_item": "minecraft:cod",
                    "length_cm": 62.5,
                    "weight_grams": 2800.0,
                    "tier": "large"
                  }
                }
                """;
        LiveFishData parsedMinimal = LiveFishData.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(minimalJson)).getOrThrow();
        assertEquals(FishOrigin.WILD, parsedMinimal.origin());
        assertEquals(0, parsedMinimal.generation());
        assertEquals(FishVariant.NORMAL, parsedMinimal.specimen().variant());
    }

    @Test
    void fishSpecHabitatAutoDerivesLavaForNetherDepthsUpgradeAndAllowsOverride() {
        // Legacy JSON without habitat/swim offsets parses cleanly
        String legacyJson = """
                {
                  "min_length": 25.0,
                  "avg_length": 60.0,
                  "max_length": 150.0
                }
                """;
        FishSpec legacySpec = FishSpec.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(legacyJson)).getOrThrow();
        assertEquals(FishHabitat.WATER, legacySpec.resolveHabitat(ResourceLocation.withDefaultNamespace("cod")));
        assertEquals(FishHabitat.LAVA, legacySpec.resolveHabitat(ResourceLocation.fromNamespaceAndPath("netherdepthsupgrade", "blazefish")));
        assertEquals(0.0f, legacySpec.swimYawOffset());
        assertEquals(0.0f, legacySpec.swimPitchOffset());

        // Explicit JSON override
        String explicitJson = """
                {
                  "min_length": 25.0,
                  "avg_length": 60.0,
                  "max_length": 150.0,
                  "habitat": "lava",
                  "swim_yaw_offset": 180.0,
                  "swim_pitch_offset": -5.0
                }
                """;
        FishSpec explicitSpec = FishSpec.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(explicitJson)).getOrThrow();
        assertEquals(FishHabitat.LAVA, explicitSpec.resolveHabitat(ResourceLocation.withDefaultNamespace("cod")));
        assertEquals(180.0f, explicitSpec.swimYawOffset());
        assertEquals(-5.0f, explicitSpec.swimPitchOffset());
    }

    @Test
    void swimSimulatorStaysStrictlyInsideSafeBoundsAndRespondsToFeeding() {
        AABB interior = new AABB(0, 0, 0, 5, 3, 3);
        float fishLenBlocks = FishSpec.computeMetricLengthBlocks(120.0f); // 1.2 blocks
        AABB safeBox = AquariumSwimSimulator.computeSafeBounds(interior, fishLenBlocks);

        // Safe box must shrink inward by at least half the fish length on X/Z
        assertTrue(safeBox.minX >= interior.minX + fishLenBlocks * 0.5 - 1e-4);
        assertTrue(safeBox.maxX <= interior.maxX - fishLenBlocks * 0.5 + 1e-4);

        AquariumSwimSimulator.FishSwimState state = new AquariumSwimSimulator.FishSwimState(
                UUID.randomUUID(), 42, fishLenBlocks, new Vec3(2.5, 1.5, 1.5)
        );
        Vec3 feedPos = new Vec3(4.2, 2.7, 1.5);

        // Run 400 cruising ticks + 80 feeding ticks and verify fish NEVER escapes safe bounds
        for (int t = 1; t <= 480; t++) {
            boolean feeding = t > 400;
            AquariumSwimSimulator.stepFish(state, safeBox, feeding, feedPos, t);
            assertTrue(state.pos.x >= safeBox.minX - 1e-5 && state.pos.x <= safeBox.maxX + 1e-5);
            assertTrue(state.pos.y >= safeBox.minY - 1e-5 && state.pos.y <= safeBox.maxY + 1e-5);
            assertTrue(state.pos.z >= safeBox.minZ - 1e-5 && state.pos.z <= safeBox.maxZ + 1e-5);
        }

        // After 80 ticks of feeding toward x=4.2, fish should have moved toward the right half of the tank
        assertTrue(state.pos.x > 2.5, "Fish should flock toward feed spot at x=4.2, actual x=" + state.pos.x);
    }

    @Test
    void raySphereIntersectDetectsDirectHitsAndRejectsMisses() {
        Vec3 origin = new Vec3(0, 1.5, -2);
        Vec3 dir = new Vec3(0, 0, 1);
        double hit = AquariumSwimSimulator.raySphereIntersect(origin, dir, new Vec3(0, 1.5, 2), 0.5);
        assertEquals(3.5, hit, 1e-5);

        double miss = AquariumSwimSimulator.raySphereIntersect(origin, dir, new Vec3(3.0, 1.5, 2), 0.5);
        assertTrue(miss < 0.0);
    }

    @Test
    void catchDecisionPolicySupportsAutoKeepLiveRules() {
        SpecimenData realistic = sampleSpecimen(FishVariant.GOLDEN);
        SpecimenData fantasy = sampleSpecimen(FishVariant.STARLIGHT);

        assertEquals(CatchDecisionPolicy.Action.AUTO_KEEP_LIVE,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, realistic, true, true, false));
        assertEquals(CatchDecisionPolicy.Action.PROMPT,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, realistic, false, true, false));
        assertEquals(CatchDecisionPolicy.Action.AUTO_KEEP_LIVE,
                CatchDecisionPolicy.evaluate(ModClientConfig.CatchDecisionMode.SMART_PROMPT, fantasy, true, false, true));
    }

    @Test
    void v11AquariumPayloadsAndLiveEntriesRoundTripCleanly() {
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), null, ConnectionType.NEOFORGE);

        S2CAquariumFeedPayload feedIn = new S2CAquariumFeedPayload(new BlockPos(10, 64, -20), 11.5, 66.8, -18.5, 12345L, true);
        S2CAquariumFeedPayload.STREAM_CODEC.encode(buf, feedIn);
        assertEquals(feedIn, S2CAquariumFeedPayload.STREAM_CODEC.decode(buf));

        C2SAquariumExtractFishPayload extractIn = new C2SAquariumExtractFishPayload(7, new BlockPos(10, 64, -20), UUID.randomUUID());
        C2SAquariumExtractFishPayload.STREAM_CODEC.encode(buf, extractIn);
        assertEquals(extractIn, C2SAquariumExtractFishPayload.STREAM_CODEC.decode(buf));

        C2SAquariumInteractPayload interactIn = new C2SAquariumInteractPayload(
                new BlockPos(10, 64, -20), new BlockPos(11, 65, -20), InteractionHand.MAIN_HAND, Optional.of(UUID.randomUUID())
        );
        C2SAquariumInteractPayload.STREAM_CODEC.encode(buf, interactIn);
        assertEquals(interactIn, C2SAquariumInteractPayload.STREAM_CODEC.decode(buf));

        AquariumFishEntry entryIn = AquariumFishEntry.create(LiveFishData.wild(sampleSpecimen(FishVariant.ALBINO)), 500L, 2);
        AquariumFishEntry.STREAM_CODEC.encode(buf, entryIn);
        assertEquals(entryIn, AquariumFishEntry.STREAM_CODEC.decode(buf));

        CatchDecision.STREAM_CODEC.encode(buf, CatchDecision.KEEP_LIVE);
        assertEquals(CatchDecision.KEEP_LIVE, CatchDecision.STREAM_CODEC.decode(buf));

        assertEquals(0, buf.readableBytes());
        buf.release();
    }

    @Test
    void staleTargetCannotTakeAnotherPlayersFish() {
        var data = LiveFishData.wild(sampleSpecimen(FishVariant.NORMAL));
        var first = AquariumFishEntry.create(data, 0, 1);
        var other = AquariumFishEntry.create(data, 1, 2);
        assertEquals(0, AquariumBlockEntity.extractionIndex(List.of(first, other), first.entryId()));
        assertEquals(-1, AquariumBlockEntity.extractionIndex(List.of(other), first.entryId()));
        assertEquals(0, AquariumBlockEntity.extractionIndex(List.of(other), null));
        assertEquals(-1, AquariumBlockEntity.extractionIndex(List.of(), null));
    }

    @Test
    void bakedModelNosePointsAlongVelocityInAllCardinalDirections() {
        for (int[] direction : new int[][]{{1, 0}, {0, 1}, {-1, 0}, {0, -1}}) {
            float yaw = AquariumSwimSimulator.computeYawDegrees(direction[0], direction[1]);
            var nose = new org.joml.Vector3f(-1, 0, 0)
                    .rotate(Axis.YP.rotationDegrees(AquariumSwimSimulator.BAKED_NOSE_YAW))
                    .rotate(Axis.YP.rotationDegrees(yaw));
            assertEquals(1, nose.dot(direction[0], 0, direction[1]), 0.0001);
        }
    }
}
