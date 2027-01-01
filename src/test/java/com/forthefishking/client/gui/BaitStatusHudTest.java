package com.forthefishking.client.gui;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BaitStatusHudTest {

    @Test
    void triggersOnlyWhenEquippingOrSwitchingToAFishingRod() {
        assertTrue(BaitStatusHud.shouldTriggerOnRodSwitch(false, true, true, 0, 1));
        assertTrue(BaitStatusHud.shouldTriggerOnRodSwitch(false, true, false, 0, 0));
        assertFalse(BaitStatusHud.shouldTriggerOnRodSwitch(true, true, true, 1, 1));
        assertTrue(BaitStatusHud.shouldTriggerOnRodSwitch(true, true, true, 1, 2));
        assertFalse(BaitStatusHud.shouldTriggerOnRodSwitch(true, true, false, 1, 2));
        assertFalse(BaitStatusHud.shouldTriggerOnRodSwitch(true, false, false, 1, 2));
        assertFalse(BaitStatusHud.shouldTriggerOnRodSwitch(false, false, false, 0, 1));
    }
}
