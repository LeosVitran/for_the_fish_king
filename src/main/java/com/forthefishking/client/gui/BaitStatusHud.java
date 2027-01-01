package com.forthefishking.client.gui;

import com.forthefishking.client.reeling.ClientReelingState;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.item.TrophyBaitItem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;

import javax.annotation.Nullable;

/**
 * Compact fade-out HUD pill showing remaining trophy bait whenever the player
 * switches to a fishing rod or lands a fish.
 */
public final class BaitStatusHud {
    private static final int DISPLAY_DURATION_TICKS = 60; // 3.0 seconds
    private static final int FADE_IN_TICKS = 4;
    private static final int FADE_OUT_TICKS = 12;
    private static final int PILL_HEIGHT = 20;

    private static boolean trackerInitialized;
    private static boolean wasHoldingRod;
    private static int lastSelectedSlot = -1;
    private static int lastKnownTotalBait;

    @Nullable
    private static ActiveNotice activeNotice;

    private static final class ActiveNotice {
        TrophyBaitItem.BaitSummary summary;
        boolean depleted;
        final boolean fromCatch;
        final int initialCount;
        int remainingTicks;
        int ageTicks;

        ActiveNotice(TrophyBaitItem.BaitSummary summary, boolean depleted, boolean fromCatch, int initialCount) {
            this.summary = summary;
            this.depleted = depleted;
            this.fromCatch = fromCatch;
            this.initialCount = initialCount;
            this.remainingTicks = DISPLAY_DURATION_TICKS;
            this.ageTicks = 0;
        }
    }

    private BaitStatusHud() {}

    public static void clear() {
        trackerInitialized = false;
        wasHoldingRod = false;
        lastSelectedSlot = -1;
        lastKnownTotalBait = 0;
        activeNotice = null;
    }

    public static void dismiss() {
        activeNotice = null;
    }

