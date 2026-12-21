package com.forthefishking.client.gui;

import com.forthefishking.client.ModKeyMappings;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.fishing.CatchDecision;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.network.C2SCatchDecisionPayload;
import com.forthefishking.network.S2CBiteHintPayload;
import com.forthefishking.network.S2CPendingCatchPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/**
 * Non-blocking floating HUD card for catch decisions ([Y] Keep Specimen / [N] Fillet into Bag)
 * plus a lightweight bite-hint pulse banner above the hotbar.
 * Never locks the mouse or obscures combat vision.
 */
public final class CatchDecisionHud {
    private static final int CARD_WIDTH = 196;
    private static final int CARD_HEIGHT = 76;
    private static final int BITE_HINT_DURATION_TICKS = 36;

    private static ActiveCard activeCard;
    private static ActiveBiteHint activeBiteHint;

    private static final class ActiveCard {
        final UUID catchId;
        final SpecimenData data;
        final ItemStack previewStack;
        final int totalTicks;
        int remainingTicks;
        int ageTicks;

        ActiveCard(UUID catchId, SpecimenData data, int totalTicks) {
            this.catchId = catchId;
            this.data = data;
            this.totalTicks = Math.max(1, totalTicks);
            this.remainingTicks = this.totalTicks;
            this.previewStack = BuiltInRegistries.ITEM.getOptional(data.sourceItem())
                    .map(ItemStack::new)
                    .orElse(ItemStack.EMPTY);
        }
    }

    private static final class ActiveBiteHint {
        final FishTier tier;
        int remainingTicks;

        ActiveBiteHint(FishTier tier) {
            this.tier = tier;
            this.remainingTicks = BITE_HINT_DURATION_TICKS;
        }
    }

    private CatchDecisionHud() {}

    public static void onPendingCatchReceived(S2CPendingCatchPayload payload) {
        ModClientConfig.CatchDecisionMode mode = ModClientConfig.CATCH_DECISION_MODE.get();
        CatchDecisionPolicy.Action action = CatchDecisionPolicy.evaluate(mode, payload.specimenData());

        switch (action) {
            case AUTO_KEEP_SPECIMEN -> {
                PacketDistributor.sendToServer(new C2SCatchDecisionPayload(payload.catchId(), CatchDecision.KEEP_SPECIMEN));
                showActionBarNotice(Component.translatable(
                        "hud.forthefishking.auto_kept",
                        payload.specimenData().tier().displayName(),
                        FishSpecimenItem.resolveFishDisplayName(payload.specimenData().sourceItem()),
                        payload.specimenData().formattedLength()
                ).withStyle(ChatFormatting.GOLD));
                activeCard = null;
            }
            case AUTO_FILLET -> {
                PacketDistributor.sendToServer(new C2SCatchDecisionPayload(payload.catchId(), CatchDecision.FILLET));
                showActionBarNotice(Component.translatable(
                        "hud.forthefishking.auto_filleted",
                        payload.specimenData().tier().displayName(),
                        FishSpecimenItem.resolveFishDisplayName(payload.specimenData().sourceItem()),
                        payload.specimenData().formattedLength()
                ).withStyle(ChatFormatting.GRAY));
                activeCard = null;
            }
            case PROMPT -> {
                activeCard = new ActiveCard(payload.catchId(), payload.specimenData(), payload.timeoutTicks());
            }
        }
    }

    public static void onBiteHintReceived(S2CBiteHintPayload payload) {
        activeBiteHint = new ActiveBiteHint(payload.tier());
    }

    public static void clear() {
        activeCard = null;
        activeBiteHint = null;
    }

