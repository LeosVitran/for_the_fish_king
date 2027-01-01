package com.forthefishking.item;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TrophyBaitSummaryTest {

    @BeforeAll
    static void setup() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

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
        var resolved = TrophyBaitItem.resolveBait(
                null,
                List.of(new TrophyBaitItem.BaitSlot<>("trophy", 1.5, 4),
                        new TrophyBaitItem.BaitSlot<>("trophy", 1.5, 7))
        );
        assertTrue(resolved.hasBait());
        assertFalse(resolved.hasMultipleTypes());
        assertEquals("trophy", resolved.activeBait());
        assertEquals(11, resolved.activeCount());
        assertEquals(11, resolved.totalCount());
    }

    @Test
    void highestBonusBaitSelectedWhenMultipleTypesInInventory() {
        var resolved = TrophyBaitItem.resolveBait(
                null,
                List.of(new TrophyBaitItem.BaitSlot<>("trophy", 1.5, 8),
                        new TrophyBaitItem.BaitSlot<>("king", 3.5, 3))
        );
        assertTrue(resolved.hasBait());
        assertTrue(resolved.hasMultipleTypes());
        assertEquals("king", resolved.activeBait());
        assertEquals(3, resolved.activeCount());
        assertEquals(11, resolved.totalCount());
    }

    @Test
    void offhandTakesPriorityWithoutDoubleCounting() {
        var resolved = TrophyBaitItem.resolveBait(
                new TrophyBaitItem.BaitSlot<>("trophy", 1.5, 5),
                List.of(new TrophyBaitItem.BaitSlot<>("trophy", 1.5, 2),
                        new TrophyBaitItem.BaitSlot<>("king", 3.5, 4))
        );
        assertTrue(resolved.hasBait());
        assertTrue(resolved.hasMultipleTypes());
        assertEquals("trophy", resolved.activeBait());
        assertEquals(7, resolved.activeCount());
        assertEquals(11, resolved.totalCount());
    }
}
