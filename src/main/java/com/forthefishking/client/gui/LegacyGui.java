package com.forthefishking.client.gui;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;

public final class LegacyGui {
    private LegacyGui() {}

    public static void drawString(PoseStack pose, Font font, String text, int x, int y, int color, boolean shadow) {
        if (shadow) font.drawShadow(pose, text, x, y, color);
        else font.draw(pose, text, x, y, color);
    }

    public static void drawString(PoseStack pose, Font font, Component text, int x, int y, int color, boolean shadow) {
        if (shadow) font.drawShadow(pose, text, x, y, color);
        else font.draw(pose, text, x, y, color);
    }

    public static void drawWordWrap(PoseStack pose, Font font, FormattedText text, int x, int y, int width, int color) {
        for (var line : font.split(text, width)) {
            font.draw(pose, line, x, y, color);
            y += font.lineHeight;
        }
    }

    public static void drawOutline(PoseStack pose, int x, int y, int w, int h, int color) {
        GuiComponent.fill(pose, x, y, x + w, y + 1, color);
        GuiComponent.fill(pose, x, y + h - 1, x + w, y + h, color);
        GuiComponent.fill(pose, x, y + 1, x + 1, y + h - 1, color);
        GuiComponent.fill(pose, x + w - 1, y + 1, x + w, y + h - 1, color);
    }
}
