package com.forthefishking.client.gui;

import com.forthefishking.menu.SpecimenCaseMenu;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

public class SpecimenCaseScreen extends AbstractContainerScreen<SpecimenCaseMenu> {

    public SpecimenCaseScreen(SpecimenCaseMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 176;
        this.imageHeight = 150;
        this.titleLabelX = 8;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 57;
    }

    @Override
    protected void renderBg(PoseStack poseStack, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        GuiComponent.fill(poseStack, x, y, x + imageWidth, y + imageHeight, 0xFF2B2017);
        CatchDecisionHud.drawOutline(poseStack, x, y, imageWidth, imageHeight, 0xFF75553A);
        GuiComponent.fill(poseStack, x + 3, y + 3, x + imageWidth - 3, y + imageHeight - 3, 0xFF3A2C20);

        GuiComponent.fill(poseStack, x + 3, y + 3, x + imageWidth - 3, y + 15, 0xFF4C3929);
        GuiComponent.fill(poseStack, x + 3, y + 15, x + imageWidth - 3, y + 16, 0xFF9C7948);

        for (int i = 0; i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.slots.get(i);
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            boolean isSpecimenSlot = i < SpecimenCaseMenu.CASE_SLOTS;
            int fillColor = isSpecimenSlot ? 0xFF231A13 : 0xFF2B2520;
            int borderColor = isSpecimenSlot ? 0xFF7D6040 : 0xFF5A4E45;
            GuiComponent.fill(poseStack, sx, sy, sx + 18, sy + 18, fillColor);
            CatchDecisionHud.drawOutline(poseStack, sx, sy, 18, 18, borderColor);
        }
    }

    @Override
    protected void renderLabels(PoseStack poseStack, int mouseX, int mouseY) {
        this.font.drawShadow(poseStack, this.title, this.titleLabelX, this.titleLabelY, 0xFFE8C87A);
        this.font.draw(poseStack, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFFCCB89E);
    }

    @Override
    public void render(PoseStack poseStack, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(poseStack);
        super.render(poseStack, mouseX, mouseY, partialTick);
        this.renderTooltip(poseStack, mouseX, mouseY);
    }
}