    /**
     * Triggered when the player lands a fish (via {@code CatchDecisionHud.onPendingCatchReceived}).
     */
    public static void onFishCaught() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !isEnabled()) {
            return;
        }
        TrophyBaitItem.BaitSummary summary = TrophyBaitItem.summarizeBait(mc.player);
        int priorTotal = trackerInitialized ? lastKnownTotalBait : summary.totalCount();
        boolean depleted = !summary.hasBait() && priorTotal > 0;
        showNotice(summary, depleted, true, Math.max(priorTotal, summary.totalCount()));
        lastKnownTotalBait = summary.totalCount();
    }

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (mc.level == null || player == null) {
            clear();
            return;
        }

        boolean mainIsRod = isFishingRod(player.getMainHandItem());
        boolean offIsRod = isFishingRod(player.getOffhandItem());
        boolean holdingRod = mainIsRod || offIsRod;
        int selectedSlot = player.getInventory().selected;
        TrophyBaitItem.BaitSummary currentSummary = TrophyBaitItem.summarizeBait(player);

        if (!trackerInitialized) {
            trackerInitialized = true;
            wasHoldingRod = holdingRod;
            lastSelectedSlot = selectedSlot;
            lastKnownTotalBait = currentSummary.totalCount();
        } else {
            if (isEnabled() && shouldTriggerOnRodSwitch(wasHoldingRod, holdingRod, mainIsRod, lastSelectedSlot, selectedSlot)) {
                showNotice(currentSummary, false, false, currentSummary.totalCount());
            }
            wasHoldingRod = holdingRod;
            lastSelectedSlot = selectedSlot;
            lastKnownTotalBait = currentSummary.totalCount();
        }

        if (activeNotice != null) {
            // Keep count live in case an inventory slot packet lands on the next tick or the player picks up bait.
            activeNotice.summary = currentSummary;
            if (activeNotice.fromCatch && !currentSummary.hasBait() && activeNotice.initialCount > 0) {
                activeNotice.depleted = true;
            } else if (currentSummary.hasBait()) {
                activeNotice.depleted = false;
            }

            activeNotice.ageTicks++;
            activeNotice.remainingTicks--;
            if (activeNotice.remainingTicks <= 0) {
                activeNotice = null;
            }
        }
    }

    static boolean shouldTriggerOnRodSwitch(
            boolean prevHoldingRod,
            boolean nowHoldingRod,
            boolean mainHandIsRod,
            int prevSlot,
            int nowSlot
    ) {
        if (!nowHoldingRod) {
            return false;
        }
        return !prevHoldingRod || (mainHandIsRod && nowSlot != prevSlot);
    }

    static boolean isFishingRod(@Nullable ItemStack stack) {
        return stack != null && !stack.isEmpty()
                && (stack.canPerformAction(ItemAbilities.FISHING_ROD_CAST)
                || stack.getItem() instanceof FishingRodItem);
    }

    private static boolean isEnabled() {
        try {
            return ModClientConfig.ENABLE_BAIT_STATUS_HUD.get();
        } catch (IllegalStateException ignored) {
            return true;
        }
    }

    private static void showNotice(TrophyBaitItem.BaitSummary summary, boolean depleted, boolean fromCatch, int initialCount) {
        activeNotice = new ActiveNotice(summary, depleted, fromCatch, initialCount);
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null || !isEnabled()) {
            return;
        }
        if (ClientReelingState.isLocalPlayerReeling() || CatchDecisionHud.hasActiveBiteHint()) {
            activeNotice = null;
            return;
        }

        ActiveNotice notice = activeNotice;
        if (notice == null) {
            return;
        }

        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        float age = notice.ageTicks + partialTick;
        float remaining = Math.max(0.0f, notice.remainingTicks - partialTick);

        float fadeIn = Mth.clamp(age / FADE_IN_TICKS, 0.0f, 1.0f);
        float fadeOut = Mth.clamp(remaining / FADE_OUT_TICKS, 0.0f, 1.0f);
        float alpha = Math.min(fadeIn, fadeOut);
        int alphaInt = (int) (alpha * 255.0f);
        if (alphaInt < 8) {
            return;
        }

        Font font = mc.font;
        TrophyBaitItem.BaitSummary summary = notice.summary;
        boolean hasBait = summary.hasBait();

        Component text;
        int accentRgb;
        ItemStack iconStack = ItemStack.EMPTY;

        if (hasBait && summary.activeBait() != null) {
            iconStack = new ItemStack(summary.activeBait());
            boolean isRoyal = summary.activeBait().isFoil(iconStack);
            accentRgb = isRoyal ? 0xFFCC44 : 0x53C9E8;

            ChatFormatting nameColor = isRoyal ? ChatFormatting.GOLD : ChatFormatting.AQUA;
            ChatFormatting countColor = summary.activeCount() <= 1
                    ? ChatFormatting.RED
                    : (summary.activeCount() <= 3 ? ChatFormatting.GOLD : ChatFormatting.WHITE);

            Component baitName = iconStack.getHoverName().copy().withStyle(nameColor);
            Component countText = Component.literal(String.valueOf(summary.activeCount())).withStyle(countColor, ChatFormatting.BOLD);

            if (summary.hasMultipleTypes()) {
                text = Component.translatable(
                        "hud.forthefishking.bait.remaining_multi",
                        baitName,
                        countText,
                        Component.literal(String.valueOf(summary.totalCount())).withStyle(ChatFormatting.GRAY)
                ).withStyle(ChatFormatting.GRAY);
            } else {
                text = Component.translatable(
                        "hud.forthefishking.bait.remaining",
                        baitName,
                        countText
                ).withStyle(ChatFormatting.GRAY);
            }
        } else if (notice.depleted) {
            accentRgb = 0xE87A3A;
            text = Component.translatable("hud.forthefishking.bait.depleted")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
        } else {
            accentRgb = 0x7A7A88;
            text = Component.translatable("hud.forthefishking.bait.none")
                    .withStyle(ChatFormatting.GRAY);
        }

        int textW = font.width(text);
        int leftPad = hasBait ? 23 : 9;
        int rightPad = 9;
        int pillW = leftPad + textW + rightPad;

        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();
        int slideY = Math.round((1.0f - alpha) * 4.0f);
        int x = (screenW - pillW) / 2;
        int y = screenH - 92 + slideY;

        int bgAlpha = (int) (alpha * 190.0f);
        int bgColor = (bgAlpha << 24) | 0x1A130E;
        int borderColor = (alphaInt << 24) | (accentRgb & 0xFFFFFF);

        graphics.fill(x, y, x + pillW, y + PILL_HEIGHT, bgColor);
        graphics.fill(x, y, x + pillW, y + 2, borderColor);
        graphics.renderOutline(x, y, pillW, PILL_HEIGHT, borderColor);

        if (hasBait && !iconStack.isEmpty() && alpha >= 0.45f) {
            graphics.renderItem(iconStack, x + 4, y + 2);
        }

        graphics.drawString(font, text, x + leftPad, y + 6, (alphaInt << 24) | 0xFFFFFF, true);
    }
}
