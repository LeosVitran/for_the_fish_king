package com.forthefishking.fishing;

import com.forthefishking.config.ModServerConfig.ThirdPartySizePolicy;
import com.forthefishking.data.FishSpec;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class CatchRollTest {
    private static final FishSpec SMALL = new FishSpec(10, 20, 30, 0.01, Optional.empty(), 20);
    private static final FishSpec LARGE = new FishSpec(60, 100, 150, 0.015, Optional.empty(), 100);
    private static final CatchRoll ROLL = new CatchRoll(0.6, 1234L, 1.0, null);

    @Test
    void decisionReservesOneItemWithoutLosingComponentsOrChangingEventStack() {
        for (int count : new int[]{1, 3, 64}) {
            ItemStack stack = new ItemStack(Items.COD, count);
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("Atlantic"));
            var extras = new ArrayList<ItemStack>();
            ItemStack decision = FishingInterceptHandler.splitForDecision(stack, extras);
            assertEquals(1, decision.getCount());
            assertTrue(ItemStack.isSameItemSameComponents(stack, decision));
            assertEquals(count, stack.getCount());
            assertEquals(count > 1 ? 1 : 0, extras.size());
            if (count > 1) {
                assertEquals(count - 1, extras.getFirst().getCount());
                assertTrue(ItemStack.isSameItemSameComponents(stack, extras.getFirst()));
            }
        }
    }

    @Test
    void previewAndFinalUseSameDrawButEventReplacementUsesFinalSpecies() {
        var preview = ROLL.measure(SMALL, Optional.empty(), ThirdPartySizePolicy.OVERRIDE, 0);
        assertEquals(preview, ROLL.measure(SMALL, Optional.empty(), ThirdPartySizePolicy.OVERRIDE, 0));
        var fish = ROLL.measure(LARGE, Optional.empty(), ThirdPartySizePolicy.OVERRIDE, 0);
        assertTrue(fish.lengthCm() >= LARGE.minLengthCm());
        assertTrue(fish.lengthCm() > preview.lengthCm());
    }

    @Test
    void importPolicyHonorsLengthFromFinalEventStackOnlyWhenEnabled() {
        var imported = ROLL.measure(LARGE, Optional.of(131.2f), ThirdPartySizePolicy.IMPORT_EXISTING, 0);
        assertEquals(131.2f, imported.lengthCm());
        assertEquals(ROLL.measure(LARGE, Optional.empty(), ThirdPartySizePolicy.OVERRIDE, 0),
                ROLL.measure(LARGE, Optional.of(131.2f), ThirdPartySizePolicy.OVERRIDE, 0));
    }

    @Test
    void removingBaitDropsBonusWithoutDrawingAnotherRandomNumber() {
        double baseline = ROLL.percentile(0);
        assertTrue(ROLL.percentile(2) > baseline);
        assertEquals(baseline, ROLL.percentile(0));
        assertEquals(ROLL.percentile(4), ROLL.percentile(20));
    }
}
