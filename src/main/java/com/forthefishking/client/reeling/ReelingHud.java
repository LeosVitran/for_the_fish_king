package com.forthefishking.client.reeling;

import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.fishing.reeling.FishBehaviorState;
import com.forthefishking.fishing.reeling.ReelingOutcome;
import com.forthefishking.fishing.reeling.ReelingPhysics;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;
import com.forthefishking.client.gui.LegacyGui;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.Locale;

/**
 * Minimal, non-intrusive HUD overlay for 3D line-tension reeling.
 * Keeps the player's eyes focused on the 3D water and tension line while giving crisp
 * feedback for tension zone, distance limit, directional counter-pulling, and snap warnings.
 */
public final class ReelingHud {
    private static final int BAR_WIDTH = 120;
    private static final int BAR_HEIGHT = 5;

    private ReelingHud() {}

    public static void render(ForgeGui gui, PoseStack graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) {
            return;
        }

        int screenW = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int screenH = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        Font font = mc.font;

        // 1. Outcome banner (line snap / escape) always renders briefly even in NONE_3D_ONLY mode
        ReelingOutcome outcome = ClientReelingState.getOutcomeBanner();
        if (outcome != null && !ClientReelingState.isLocalPlayerReeling()) {
            renderOutcomeBanner(graphics, font, screenW, screenH, outcome);
            return;
        }

        if (!ClientReelingState.isLocalPlayerReeling()) {
            return;
        }

        ModClientConfig.ReelingHudStyle style = ModClientConfig.REELING_HUD_STYLE.get();
        if (style == ModClientConfig.ReelingHudStyle.NONE_3D_ONLY) {
            return;
        }

        float tension = Mth.clamp(ClientReelingState.getDisplayTension(partialTick), 0.0f, 1.0f);
        float overstress = ClientReelingState.getOverstressRatio();
        float distance = ClientReelingState.getDisplayDistance();
        float maxDist = ClientReelingState.getMaxDistance();
        FishBehaviorState behavior = ClientReelingState.getBehaviorState();
        int lateralSign = ClientReelingState.getLateralSign();
        float counterBonus = ClientReelingState.getCounterBonus();
        int ticks = ClientReelingState.getActiveTicks();

        int cx = screenW / 2;
        int barX = cx - BAR_WIDTH / 2;
        int barY = screenH / 2 + 18;

        // Subtle pulse shake in the red danger zone
        if (tension >= ReelingPhysics.RED_THRESHOLD) {
            int shake = (int) Math.round(Math.sin((ticks + partialTick) * 2.2) * (1.0 + overstress * 2.0));
            barX += shake;
        }

        // Background + border
        int borderColor = tension >= ReelingPhysics.RED_THRESHOLD
                ? ((ticks % 4 < 2) ? 0xFFFF3030 : 0xFFFFB0B0)
                : (tension >= ReelingPhysics.YELLOW_THRESHOLD ? 0xCCFFCC33 : 0x99CBD8E6);
        GuiComponent.fill(graphics, barX - 1, barY - 1, barX + BAR_WIDTH + 1, barY + BAR_HEIGHT + 1, borderColor);
        GuiComponent.fill(graphics, barX, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT, 0xCC12161E);

        // Subtle zone backdrop ticks (50% yellow mark, 80% red mark)
        int yellowX = barX + Math.round(BAR_WIDTH * ReelingPhysics.YELLOW_THRESHOLD);
        int redX = barX + Math.round(BAR_WIDTH * ReelingPhysics.RED_THRESHOLD);
        GuiComponent.fill(graphics, yellowX, barY, redX, barY + BAR_HEIGHT, 0x33FFCC33);
        GuiComponent.fill(graphics, redX, barY, barX + BAR_WIDTH, barY + BAR_HEIGHT, 0x44FF3333);

        // Active tension fill
        int fillW = Math.round(BAR_WIDTH * tension);
        int fillColor = pickTensionFillColor(tension);
        if (fillW > 0) {
            GuiComponent.fill(graphics, barX, barY, barX + fillW, barY + BAR_HEIGHT, fillColor);
        }

        // Crisp zone dividers & marker
        GuiComponent.fill(graphics, yellowX, barY - 1, yellowX + 1, barY + BAR_HEIGHT + 1, 0xAAFFE066);
        GuiComponent.fill(graphics, redX, barY - 1, redX + 1, barY + BAR_HEIGHT + 1, 0xCCFF5555);
        int markerX = Mth.clamp(barX + fillW, barX, barX + BAR_WIDTH - 1);
        GuiComponent.fill(graphics, markerX, barY - 2, markerX + 2, barY + BAR_HEIGHT + 2, 0xFFFFFFFF);

        // Distance readout right below the bar (turns red & flashes above 80% max distance)
        String distStr = String.format(Locale.ROOT, "%.1fm / %.0fm", distance, maxDist);
        boolean nearEscape = distance >= maxDist * 0.80f;
        int distColor = nearEscape
                ? ((ticks % 6 < 3) ? 0xFFFF4444 : 0xFFFFCCCC)
                : 0xFFE6EDF5;
        int nextY = barY + BAR_HEIGHT + 4;

