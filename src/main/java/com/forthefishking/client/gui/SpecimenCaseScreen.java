package com.forthefishking.client.gui;

import com.forthefishking.menu.SpecimenCaseMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * Pure-code warm oak & brass container screen for {@link SpecimenCaseMenu}.
 * Explicitly draws every slot frame and section label cleanly with zero external GUI texture dependencies.
 */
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
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = this.leftPos;
        int y = this.topPos;

        // Outer dark oak frame & warm wood body
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xFF2B2017);
        graphics.renderOutline(x, y, imageWidth, imageHeight, 0xFF75553A);
        graphics.fill(x + 3, y + 3, x + imageWidth - 3, y + imageHeight - 3, 0xFF3A2C20);

        // Top brass accent header strip
        graphics.fill(x + 3, y + 3, x + imageWidth - 3, y + 15, 0xFF4C3929);
        graphics.fill(x + 3, y + 15, x + imageWidth - 3, y + 16, 0xFF9C7948);

        // Draw crisp recessed 18x18 frames for every slot in the container
        for (int i = 0; i < this.menu.slots.size(); i++) {
            Slot slot = this.menu.slots.get(i);
            int sx = x + slot.x - 1;
            int sy = y + slot.y - 1;
            boolean isSpecimenSlot = i < SpecimenCaseMenu.CASE_SLOTS;
            int fillColor = isSpecimenSlot ? 0xFF231A13 : 0xFF2B2520;
            int borderColor = isSpecimenSlot ? 0xFF7D6040 : 0xFF5A4E45;
            graphics.fill(sx, sy, sx + 18, sy + 18, fillColor);
            graphics.renderOutline(sx, sy, 18, 18, borderColor);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(this.font, this.title, this.titleLabelX, this.titleLabelY, 0xFFE8C87A, true);
        graphics.drawString(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY, 0xFFCCB89E, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
