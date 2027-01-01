package com.forthefishking.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BaitStatusHudTest {

    @Test
    void triggersOnlyWhenEquippingOrSwitchingToAFishingRod() {
        // Switching from non-rod to fishing rod in mainhand or offhand
        assertTrue(BaitStatusHud.shouldTriggerOnRodSwitch(false, true, true, 0, 1));
        assertTrue(BaitStatusHud.shouldTriggerOnRodSwitch(false, true, false, 0, 0));

        // Staying on the exact same rod slot does not re-trigger
        assertFalse(BaitStatusHud.shouldTriggerOnRodSwitch(true, true, true, 1, 1));

        // Switching from one mainhand rod slot to another mainhand rod slot triggers
        assertTrue(BaitStatusHud.shouldTriggerOnRodSwitch(true, true, true, 1, 2));

        // Holding a rod in offhand while scrolling other hotbar slots does not spam
        assertFalse(BaitStatusHud.shouldTriggerOnRodSwitch(true, true, false, 1, 2));

        // Putting the rod away does not trigger
        assertFalse(BaitStatusHud.shouldTriggerOnRodSwitch(true, false, false, 1, 2));
        assertFalse(BaitStatusHud.shouldTriggerOnRodSwitch(false, false, false, 0, 1));
    }
}