        // Show slim cyan stamina micro-bar for Large+ fish (and always in DETAILED mode) so anglers feel the attrition duel
        boolean showStaminaBar = style == ModClientConfig.ReelingHudStyle.DETAILED
                || ClientReelingState.getTier().isLargeOrAbove();
        if (showStaminaBar) {
            float staminaRatio = Mth.clamp(ClientReelingState.getDisplayStaminaRatio(), 0.0f, 1.0f);
            int stamH = style == ModClientConfig.ReelingHudStyle.DETAILED ? 3 : 2;
            int stamY = barY + BAR_HEIGHT + 3;
            GuiComponent.fill(graphics, barX, stamY, barX + BAR_WIDTH, stamY + stamH, 0x99101820);
            int stamW = Math.round(BAR_WIDTH * staminaRatio);
            if (stamW > 0) {
                int stamColor = (behavior == FishBehaviorState.THRASHING) ? 0xFF7CE8FF : 0xFF4CD6E8;
                GuiComponent.fill(graphics, barX, stamY, barX + stamW, stamY + stamH, stamColor);
            }
            nextY = stamY + stamH + 3;
        }

        GuiComponent.drawCenteredString(graphics, font, Component.literal(distStr), cx, nextY, distColor);

        // Directional counter-pull arrow on the opposite side of the fish's lateral run
        if (lateralSign != 0 && (behavior == FishBehaviorState.PULLING || behavior == FishBehaviorState.THRASHING)) {
            boolean countered = counterBonus >= 0.35f;
            int arrowColor = countered ? 0xFF55FF88 : (behavior == FishBehaviorState.THRASHING ? 0xFFFF5555 : 0xFFFFD866);
            // Fish pulls right (+1) -> guide player to pull LEFT; fish pulls left (-1) -> guide RIGHT
            Component guide = lateralSign > 0
                    ? Component.translatable("hud.forthefishking.reeling.counter_left")
                    : Component.translatable("hud.forthefishking.reeling.counter_right");
            int guideW = font.width(guide);
            int guideY = barY - 2;
            int guideX = lateralSign > 0 ? (barX - 8 - guideW) : (barX + BAR_WIDTH + 8);
            LegacyGui.drawString(graphics, font, guide, guideX, guideY, arrowColor, true);
        }

        // Urgent action cue in red-line or detailed phase status
        if (tension >= ReelingPhysics.RED_THRESHOLD) {
            Component warn = Component.translatable("hud.forthefishking.reeling.release_warning")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD);
            int warnColor = (ticks % 4 < 2) ? 0xFFFF3B3B : 0xFFFFD0D0;
            GuiComponent.drawCenteredString(graphics, font, warn, cx, nextY + 11, warnColor);
        } else if (style == ModClientConfig.ReelingHudStyle.DETAILED) {
            Component stateLabel = switch (behavior) {
                case RESTING -> Component.translatable("hud.forthefishking.reeling.state.resting").withStyle(ChatFormatting.WHITE);
                case PULLING -> Component.translatable("hud.forthefishking.reeling.state.pulling").withStyle(ChatFormatting.YELLOW);
                case THRASHING -> Component.translatable("hud.forthefishking.reeling.state.thrashing").withStyle(ChatFormatting.RED);
                case EXHAUSTED -> Component.translatable("hud.forthefishking.reeling.state.exhausted").withStyle(ChatFormatting.AQUA);
            };
            GuiComponent.drawCenteredString(graphics, font, stateLabel, cx, nextY + 11, 0xFFE6EDF5);
        }
    }

    private static void renderOutcomeBanner(
            PoseStack graphics,
            Font font,
            int screenW,
            int screenH,
            ReelingOutcome outcome
    ) {
        float alpha = ClientReelingState.getOutcomeBannerAlpha();
        int a = Mth.clamp((int) (alpha * 255.0f), 16, 255);
        FishTier tier = ClientReelingState.getOutcomeBannerTier();

        Component msg;
        int rgb;
        if (outcome == ReelingOutcome.SNAPPED) {
            msg = (tier != null && tier.isLargeOrAbove())
                    ? Component.translatable("hud.forthefishking.reeling.snapped_big")
                    : Component.translatable("hud.forthefishking.reeling.snapped");
            rgb = 0xFF4B4B;
        } else {
            msg = Component.translatable("hud.forthefishking.reeling.escaped");
            rgb = 0xFFAA44;
        }

        int cx = screenW / 2;
        int cy = screenH / 2 + 22;
        int w = font.width(msg) + 14;
        int bgAlpha = Mth.clamp((int) (alpha * 165.0f), 8, 165);
        GuiComponent.fill(graphics, cx - w / 2, cy - 3, cx + w / 2, cy + 11, (bgAlpha << 24) | 0x161214);
        GuiComponent.drawCenteredString(graphics, font, msg, cx, cy, (a << 24) | rgb);
    }

    private static int pickTensionFillColor(float tension) {
        if (tension < ReelingPhysics.YELLOW_THRESHOLD) {
            return 0xFFE8F4FF;
        }
        if (tension < ReelingPhysics.RED_THRESHOLD) {
            return 0xFFFFCC33;
        }
        return 0xFFFF2B2B;
    }
}
