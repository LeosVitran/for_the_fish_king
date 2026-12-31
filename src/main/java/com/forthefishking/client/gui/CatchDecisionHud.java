package com.forthefishking.client.gui;

import com.forthefishking.client.ModKeyMappings;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.fishing.CatchDecision;
import com.forthefishking.fishing.PendingCatchManager;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.network.C2SCatchDecisionPayload;
import com.forthefishking.network.S2CBiteHintPayload;
import com.forthefishking.network.S2CPendingCatchPayload;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/**
 * Prominent top-center catch decision banner supporting both instant one-tap hotkey ({@code K}, rebindable)
 * and clickable chat / HUD buttons (press {@code T} to click), or simply keep fishing to auto-fillet.
 */
public final class CatchDecisionHud {
    private static final int CARD_WIDTH_TWO = 236;
    private static final int CARD_WIDTH_THREE = 286;
    private static final int CARD_HEIGHT = 78;
    private static final int BITE_HINT_DURATION_TICKS = 36;

    private static ActiveCard activeCard;
    private static ActiveBiteHint activeBiteHint;

    // Cached screen-space button bounds for direct mouse click while ChatScreen is open
    private static int keepBtnX, keepBtnY, keepBtnW, keepBtnH;
    private static int liveBtnX, liveBtnY, liveBtnW, liveBtnH;
    private static int filletBtnX, filletBtnY, filletBtnW, filletBtnH;
    private static boolean liveButtonVisible;
    private static boolean buttonsVisible;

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
            this.previewStack = FishSpecimenItem.createStack(data);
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

