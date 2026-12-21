package com.forthefishking.fishing;

import com.forthefishking.core.SpecimenData;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/**
 * Server-authoritative record of a fished item awaiting player decision (keep as specimen vs fillet).
 */
public record PendingCatch(
        UUID catchId,
        UUID playerUuid,
        ItemStack rawFishStack,
        SpecimenData specimenData,
        long createdServerTick,
        long expireServerTick,
        int timeoutTicks
) {
    public boolean isExpired(long currentServerTick) {
        return currentServerTick >= expireServerTick;
    }
}