    public static void onClientTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }

        if (activeBiteHint != null) {
            activeBiteHint.remainingTicks--;
            if (activeBiteHint.remainingTicks <= 0) {
                activeBiteHint = null;
            }
        }

        if (activeCard == null) {
            return;
        }

        activeCard.ageTicks++;
        activeCard.remainingTicks--;

        // Only accept hotkeys when no GUI screen (chat/inventory/menu) is open
        if (mc.screen == null) {
            if (ModKeyMappings.KEEP_SPECIMEN.consumeClick()) {
                submitDecision(CatchDecision.KEEP_SPECIMEN);
                return;
            }
            if (ModKeyMappings.FILLET_FISH.consumeClick()) {
                submitDecision(CatchDecision.FILLET);
                return;
            }
        } else {
            // Drain stray key clicks while a screen is open so closing chat doesn't immediately trigger a choice
            while (ModKeyMappings.KEEP_SPECIMEN.consumeClick()) {}
            while (ModKeyMappings.FILLET_FISH.consumeClick()) {}
        }

        if (activeCard.remainingTicks <= 0) {
            activeCard = null;
        }
    }

    private static void submitDecision(CatchDecision decision) {
        ActiveCard card = activeCard;
        if (card == null) {
            return;
        }
        activeCard = null;
        PacketDistributor.sendToServer(new C2SCatchDecisionPayload(card.catchId, decision));

        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            if (decision == CatchDecision.KEEP_SPECIMEN) {
                mc.player.playSound(SoundEvents.ITEM_FRAME_ADD_ITEM, 0.7f, 1.15f);
                showActionBarNotice(Component.translatable("hud.forthefishking.kept_notice",
                        FishSpecimenItem.resolveFishDisplayName(card.data.sourceItem()))
                        .withStyle(card.data.tier().chatFormatting()));
            } else {
                mc.player.playSound(SoundEvents.ITEM_PICKUP, 0.55f, 1.1f);
                showActionBarNotice(Component.translatable("hud.forthefishking.filleted_notice",
                        FishSpecimenItem.resolveFishDisplayName(card.data.sourceItem()))
                        .withStyle(ChatFormatting.GRAY));
            }
        }
    }

    private static void showActionBarNotice(Component message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.displayClientMessage(message, true);
        }
    }

    public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            return;
        }

        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        renderBiteHintBanner(graphics, mc.font, partialTick);
        renderDecisionCard(graphics, mc.font, partialTick);
    }

    private static void renderBiteHintBanner(GuiGraphics graphics, Font font, float partialTick) {
        ActiveBiteHint hint = activeBiteHint;
        if (hint == null) {
            return;
        }

        float remaining = Math.max(0.0f, hint.remainingTicks - partialTick);
        float alpha = Mth.clamp(remaining / 10.0f, 0.0f, 1.0f);
        int alphaInt = (int) (alpha * 255.0f);
        if (alphaInt < 8) {
            return;
        }

        String key = switch (hint.tier) {
            case FISH_KING -> "hud.forthefishking.bite_hint.fish_king";
            case GIANT -> "hud.forthefishking.bite_hint.giant";
            default -> "hud.forthefishking.bite_hint.large";
        };
        Component text = Component.translatable(key).withStyle(hint.tier.chatFormatting(), ChatFormatting.BOLD);

        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();
        int textW = font.width(text);
        int x = (screenW - textW) / 2;
        int y = screenH - 72;

        int bgAlpha = (int) (alpha * 160.0f);
        int bgColor = (bgAlpha << 24) | 0x1A130D;
        int borderColor = (alphaInt << 24) | (hint.tier.colorRgb() & 0xFFFFFF);

        graphics.fill(x - 8, y - 4, x + textW + 8, y + font.lineHeight + 4, bgColor);
        graphics.renderOutline(x - 8, y - 4, textW + 16, font.lineHeight + 8, borderColor);
        graphics.drawString(font, text, x, y, (alphaInt << 24) | (hint.tier.colorRgb() & 0xFFFFFF), true);
    }

    private static void renderDecisionCard(GuiGraphics graphics, Font font, float partialTick) {
        ActiveCard card = activeCard;
        if (card == null) {
            return;
        }

        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();

        // Smooth 6-tick slide-in from the right edge
        float slideProgress = Mth.clamp((card.ageTicks + partialTick) / 6.0f, 0.0f, 1.0f);
        float easeOut = 1.0f - (1.0f - slideProgress) * (1.0f - slideProgress);
        int slideOffset = (int) ((1.0f - easeOut) * (CARD_WIDTH + 16));

        int x = screenW - CARD_WIDTH - 12 + slideOffset;
        int y = screenH - CARD_HEIGHT - 44;

        FishTier tier = card.data.tier();
        int accentColor = 0xFF000000 | (tier.colorRgb() & 0xFFFFFF);

        // Dark warm wood-plank card backdrop + accent border
        graphics.fill(x, y, x + CARD_WIDTH, y + CARD_HEIGHT, 0xDF1B1511);
        graphics.fill(x, y, x + 3, y + CARD_HEIGHT, accentColor);
        graphics.renderOutline(x, y, CARD_WIDTH, CARD_HEIGHT, 0xCC5C4633);

        // Fish icon frame
        int iconX = x + 9;
        int iconY = y + 10;
        graphics.fill(iconX - 2, iconY - 2, iconX + 18, iconY + 18, 0xAA2E231B);
        graphics.renderOutline(iconX - 2, iconY - 2, 20, 20, accentColor);
        if (!card.previewStack.isEmpty()) {
            graphics.renderItem(card.previewStack, iconX, iconY);
        }

        // Title line: [Tier] Fish Name (+ record star)
        int textX = x + 34;
        Component fishName = FishSpecimenItem.resolveFishDisplayName(card.data.sourceItem());
        Component title = Component.literal("[")
                .append(tier.displayName())
                .append("] ")
                .append(fishName.copy().withStyle(ChatFormatting.WHITE));
        graphics.drawString(font, title, textX, y + 8, 0xFFFFFF, true);

        if (card.data.isPersonalRecord()) {
            Component badge = Component.translatable("hud.forthefishking.new_record")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            int badgeW = font.width(badge);
            graphics.drawString(font, badge, x + CARD_WIDTH - badgeW - 6, y + 8, 0xFFAA00, true);
        }

        // Measurements line
        Component stats = Component.translatable(
                "hud.forthefishking.stats_line",
                card.data.formattedLength(),
                card.data.formattedWeight()
        ).withStyle(ChatFormatting.GRAY);
        graphics.drawString(font, stats, textX, y + 21, 0xCCCCCC, false);

        // Action pills: [Y] Make Specimen   [N] Fillet into Bag
        Component keepKey = ModKeyMappings.KEEP_SPECIMEN.getTranslatedKeyMessage();
        Component filletKey = ModKeyMappings.FILLET_FISH.getTranslatedKeyMessage();

        Component keepLabel = Component.translatable("hud.forthefishking.action.keep", keepKey);
        Component filletLabel = Component.translatable("hud.forthefishking.action.fillet", filletKey);

        int btnY = y + 38;
        int btnH = 16;
        int halfW = (CARD_WIDTH - 18) / 2;

        // Keep Specimen pill
        int keepX = x + 7;
        graphics.fill(keepX, btnY, keepX + halfW, btnY + btnH, 0xCC264A2B);
        graphics.renderOutline(keepX, btnY, halfW, btnH, 0xFF59B368);
        graphics.drawCenteredString(font, keepLabel, keepX + halfW / 2, btnY + 4, 0xE8FFE8);

        // Fillet pill
        int filletX = keepX + halfW + 4;
        graphics.fill(filletX, btnY, filletX + halfW, btnY + btnH, 0xCC333338);
        graphics.renderOutline(filletX, btnY, halfW, btnH, 0xFF7A7A85);
        graphics.drawCenteredString(font, filletLabel, filletX + halfW / 2, btnY + 4, 0xDCDCE4);

        // Hint sub-line + countdown progress bar
        float fraction = Mth.clamp((card.remainingTicks - partialTick) / (float) card.totalTicks, 0.0f, 1.0f);
        int secondsLeft = Math.max(1, (int) Math.ceil(card.remainingTicks / 20.0));
        Component timerText = Component.translatable("hud.forthefishking.timeout_hint", secondsLeft)
                .withStyle(ChatFormatting.DARK_GRAY);
        graphics.drawString(font, timerText, x + 8, y + 58, 0xAAAAAA, false);

        int barX = x + 3;
        int barY = y + CARD_HEIGHT - 4;
        int barTotalW = CARD_WIDTH - 6;
        int barFillW = Math.max(0, Math.round(barTotalW * fraction));
        int barColor = fraction < 0.25f ? 0xFFE05252 : (tier.isFishKing() ? 0xFFFFC83D : 0xFF59B368);

        graphics.fill(barX, barY, barX + barTotalW, barY + 3, 0x88101010);
        if (barFillW > 0) {
            graphics.fill(barX, barY, barX + barFillW, barY + 3, barColor);
        }
    }
}