    public static void registerClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(
                Commands.literal("ftfk_decide")
                        .then(Commands.argument("catch_id", StringArgumentType.word())
                                .then(Commands.argument("choice", StringArgumentType.word())
                                        .executes(ctx -> {
                                            String rawUuid = StringArgumentType.getString(ctx, "catch_id");
                                            String choice = StringArgumentType.getString(ctx, "choice");
                                            try {
                                                UUID id = UUID.fromString(rawUuid);
                                                CatchDecision decision;
                                                if ("keep".equalsIgnoreCase(choice)) {
                                                    decision = CatchDecision.KEEP_SPECIMEN;
                                                } else if ("live".equalsIgnoreCase(choice)) {
                                                    decision = CatchDecision.KEEP_LIVE;
                                                } else {
                                                    decision = CatchDecision.FILLET;
                                                }
                                                submitDecisionById(id, decision, true);
                                                return 1;
                                            } catch (IllegalArgumentException ignored) {
                                                return 0;
                                            }
                                        })))
        );
    }

    private static boolean canCaptureLiveLocally() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return false;
        }
        boolean enabled = true;
        boolean allowBucket = true;
        try {
            enabled = ModServerConfig.ENABLE_LIVE_CAPTURE.get();
            allowBucket = ModServerConfig.ALLOW_WATER_BUCKET_LIVE_CAPTURE.get();
        } catch (IllegalStateException ignored) {
            // Config not loaded yet on early tick; fall back to defaults
        }
        return enabled && PendingCatchManager.hasLiveContainer(mc.player, allowBucket);
    }

    public static void onPendingCatchReceived(S2CPendingCatchPayload payload) {
        ModClientConfig.CatchDecisionMode mode = ModClientConfig.CATCH_DECISION_MODE.get();
        boolean canLive = canCaptureLiveLocally();
        boolean autoLiveNatural = ModClientConfig.AUTO_KEEP_LIVE_NATURAL_VARIANTS.get();
        boolean autoLiveFantasy = ModClientConfig.AUTO_KEEP_LIVE_FANTASY_VARIANTS.get();
        CatchDecisionPolicy.Action action = CatchDecisionPolicy.evaluate(
                mode, payload.specimenData(), canLive, autoLiveNatural, autoLiveFantasy
        );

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
            case AUTO_KEEP_LIVE -> {
                PacketDistributor.sendToServer(new C2SCatchDecisionPayload(payload.catchId(), CatchDecision.KEEP_LIVE));
                showActionBarNotice(Component.translatable(
                        "hud.forthefishking.auto_kept_live",
                        payload.specimenData().tier().displayName(),
                        FishSpecimenItem.resolveFishDisplayName(payload.specimenData().sourceItem()),
                        payload.specimenData().formattedLength()
                ).withStyle(ChatFormatting.AQUA));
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
                postClickableChatPrompt(payload.catchId(), payload.specimenData(), canLive);
            }
        }
    }

    private static void postClickableChatPrompt(UUID catchId, SpecimenData data, boolean canLive) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }

        Component fishName = FishSpecimenItem.resolveFishDisplayName(data.sourceItem());
        String keepCmd = "/ftfk_decide " + catchId + " keep";
        String liveCmd = "/ftfk_decide " + catchId + " live";
        String filletCmd = "/ftfk_decide " + catchId + " fillet";

        MutableComponent keepBtn = Component.translatable("chat.forthefishking.btn.keep")
                .withStyle(style -> style
                        .withColor(ChatFormatting.GREEN)
                        .withBold(true)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, keepCmd))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("chat.forthefishking.btn.keep.hover").withStyle(ChatFormatting.GREEN))));

        MutableComponent filletBtn = Component.translatable("chat.forthefishking.btn.fillet")
                .withStyle(style -> style
                        .withColor(ChatFormatting.GRAY)
                        .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, filletCmd))
                        .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                Component.translatable("chat.forthefishking.btn.fillet.hover").withStyle(ChatFormatting.GRAY))));

        MutableComponent displayFish = fishName.copy().withStyle(data.tier().chatFormatting());
        if (data.variant().isVariant()) {
            displayFish = data.variant().displayName()
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(displayFish);
        }

        MutableComponent line = Component.translatable(
                        "chat.forthefishking.prompt_prefix",
                        data.tier().displayName(),
                        displayFish,
                        data.formattedLength(),
                        data.formattedWeight()
                )
                .append(Component.literal(" "))
                .append(keepBtn);

        if (canLive) {
            MutableComponent liveBtn = Component.translatable("chat.forthefishking.btn.keep_live")
                    .withStyle(style -> style
                            .withColor(ChatFormatting.AQUA)
                            .withBold(true)
                            .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, liveCmd))
                            .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
                                    Component.translatable("chat.forthefishking.btn.keep_live.hover").withStyle(ChatFormatting.AQUA))));
            line.append(Component.literal(" ")).append(liveBtn);
        }

        line.append(Component.literal(" ")).append(filletBtn);

        mc.player.displayClientMessage(line, false);
    }

    public static void onBiteHintReceived(S2CBiteHintPayload payload) {
        activeBiteHint = new ActiveBiteHint(payload.tier());
    }

    public static void clear() {
        activeCard = null;
        activeBiteHint = null;
        buttonsVisible = false;
        liveButtonVisible = false;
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
            buttonsVisible = false;
            liveButtonVisible = false;
            // Drain any stale key presses while no catch decision is active
            while (ModKeyMappings.KEEP_SPECIMEN.consumeClick()) {
                // no-op
            }
            while (ModKeyMappings.KEEP_LIVE_FISH.consumeClick()) {
                // no-op
            }
            while (ModKeyMappings.FILLET_FISH.consumeClick()) {
                // no-op
            }
            return;
        }

        // Instant one-tap hotkey handling when playing in-world (no blocking screen open)
        if (mc.screen == null) {
            if (ModKeyMappings.KEEP_SPECIMEN.consumeClick()) {
                submitDecisionById(activeCard.catchId, CatchDecision.KEEP_SPECIMEN, false);
                return;
            }
            if (ModKeyMappings.KEEP_LIVE_FISH.consumeClick()) {
                if (canCaptureLiveLocally()) {
                    submitDecisionById(activeCard.catchId, CatchDecision.KEEP_LIVE, false);
                    return;
                }
                showActionBarNotice(Component.translatable("hud.forthefishking.need_live_container_hint")
                        .withStyle(ChatFormatting.YELLOW));
            }
            if (ModKeyMappings.FILLET_FISH.consumeClick()) {
                submitDecisionById(activeCard.catchId, CatchDecision.FILLET, false);
                return;
            }
        }

        activeCard.ageTicks++;
        activeCard.remainingTicks--;

        if (activeCard.remainingTicks <= 0) {
            activeCard = null;
            buttonsVisible = false;
            liveButtonVisible = false;
        }
    }

    public static void onScreenMouseClick(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != 0 || !(event.getScreen() instanceof ChatScreen)) {
            return;
        }
        ActiveCard card = activeCard;
        if (card == null || !buttonsVisible) {
            return;
        }

        double mx = event.getMouseX();
        double my = event.getMouseY();

        if (isInside(mx, my, keepBtnX, keepBtnY, keepBtnW, keepBtnH)) {
            submitDecisionById(card.catchId, CatchDecision.KEEP_SPECIMEN, true);
            event.setCanceled(true);
        } else if (liveButtonVisible && isInside(mx, my, liveBtnX, liveBtnY, liveBtnW, liveBtnH)) {
            submitDecisionById(card.catchId, CatchDecision.KEEP_LIVE, true);
            event.setCanceled(true);
        } else if (isInside(mx, my, filletBtnX, filletBtnY, filletBtnW, filletBtnH)) {
            submitDecisionById(card.catchId, CatchDecision.FILLET, true);
            event.setCanceled(true);
        }
    }

    private static void submitDecisionById(UUID catchId, CatchDecision decision, boolean closeChatIfOpen) {
        ActiveCard card = activeCard;
        Component fishName = null;
        FishTier tier = FishTier.COMMON;
        if (card != null && card.catchId.equals(catchId)) {
            fishName = FishSpecimenItem.resolveFishDisplayName(card.data.sourceItem());
            tier = card.data.tier();
            activeCard = null;
            buttonsVisible = false;
            liveButtonVisible = false;
        }

        PacketDistributor.sendToServer(new C2SCatchDecisionPayload(catchId, decision));

        Minecraft mc = Minecraft.getInstance();
        if (closeChatIfOpen && mc.screen instanceof ChatScreen) {
            mc.setScreen(null);
        }

        if (mc.player != null) {
            if (decision == CatchDecision.KEEP_SPECIMEN) {
                mc.player.playSound(SoundEvents.ITEM_FRAME_ADD_ITEM, 0.7f, 1.15f);
                if (fishName != null) {
                    showActionBarNotice(Component.translatable("hud.forthefishking.kept_notice", fishName)
                            .withStyle(tier.chatFormatting()));
                }
            } else if (decision == CatchDecision.KEEP_LIVE) {
                mc.player.playSound(SoundEvents.BUCKET_FILL_FISH, 0.75f, 1.1f);
                if (fishName != null) {
                    showActionBarNotice(Component.translatable("hud.forthefishking.kept_live_notice", fishName)
                            .withStyle(ChatFormatting.AQUA));
                }
            } else {
                mc.player.playSound(SoundEvents.ITEM_PICKUP, 0.55f, 1.1f);
                if (fishName != null) {
                    showActionBarNotice(Component.translatable("hud.forthefishking.filleted_notice", fishName)
                            .withStyle(ChatFormatting.GRAY));
                }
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
            buttonsVisible = false;
            return;
        }

        float partialTick = deltaTracker.getGameTimeDeltaPartialTick(true);
        renderBiteHintBanner(graphics, mc.font, partialTick);
        renderDecisionCard(graphics, mc, partialTick);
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

    private static void renderDecisionCard(GuiGraphics graphics, Minecraft mc, float partialTick) {
        ActiveCard card = activeCard;
        if (card == null) {
            buttonsVisible = false;
            liveButtonVisible = false;
            return;
        }

        boolean showLiveBtn = canCaptureLiveLocally();
        int cardWidth = showLiveBtn ? CARD_WIDTH_THREE : CARD_WIDTH_TWO;

        Font font = mc.font;
        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();

        // Prominent Top-Center trophy banner sliding smoothly down into view
        float slideProgress = Mth.clamp((card.ageTicks + partialTick) / 6.0f, 0.0f, 1.0f);
        float easeOut = 1.0f - (1.0f - slideProgress) * (1.0f - slideProgress);
        int targetY = Mth.clamp(screenH / 10, 22, 46);
        int slideOffset = (int) ((1.0f - easeOut) * (CARD_HEIGHT + 24));

        int x = (screenW - cardWidth) / 2;
        int y = targetY - slideOffset;

        FishTier tier = card.data.tier();
        int accentRgb = card.data.variant().isFantasy() ? card.data.variant().colorRgb() : tier.colorRgb();
        int accentColor = 0xFF000000 | (accentRgb & 0xFFFFFF);

        // Eye-catching pulsing outer halo + rich dark wooden trophy banner backdrop
        float pulse = 0.55f + 0.45f * Mth.sin((card.ageTicks + partialTick) * 0.25f);
        int haloAlpha = (int) (Mth.clamp(pulse * 150.0f + (card.ageTicks < 20 ? 70.0f : 0.0f), 40.0f, 220.0f));
        int haloColor = (haloAlpha << 24) | (accentRgb & 0xFFFFFF);

        graphics.fill(x - 2, y - 2, x + cardWidth + 2, y + CARD_HEIGHT + 2, haloColor);
        graphics.fill(x, y, x + cardWidth, y + CARD_HEIGHT, 0xEE1A130E);
        graphics.fill(x, y, x + cardWidth, y + 3, accentColor);
        graphics.renderOutline(x, y, cardWidth, CARD_HEIGHT, accentColor);

        // Fish specimen icon frame
        int iconX = x + 10;
        int iconY = y + 11;
        graphics.fill(iconX - 2, iconY - 2, iconX + 18, iconY + 18, 0xCC2C2118);
        graphics.renderOutline(iconX - 2, iconY - 2, 20, 20, accentColor);
        if (!card.previewStack.isEmpty()) {
            graphics.renderItem(card.previewStack, iconX, iconY);
        }

        // Title line: [Tier] [Variant] Fish Name (+ record star)
        int textX = x + 36;
        Component fishName = FishSpecimenItem.resolveFishDisplayName(card.data.sourceItem());
        MutableComponent title = Component.literal("[")
                .append(tier.displayName())
                .append("] ");
        if (card.data.variant().isVariant()) {
            title.append(card.data.variant().displayName())
                    .append(Component.literal(" "));
        }
        title.append(fishName.copy().withStyle(ChatFormatting.WHITE));
        graphics.drawString(font, title, textX, y + 9, 0xFFFFFF, true);

        if (card.data.isPersonalRecord()) {
            Component badge = Component.translatable("hud.forthefishking.new_record")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            int badgeW = font.width(badge);
            graphics.drawString(font, badge, x + cardWidth - badgeW - 8, y + 9, 0xFFAA00, true);
        }

        // Measurements line
        Component stats = Component.translatable(
                "hud.forthefishking.stats_line",
                card.data.formattedLength(),
                card.data.formattedWeight()
        ).withStyle(ChatFormatting.GRAY);
        graphics.drawString(font, stats, textX, y + 22, 0xDCDCDC, false);

        // Action pills (2 pills normally, 3 pills dynamically when player carries a live fish bag/bucket)
        int btnY = y + 39;
        int btnH = 17;
        boolean chatOpen = mc.screen instanceof ChatScreen;
        double guiMouseX = mc.mouseHandler.xpos() * screenW / Math.max(1, mc.getWindow().getScreenWidth());
        double guiMouseY = mc.mouseHandler.ypos() * screenH / Math.max(1, mc.getWindow().getScreenHeight());

        String keepKeyName = ModKeyMappings.keepKeyDisplayName();
        Component keepLabel = keepKeyName.isEmpty()
                ? Component.translatable("hud.forthefishking.action.keep_btn")
                : Component.translatable("hud.forthefishking.action.keep_btn_key", keepKeyName);
        Component filletLabel = Component.translatable("hud.forthefishking.action.fillet_btn");

        if (showLiveBtn) {
            int gap = 4;
            int pillW = (cardWidth - 16 - gap * 2) / 3;
            int keepX = x + 8;
            int liveX = keepX + pillW + gap;
            int filletX = liveX + pillW + gap;

            keepBtnX = keepX; keepBtnY = btnY; keepBtnW = pillW; keepBtnH = btnH;
            liveBtnX = liveX; liveBtnY = btnY; liveBtnW = pillW; liveBtnH = btnH;
            filletBtnX = filletX; filletBtnY = btnY; filletBtnW = pillW; filletBtnH = btnH;
            liveButtonVisible = true;
            buttonsVisible = true;

            boolean hoverKeep = chatOpen && isInside(guiMouseX, guiMouseY, keepX, btnY, pillW, btnH);
            boolean hoverLive = chatOpen && isInside(guiMouseX, guiMouseY, liveX, btnY, pillW, btnH);
            boolean hoverFillet = chatOpen && isInside(guiMouseX, guiMouseY, filletX, btnY, pillW, btnH);

            String liveKeyName = ModKeyMappings.keepLiveKeyDisplayName();
            Component liveLabel = liveKeyName.isEmpty()
                    ? Component.translatable("hud.forthefishking.action.keep_live_btn")
                    : Component.translatable("hud.forthefishking.action.keep_live_btn_key", liveKeyName);

            graphics.fill(keepX, btnY, keepX + pillW, btnY + btnH, hoverKeep ? 0xF03E8547 : 0xDD285930);
            graphics.renderOutline(keepX, btnY, pillW, btnH, hoverKeep ? 0xFF9BFFAA : 0xFF69D47A);
            graphics.drawCenteredString(font, keepLabel, keepX + pillW / 2, btnY + 4, 0xF0FFF0);

            graphics.fill(liveX, btnY, liveX + pillW, btnY + btnH, hoverLive ? 0xF0257B9E : 0xDD1A526B);
            graphics.renderOutline(liveX, btnY, pillW, btnH, hoverLive ? 0xFF9BEFFF : 0xFF53C9E8);
            graphics.drawCenteredString(font, liveLabel, liveX + pillW / 2, btnY + 4, 0xE6FBFF);

            graphics.fill(filletX, btnY, filletX + pillW, btnY + btnH, hoverFillet ? 0xF054545E : 0xCC33333A);
            graphics.renderOutline(filletX, btnY, pillW, btnH, hoverFillet ? 0xFFC0C0D0 : 0xFF7A7A88);
            graphics.drawCenteredString(font, filletLabel, filletX + pillW / 2, btnY + 4, 0xDCDCE4);
        } else {
            int halfW = (cardWidth - 20) / 2;
            int keepX = x + 8;
            int filletX = keepX + halfW + 4;

            keepBtnX = keepX; keepBtnY = btnY; keepBtnW = halfW; keepBtnH = btnH;
            filletBtnX = filletX; filletBtnY = btnY; filletBtnW = halfW; filletBtnH = btnH;
            liveButtonVisible = false;
            buttonsVisible = true;

            boolean hoverKeep = chatOpen && isInside(guiMouseX, guiMouseY, keepX, btnY, halfW, btnH);
            boolean hoverFillet = chatOpen && isInside(guiMouseX, guiMouseY, filletX, btnY, halfW, btnH);

            graphics.fill(keepX, btnY, keepX + halfW, btnY + btnH, hoverKeep ? 0xF03E8547 : 0xDD285930);
            graphics.renderOutline(keepX, btnY, halfW, btnH, hoverKeep ? 0xFF9BFFAA : 0xFF69D47A);
            graphics.drawCenteredString(font, keepLabel, keepX + halfW / 2, btnY + 4, 0xF0FFF0);

            graphics.fill(filletX, btnY, filletX + halfW, btnY + btnH, hoverFillet ? 0xF054545E : 0xCC33333A);
            graphics.renderOutline(filletX, btnY, halfW, btnH, hoverFillet ? 0xFFC0C0D0 : 0xFF7A7A88);
            graphics.drawCenteredString(font, filletLabel, filletX + halfW / 2, btnY + 4, 0xDCDCE4);
        }

        // Hotkey guidance + countdown bar
        float fraction = Mth.clamp((card.remainingTicks - partialTick) / (float) card.totalTicks, 0.0f, 1.0f);
        int secondsLeft = Math.max(1, (int) Math.ceil(card.remainingTicks / 20.0));
        String liveKeyName = ModKeyMappings.keepLiveKeyDisplayName();
        Component timerText;
        if (chatOpen) {
            timerText = Component.translatable("hud.forthefishking.click_now_hint", secondsLeft)
                    .withStyle(ChatFormatting.YELLOW);
        } else if (showLiveBtn && !keepKeyName.isEmpty() && !liveKeyName.isEmpty()) {
            timerText = Component.translatable("hud.forthefishking.hotkey_live_timeout_hint", keepKeyName, liveKeyName, secondsLeft)
                    .withStyle(ChatFormatting.GRAY);
        } else if (!keepKeyName.isEmpty()) {
            timerText = Component.translatable("hud.forthefishking.hotkey_timeout_hint", keepKeyName, secondsLeft)
                    .withStyle(ChatFormatting.GRAY);
        } else {
            timerText = Component.translatable("hud.forthefishking.timeout_hint", secondsLeft)
                    .withStyle(ChatFormatting.GRAY);
        }
        graphics.drawCenteredString(font, timerText, x + cardWidth / 2, y + 60, 0xCCCCCC);

        int barX = x + 3;
        int barY = y + CARD_HEIGHT - 4;
        int barTotalW = cardWidth - 6;
        int barFillW = Math.max(0, Math.round(barTotalW * fraction));
        int barColor = fraction < 0.25f ? 0xFFE05252 : (tier.isFishKing() ? 0xFFFFC83D : 0xFF69D47A);

        graphics.fill(barX, barY, barX + barTotalW, barY + 3, 0x99101010);
        if (barFillW > 0) {
            graphics.fill(barX, barY, barX + barFillW, barY + 3, barColor);
        }
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
