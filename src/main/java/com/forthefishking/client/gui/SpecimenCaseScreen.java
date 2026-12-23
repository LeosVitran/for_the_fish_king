package com.forthefishking.client.gui;

import com.forthefishking.menu.SpecimenCaseMenu;
import net.minecraft.client.gui.GuiGraphics;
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
    protected void renderBg(GuiGraphics guiGraphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        guiGraphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2B2017);
        guiGraphics.renderOutline(x, y, imageWidth, imageHeight, 0xFF75553A);
        guiGraphics.fill(x + 3, y + 3, x + imageWidth - 3, y + imageHeight - 3, 0xFF3A2C20);

        guiGraphics.fill(x + 3, y + 3, x + imageWidth - 3, y + 15, 0xFF4C3929);
        guiGraphics.fill(x + 3, y + 15, x + imageWidth - 3, y + 16, 0xFF9C7948);

        for (int i = 0; i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.slots.get(i);
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            boolean isSpecimenSlot = i < SpecimenCaseMenu.CASE_SLOTS;
            int fillColor = isSpecimenSlot ? 0xFF231A13 : 0xFF2B2520;
            int borderColor = isSpecimenSlot ? 0xFF7D6040 : 0xFF5A4E45;
            guiGraphics.fill(sx, sy, sx + 18, sy + 18, fillColor);
            guiGraphics.renderOutline(sx, sy, 18, 18, borderColor);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics guiGraphics, int mouseX, int mouseY) {
        guiGraphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFE8C87A, true);
        guiGraphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFFCCB89E, false);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics);
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        this.renderTooltip(guiGraphics, mouseX, mouseY);
    }
}
