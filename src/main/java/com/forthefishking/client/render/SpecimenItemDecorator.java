package com.forthefishking.client.render;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.IItemDecorator;

import java.util.Optional;

/**
 * Draws crisp tier-colored corner markers and a miniature golden Fish King crown
 * over {@code forthefishking:fish_specimen} slots so players never confuse specimens with stackable food fish.
 */
public final class SpecimenItemDecorator implements IItemDecorator {

    @Override
    public boolean render(GuiGraphics guiGraphics, Font font, ItemStack stack, int xOffset, int yOffset) {
        Optional<SpecimenData> dataOpt = FishSpecimenItem.getSpecimenData(stack);
        if (dataOpt.isEmpty()) {
            return false;
        }

        SpecimenData data = dataOpt.get();
        FishTier tier = data.tier();
        int accent = 0xFF000000 | (tier.colorRgb() & 0xFFFFFF);

        guiGraphics.pose().pushPose();
        // Lift above rendered item layer in GUI slots
        guiGraphics.pose().translate(0.0f, 0.0f, 200.0f);

        // Top-left & bottom-right specimen corner L-brackets
        guiGraphics.fill(xOffset, yOffset, xOffset + 4, yOffset + 1, accent);
        guiGraphics.fill(xOffset, yOffset, xOffset + 1, yOffset + 4, accent);

        guiGraphics.fill(xOffset + 12, yOffset + 15, xOffset + 16, yOffset + 16, accent);
        guiGraphics.fill(xOffset + 15, yOffset + 12, xOffset + 16, yOffset + 16, accent);

        if (tier.isFishKing()) {
            // 5x3 golden pixel crown in the top-right corner
            int cx = xOffset + 10;
            int cy = yOffset + 1;
            int crownDark = 0xFF9E6800;
            int crownGold = 0xFFFFD84A;
            guiGraphics.fill(cx, cy + 2, cx + 5, cy + 3, crownDark);
            guiGraphics.fill(cx, cy + 1, cx + 5, cy + 2, crownGold);
            guiGraphics.fill(cx, cy, cx + 1, cy + 1, crownGold);
            guiGraphics.fill(cx + 2, cy, cx + 3, cy + 1, crownGold);
            guiGraphics.fill(cx + 4, cy, cx + 5, cy + 1, crownGold);
        } else if (data.isPersonalRecord()) {
            // Small gold personal-record pip in the top-right corner
            guiGraphics.fill(xOffset + 12, yOffset + 1, xOffset + 15, yOffset + 4, 0xFFFFD23F);
            guiGraphics.fill(xOffset + 13, yOffset + 2, xOffset + 14, yOffset + 3, 0xFFFFFFFF);
        }

        // Bottom-left variant marker: glowing diamond for fantasy, bright pip for realistic morph, clean dot for natural color
        FishVariant variant = data.variant();
        if (variant.isVariant()) {
            int varColor = 0xFF000000 | (variant.colorRgb() & 0xFFFFFF);
            if (variant.isFantasy()) {
                int gx = xOffset + 1;
                int gy = yOffset + 10;
                guiGraphics.fill(gx + 1, gy, gx + 4, gy + 5, 0xCC181020);
                guiGraphics.fill(gx, gy + 1, gx + 5, gy + 4, 0xCC181020);
                guiGraphics.fill(gx + 2, gy, gx + 3, gy + 5, varColor);
                guiGraphics.fill(gx, gy + 2, gx + 5, gy + 3, varColor);
                guiGraphics.fill(gx + 1, gy + 1, gx + 4, gy + 4, varColor);
                guiGraphics.fill(gx + 2, gy + 2, gx + 3, gy + 3, 0xFFFFFFFF);
            } else if (variant.isRealistic()) {
                guiGraphics.fill(xOffset + 1, yOffset + 12, xOffset + 4, yOffset + 15, varColor);
                guiGraphics.fill(xOffset + 2, yOffset + 13, xOffset + 3, yOffset + 14, 0xFFFFFFFF);
            } else {
                // Clean 2x2 natural color swatch dot in bottom-left
                guiGraphics.fill(xOffset + 1, yOffset + 13, xOffset + 3, yOffset + 15, varColor);
            }
        }

        guiGraphics.pose().popPose();
        return true;
    }
}
