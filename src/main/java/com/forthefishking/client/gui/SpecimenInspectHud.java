package com.forthefishking.client.gui;

import com.forthefishking.compat.CompatHooks;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.entity.SpecimenMountEntity;
import com.forthefishking.item.FishSpecimenItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.Optional;

public final class SpecimenInspectHud {
    private static SpecimenMountEntity lastTarget;
    private static float fadeProgress = 0.0f;

    private SpecimenInspectHud() {}

    public static void clear() {
        lastTarget = null;
        fadeProgress = 0.0f;
    }

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }

        if (mc.crosshairPickEntity instanceof SpecimenMountEntity mount && mount.isAlive()) {
            lastTarget = mount;
            fadeProgress = Math.min(1.0f, fadeProgress + 0.25f);
        } else {
            fadeProgress = Math.max(0.0f, fadeProgress - 0.25f);
            if (fadeProgress <= 0.0f) {
                lastTarget = null;
            }
        }
    }

    public static void render(ForgeGui gui, PoseStack poseStack, float partialTick, int screenW, int screenH) {
        if (!ModClientConfig.ENABLE_INSPECT_HUD.get()) {
            return;
        }
        if (ModClientConfig.HIDE_INSPECT_HUD_WHEN_JADE_PRESENT.get() && CompatHooks.isAnyTooltipOverlayModLoaded()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || lastTarget == null || fadeProgress <= 0.02f) {
            return;
        }

        int alpha = (int) (Mth.clamp(fadeProgress, 0.0f, 1.0f) * 255.0f);
        if (alpha < 10) {
            return;
        }

        Optional<SpecimenData> dataOpt = lastTarget.getSpecimenData();
        if (dataOpt.isEmpty()) {
            renderEmptyMountHint(poseStack, mc.font, alpha, screenW, screenH);
        } else {
            renderSpecimenCard(poseStack, mc.font, dataOpt.get(), alpha, screenW, screenH);
        }
    }

    private static void renderEmptyMountHint(PoseStack poseStack, Font font, int alpha, int screenW, int screenH) {
        String mountItemKey = "item.forthefishking." + lastTarget.getMountMaterial().itemId();
        Component title = Component.translatable(mountItemKey).withStyle(ChatFormatting.GOLD);
        Component hint = Component.translatable("hud.forthefishking.inspect.empty_hint").withStyle(ChatFormatting.GRAY);

        int width = Math.max(font.width(title), font.width(hint)) + 16;
        int height = 30;
        int x = (screenW - width) / 2;
        int y = (screenH / 2) + 14;

        int bgAlpha = (alpha * 210) / 255;
        GuiComponent.fill(poseStack, x, y, x + width, y + height, (bgAlpha << 24) | 0x1D1611);
        CatchDecisionHud.drawOutline(poseStack, x, y, width, height, (alpha << 24) | 0x6B5139);

        GuiComponent.drawCenteredString(poseStack, font, title, x + width / 2, y + 5, (alpha << 24) | 0xFFDDAA);
        GuiComponent.drawCenteredString(poseStack, font, hint, x + width / 2, y + 17, (alpha << 24) | 0xBBBBBB);
    }

    private static void renderSpecimenCard(PoseStack poseStack, Font font, SpecimenData data, int alpha, int screenW, int screenH) {
        FishTier tier = data.tier();
        Component fishName = FishSpecimenItem.resolveFishDisplayName(data.sourceItem());

        Component titleLine = (tier.isFishKing() ? Component.literal("★ ") : Component.empty())
                .append(Component.literal("["))
                .append(tier.displayName())
                .append(Component.literal("] "))
                .append(data.variant().isVariant()
                        ? data.variant().displayName().append(Component.literal(" "))
                        : Component.empty())
                .append(fishName.copy().withStyle(ChatFormatting.WHITE));
        if (data.isPersonalRecord()) {
            titleLine = titleLine.copy()
                    .append(Component.literal(" "))
                    .append(Component.translatable("hud.forthefishking.inspect.record_star")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }

        Component measureLine = Component.translatable(
                "hud.forthefishking.inspect.measurements",
                Component.literal(data.formattedLength()).withStyle(ChatFormatting.WHITE),
                Component.literal(data.formattedWeight()).withStyle(ChatFormatting.WHITE)
        ).withStyle(ChatFormatting.GRAY);

        Component biomeName = Component.translatable("biome." + data.biomeId().getNamespace() + "." + data.biomeId().getPath());
        String catcherDisplay = data.catcherName().isEmpty() ? "?" : data.catcherName();
        Component metaLine = Component.translatable(
                "hud.forthefishking.inspect.meta",
                Component.literal(catcherDisplay).withStyle(ChatFormatting.AQUA),
                biomeName.copy().withStyle(ChatFormatting.GREEN),
                Component.literal(String.valueOf(data.caughtGameDay())).withStyle(ChatFormatting.YELLOW)
        ).withStyle(ChatFormatting.GRAY);

        Component controlsLine = Component.translatable("hud.forthefishking.inspect.controls")
                .withStyle(ChatFormatting.DARK_GRAY);

        int contentW = Math.max(
                Math.max(font.width(titleLine), font.width(measureLine)),
                Math.max(font.width(metaLine), font.width(controlsLine))
        );
        int width = Math.max(150, contentW + 18);
        int height = 56;

        int x = (screenW - width) / 2;
        int y = (screenH / 2) + 14;

        int bgAlpha = (alpha * 220) / 255;
        int accentColor = (alpha << 24) | (tier.colorRgb() & 0xFFFFFF);
        int woodBorder = (alpha << 24) | 0x6D523A;

        GuiComponent.fill(poseStack, x, y, x + width, y + height, (bgAlpha << 24) | 0x1A1410);
        GuiComponent.fill(poseStack, x, y, x + width, y + 2, accentColor);
        CatchDecisionHud.drawOutline(poseStack, x, y, width, height, woodBorder);

        int textX = x + 9;
        font.drawShadow(poseStack, titleLine, textX, y + 6, (alpha << 24) | 0xFFFFFF);
        font.draw(poseStack, measureLine, textX, y + 19, (alpha << 24) | 0xDDDDDD);
        font.draw(poseStack, metaLine, textX, y + 31, (alpha << 24) | 0xCCCCCC);
        font.draw(poseStack, controlsLine, textX, y + 43, (alpha << 24) | 0x888888);
    }
}
