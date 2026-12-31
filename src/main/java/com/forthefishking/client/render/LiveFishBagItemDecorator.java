package com.forthefishking.client.render;

import com.forthefishking.core.FishHabitat;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.LiveFishData;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.LiveFishBagItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.IItemDecorator;

import java.util.Optional;

/**
 * Draws a crisp water-droplet / bubble corner badge (or lava-ember badge for lava habitat fish)
 * over {@code forthefishking:live_fish_bag} slots to immediately distinguish live fish bags from
 * wooden wall-mount specimens.
 */
public final class LiveFishBagItemDecorator implements IItemDecorator {

    @Override
    public boolean render(Font font, ItemStack stack, int xOffset, int yOffset, float blitOffset) {
        PoseStack guiGraphics = new PoseStack();
        Optional<LiveFishData> liveOpt = LiveFishBagItem.getLiveFishData(stack);
        if (liveOpt.isEmpty()) {
            return false;
        }

        LiveFishData live = liveOpt.get();
        SpecimenData data = live.specimen();
        FishHabitat habitat = LiveFishBagItem.resolveHabitat(live);
        FishTier tier = data.tier();

        int badgeDark = habitat == FishHabitat.LAVA ? 0xFF8C2800 : 0xFF0E5A7A;
        int badgeMain = habitat == FishHabitat.LAVA ? 0xFFFF7A26 : 0xFF47D1FF;
        int badgeHighlight = habitat == FishHabitat.LAVA ? 0xFFFFE082 : 0xFFD9FAFF;

        guiGraphics.pushPose();
        guiGraphics.translate(0.0f, 0.0f, 200.0f);

        // Top-left water/lava droplet + bubble icon (5x6 px)
        int dx = xOffset + 1;
        int dy = yOffset + 1;
        GuiComponent.fill(guiGraphics, dx + 1, dy, dx + 3, dy + 1, badgeMain);
        GuiComponent.fill(guiGraphics, dx, dy + 1, dx + 4, dy + 4, badgeDark);
        GuiComponent.fill(guiGraphics, dx + 1, dy + 1, dx + 3, dy + 4, badgeMain);
        GuiComponent.fill(guiGraphics, dx + 1, dy + 4, dx + 3, dy + 5, badgeDark);
        GuiComponent.fill(guiGraphics, dx + 1, dy + 2, dx + 2, dy + 3, badgeHighlight);
        // Tiny satellite bubble
        GuiComponent.fill(guiGraphics, dx + 4, dy, dx + 5, dy + 1, badgeHighlight);

        // Subtle tier-colored bottom-right bracket
        int tierAccent = 0xFF000000 | (tier.colorRgb() & 0xFFFFFF);
        GuiComponent.fill(guiGraphics, xOffset + 12, yOffset + 15, xOffset + 16, yOffset + 16, tierAccent);
        GuiComponent.fill(guiGraphics, xOffset + 15, yOffset + 12, xOffset + 16, yOffset + 16, tierAccent);

        // Top-right crown for Fish King or star pip for personal record
        if (tier.isFishKing()) {
            int cx = xOffset + 10;
            int cy = yOffset + 1;
            GuiComponent.fill(guiGraphics, cx, cy + 2, cx + 5, cy + 3, 0xFF9E6800);
            GuiComponent.fill(guiGraphics, cx, cy + 1, cx + 5, cy + 2, 0xFFFFD84A);
            GuiComponent.fill(guiGraphics, cx, cy, cx + 1, cy + 1, 0xFFFFD84A);
            GuiComponent.fill(guiGraphics, cx + 2, cy, cx + 3, cy + 1, 0xFFFFD84A);
            GuiComponent.fill(guiGraphics, cx + 4, cy, cx + 5, cy + 1, 0xFFFFD84A);
        } else if (data.isPersonalRecord()) {
            GuiComponent.fill(guiGraphics, xOffset + 12, yOffset + 1, xOffset + 15, yOffset + 4, 0xFFFFD23F);
            GuiComponent.fill(guiGraphics, xOffset + 13, yOffset + 2, xOffset + 14, yOffset + 3, 0xFFFFFFFF);
        }

        // Bottom-left variant marker
        FishVariant variant = data.variant();
        if (variant.isVariant()) {
            int varColor = 0xFF000000 | (variant.colorRgb() & 0xFFFFFF);
            if (variant.isFantasy()) {
                int gx = xOffset + 1;
                int gy = yOffset + 10;
                GuiComponent.fill(guiGraphics, gx + 1, gy, gx + 4, gy + 5, 0xCC181020);
                GuiComponent.fill(guiGraphics, gx, gy + 1, gx + 5, gy + 4, 0xCC181020);
                GuiComponent.fill(guiGraphics, gx + 2, gy, gx + 3, gy + 5, varColor);
                GuiComponent.fill(guiGraphics, gx, gy + 2, gx + 5, gy + 3, varColor);
                GuiComponent.fill(guiGraphics, gx + 1, gy + 1, gx + 4, gy + 4, varColor);
                GuiComponent.fill(guiGraphics, gx + 2, gy + 2, gx + 3, gy + 3, 0xFFFFFFFF);
            } else if (variant.isRealistic()) {
                GuiComponent.fill(guiGraphics, xOffset + 1, yOffset + 12, xOffset + 4, yOffset + 15, varColor);
                GuiComponent.fill(guiGraphics, xOffset + 2, yOffset + 13, xOffset + 3, yOffset + 14, 0xFFFFFFFF);
            } else {
                GuiComponent.fill(guiGraphics, xOffset + 1, yOffset + 13, xOffset + 3, yOffset + 15, varColor);
            }
        }

        guiGraphics.popPose();
        return true;
    }
}
