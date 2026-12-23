package com.forthefishking.client.render;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.IItemDecorator;

import java.util.Optional;

public final class SpecimenItemDecorator implements IItemDecorator {

    @Override
    public boolean render(Font font, ItemStack stack, int xOffset, int yOffset, float blitOffset) {
        Optional<SpecimenData> dataOpt = FishSpecimenItem.getSpecimenData(stack);
        if (dataOpt.isEmpty()) {
            return false;
        }

        SpecimenData data = dataOpt.get();
        FishTier tier = data.tier();
        int accent = 0xFF000000 | (tier.colorRgb() & 0xFFFFFF);

        PoseStack poseStack = new PoseStack();
        poseStack.translate(0.0, 0.0, blitOffset + 200.0f);
        RenderSystem.disableDepthTest();

        // Top-left & bottom-right specimen corner L-brackets
        GuiComponent.fill(poseStack, xOffset, yOffset, xOffset + 4, yOffset + 1, accent);
        GuiComponent.fill(poseStack, xOffset, yOffset, xOffset + 1, yOffset + 4, accent);

        GuiComponent.fill(poseStack, xOffset + 12, yOffset + 15, xOffset + 16, yOffset + 16, accent);
        GuiComponent.fill(poseStack, xOffset + 15, yOffset + 12, xOffset + 16, yOffset + 16, accent);

        if (tier.isFishKing()) {
            int cx = xOffset + 10;
            int cy = yOffset + 1;
            int crownDark = 0xFF9E6800;
            int crownGold = 0xFFFFD84A;
            GuiComponent.fill(poseStack, cx, cy + 2, cx + 5, cy + 3, crownDark);
            GuiComponent.fill(poseStack, cx, cy + 1, cx + 5, cy + 2, crownGold);
            GuiComponent.fill(poseStack, cx, cy, cx + 1, cy + 1, crownGold);
            GuiComponent.fill(poseStack, cx + 2, cy, cx + 3, cy + 1, crownGold);
            GuiComponent.fill(poseStack, cx + 4, cy, cx + 5, cy + 1, crownGold);
        } else if (data.isPersonalRecord()) {
            GuiComponent.fill(poseStack, xOffset + 12, yOffset + 1, xOffset + 15, yOffset + 4, 0xFFFFD23F);
            GuiComponent.fill(poseStack, xOffset + 13, yOffset + 2, xOffset + 14, yOffset + 3, 0xFFFFFFFF);
        }

        FishVariant variant = data.variant();
        if (variant.isVariant()) {
            int varColor = 0xFF000000 | (variant.colorRgb() & 0xFFFFFF);
            if (variant.isFantasy()) {
                int gx = xOffset + 1;
                int gy = yOffset + 10;
                GuiComponent.fill(poseStack, gx + 1, gy, gx + 4, gy + 5, 0xCC181020);
                GuiComponent.fill(poseStack, gx, gy + 1, gx + 5, gy + 4, 0xCC181020);
                GuiComponent.fill(poseStack, gx + 2, gy, gx + 3, gy + 5, varColor);
                GuiComponent.fill(poseStack, gx, gy + 2, gx + 5, gy + 3, varColor);
                GuiComponent.fill(poseStack, gx + 1, gy + 1, gx + 4, gy + 4, varColor);
                GuiComponent.fill(poseStack, gx + 2, gy + 2, gx + 3, gy + 3, 0xFFFFFFFF);
            } else if (variant.isRealistic()) {
                GuiComponent.fill(poseStack, xOffset + 1, yOffset + 12, xOffset + 4, yOffset + 15, varColor);
                GuiComponent.fill(poseStack, xOffset + 2, yOffset + 13, xOffset + 3, yOffset + 14, 0xFFFFFFFF);
            } else {
                GuiComponent.fill(poseStack, xOffset + 1, yOffset + 13, xOffset + 3, yOffset + 15, varColor);
            }
        }

        RenderSystem.enableDepthTest();
        return true;
    }
}
