package com.forthefishking.item;

import com.forthefishking.registry.ModItems;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TrophyBaitSummaryTest {

    @Test
    void emptyInventoryReturnsEmptySummary() {
        TrophyBaitItem.BaitSummary summary = TrophyBaitItem.summarizeBait(
                ItemStack.EMPTY,
                List.of(new ItemStack(Items.FISHING_ROD), new ItemStack(Items.COD, 4))
        );
        assertFalse(summary.hasBait());
        assertFalse(summary.hasMultipleTypes());
        assertNull(summary.activeBait());
        assertEquals(0, summary.activeCount());
        assertEquals(0, summary.totalCount());
    }

    @Test
    void sumsMultipleStacksOfSameBaitType() {
        TrophyBaitItem basicBait = ModItems.TROPHY_BAIT.get();
        TrophyBaitItem.BaitSummary summary = TrophyBaitItem.summarizeBait(
                ItemStack.EMPTY,
                List.of(new ItemStack(basicBait, 4), new ItemStack(Items.COD), new ItemStack(basicBait, 7))
        );
        assertTrue(summary.hasBait());
        assertFalse(summary.hasMultipleTypes());
        assertSame(basicBait, summary.activeBait());
        assertEquals(11, summary.activeCount());
        assertEquals(11, summary.totalCount());
    }

    @Test
    void highestBonusBaitSelectedWhenMultipleTypesInInventory() {
        TrophyBaitItem basicBait = ModItems.TROPHY_BAIT.get();
        TrophyBaitItem kingBait = ModItems.FISH_KING_BAIT.get();
        TrophyBaitItem.BaitSummary summary = TrophyBaitItem.summarizeBait(
                ItemStack.EMPTY,
                List.of(new ItemStack(basicBait, 8), new ItemStack(kingBait, 3))
        );
        assertTrue(summary.hasBait());
        assertTrue(summary.hasMultipleTypes());
        assertSame(kingBait, summary.activeBait());
        assertEquals(3, summary.activeCount());
        assertEquals(11, summary.totalCount());
    }

    @Test
    void offhandTakesPriorityWithoutDoubleCounting() {
        TrophyBaitItem basicBait = ModItems.TROPHY_BAIT.get();
        TrophyBaitItem kingBait = ModItems.FISH_KING_BAIT.get();
        TrophyBaitItem.BaitSummary summary = TrophyBaitItem.summarizeBait(
                new ItemStack(basicBait, 5),
                List.of(new ItemStack(basicBait, 2), new ItemStack(kingBait, 4))
        );
        assertTrue(summary.hasBait());
        assertTrue(summary.hasMultipleTypes());
        assertSame(basicBait, summary.activeBait());
        assertEquals(7, summary.activeCount());
        assertEquals(11, summary.totalCount());
    }
}
