package com.forthefishking.fishing;

import com.forthefishking.config.ModServerConfig.ThirdPartySizePolicy;
import com.forthefishking.core.FishTier;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class BiteHintTrackerTest {
    private static final Predicate<ItemStack> VANILLA_FISH =
            stack -> stack.is(Items.COD) || stack.is(Items.SALMON) || stack.is(Items.TROPICAL_FISH) || stack.is(Items.PUFFERFISH);

    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void junkAndTreasureDropsNeverTriggerBigFishOrFishKingHint() {
        CatchRoll kingRoll = new CatchRoll(0.999, 42L, 5.0, null);
        assertEquals(FishTier.FISH_KING, FishTier.fromPercentile(kingRoll.percentile(0)));

        assertNull(BiteHintTracker.evaluateBiteTier(
                kingRoll, List.of(new ItemStack(Items.ROTTEN_FLESH)), ThirdPartySizePolicy.OVERRIDE, VANILLA_FISH));
        assertNull(BiteHintTracker.evaluateBiteTier(
                kingRoll, List.of(new ItemStack(Items.LEATHER_BOOTS)), ThirdPartySizePolicy.OVERRIDE, VANILLA_FISH));
        assertNull(BiteHintTracker.evaluateBiteTier(
                kingRoll, List.of(new ItemStack(Items.ENCHANTED_BOOK)), ThirdPartySizePolicy.OVERRIDE, VANILLA_FISH));
        assertNull(BiteHintTracker.evaluateBiteTier(
                kingRoll, List.of(), ThirdPartySizePolicy.OVERRIDE, VANILLA_FISH));
    }

    @Test
    void eligibleFishDropTriggersExactTierBiteHint() {
        CatchRoll kingRoll = new CatchRoll(0.999, 123L, 2.0, null);
        CatchRoll tinyRoll = new CatchRoll(0.02, 123L, 0.0, null);

        FishTier kingTier = BiteHintTracker.evaluateBiteTier(
                kingRoll, List.of(new ItemStack(Items.COD)), ThirdPartySizePolicy.OVERRIDE, VANILLA_FISH);
        FishTier tinyTier = BiteHintTracker.evaluateBiteTier(
                tinyRoll, List.of(new ItemStack(Items.COD)), ThirdPartySizePolicy.OVERRIDE, VANILLA_FISH);

        assertEquals(FishTier.FISH_KING, kingTier);
        assertEquals(FishTier.TINY, tinyTier);
    }

    @Test
    void mixedDropsSelectEligibleFishAndIgnoreJunk() {
        CatchRoll largeRoll = new CatchRoll(0.85, 777L, 0.0, null);
        FishTier tier = BiteHintTracker.evaluateBiteTier(
                largeRoll,
                List.of(new ItemStack(Items.ROTTEN_FLESH), new ItemStack(Items.SALMON)),
                ThirdPartySizePolicy.OVERRIDE,
                VANILLA_FISH
        );
        assertEquals(FishTier.LARGE, tier);
    }

    @Test
    void preRolledDropsAreStoredRetrievedAndClearedWithHook() {
        BiteHintTracker tracker = new BiteHintTracker();
        CatchRoll roll = new CatchRoll(0.95, 99L, 1.0, null);
        List<ItemStack> drops = List.of(new ItemStack(Items.SALMON));

        tracker.recordPreRolledBite(501, roll, drops);
        assertSame(drops, tracker.getPreRolledDrops(501));
        assertSame(roll, tracker.getOrCreate(501, null, 0));

        assertSame(roll, tracker.take(501, null));
        assertNull(tracker.getPreRolledDrops(501));

        tracker.recordPreRolledBite(502, roll, drops);
        tracker.clearForHook(502);
        assertNull(tracker.getPreRolledDrops(502));
    }
}
