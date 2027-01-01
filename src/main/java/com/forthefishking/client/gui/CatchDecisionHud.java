package com.forthefishking.client.gui;

import com.forthefishking.client.ModKeyMappings;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.fishing.CatchDecision;
import com.forthefishking.fishing.PendingCatchManager;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.network.C2SCatchDecisionPacket;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.network.S2CBiteHintPacket;
import com.forthefishking.network.S2CCatchResultPayload;
import com.forthefishking.network.S2CPendingCatchPacket;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;
import com.forthefishking.client.gui.LegacyGui;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;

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
    private static S2CPendingCatchPacket awaitingResult;
    private static boolean automatic;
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

    public static void onPendingCatchReceived(S2CPendingCatchPacket payload) {
        BaitStatusHud.onFishCaught();
        ModClientConfig.CatchDecisionMode mode = ModClientConfig.CATCH_DECISION_MODE.get();
        boolean canLive = canCaptureLiveLocally();
        boolean autoLiveNatural = ModClientConfig.AUTO_KEEP_LIVE_NATURAL_VARIANTS.get();
        boolean autoLiveFantasy = ModClientConfig.AUTO_KEEP_LIVE_FANTASY_VARIANTS.get();
        CatchDecisionPolicy.Action action = CatchDecisionPolicy.evaluate(
                mode, payload.specimenData(), canLive, autoLiveNatural, autoLiveFantasy
        );

        awaitingResult = payload;
        automatic = action != CatchDecisionPolicy.Action.PROMPT;
        activeCard = null;
        buttonsVisible = liveButtonVisible = false;
        switch (action) {
            case AUTO_KEEP_SPECIMEN -> submitDecisionById(payload.catchId(), CatchDecision.KEEP_SPECIMEN, false);
            case AUTO_KEEP_LIVE -> submitDecisionById(payload.catchId(), CatchDecision.KEEP_LIVE, false);
            case AUTO_FILLET -> submitDecisionById(payload.catchId(), CatchDecision.FILLET, false);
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

    public static void onBiteHintReceived(S2CBiteHintPacket payload) {
        BaitStatusHud.dismiss();
        activeBiteHint = new ActiveBiteHint(payload.tier());
    }

    public static boolean hasActiveBiteHint() {
        return activeBiteHint != null;
    }

    public static void clear() {
        awaitingResult = null;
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
        if (awaitingResult == null || !awaitingResult.catchId().equals(catchId)) return;
        activeCard = null;
        buttonsVisible = liveButtonVisible = false;
        ModNetworking.sendToServer(new C2SCatchDecisionPacket(catchId, decision));
        Minecraft mc = Minecraft.getInstance();
        if (closeChatIfOpen && mc.screen instanceof ChatScreen) mc.setScreen(null);
    }

    public static void onCatchResult(S2CCatchResultPayload result) {
        if (awaitingResult == null || !result.catchId().equals(awaitingResult.catchId())) return;
        SpecimenData data = awaitingResult.specimenData();
        awaitingResult = null;
        activeCard = null;
        buttonsVisible = liveButtonVisible = false;
        Minecraft mc = Minecraft.getInstance();
        // Server fallback may already include a specific reason (e.g. missing container).
        if (mc.player == null || result.fallback()) return;
        Component name = FishSpecimenItem.resolveFishDisplayName(data.sourceItem());
        if (automatic) {
            String key = switch (result.delivered()) {
                case KEEP_SPECIMEN -> "hud.forthefishking.auto_kept";
                case KEEP_LIVE -> "hud.forthefishking.auto_kept_live";
                case FILLET -> "hud.forthefishking.auto_filleted";
            };
            showActionBarNotice(Component.translatable(key, data.tier().displayName(), name, data.formattedLength()));
            return;
        }
        switch (result.delivered()) {
            case KEEP_SPECIMEN -> {
                mc.player.playSound(SoundEvents.ITEM_FRAME_ADD_ITEM, 0.7f, 1.15f);
                showActionBarNotice(Component.translatable("hud.forthefishking.kept_notice", name)
                        .withStyle(data.tier().chatFormatting()));
            }
            case KEEP_LIVE -> {
                mc.player.playSound(SoundEvents.BUCKET_FILL_FISH, 0.75f, 1.1f);
                showActionBarNotice(Component.translatable("hud.forthefishking.kept_live_notice", name)
                        .withStyle(ChatFormatting.AQUA));
            }
            case FILLET -> {
                mc.player.playSound(SoundEvents.ITEM_PICKUP, 0.55f, 1.1f);
                showActionBarNotice(Component.translatable("hud.forthefishking.filleted_notice", name)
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

    public static void render(ForgeGui gui, PoseStack graphics, float partialTick, int screenWidth, int screenHeight) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            buttonsVisible = false;
            return;
        }

        renderBiteHintBanner(graphics, mc.font, partialTick);
        renderDecisionCard(graphics, mc, partialTick);
    }

    private static void renderBiteHintBanner(PoseStack graphics, Font font, float partialTick) {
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

        int screenW = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int screenH = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        int textW = font.width(text);
        int x = (screenW - textW) / 2;
        int y = screenH - 72;

        int bgAlpha = (int) (alpha * 160.0f);
        int bgColor = (bgAlpha << 24) | 0x1A130D;
        int borderColor = (alphaInt << 24) | (hint.tier.colorRgb() & 0xFFFFFF);

        GuiComponent.fill(graphics, x - 8, y - 4, x + textW + 8, y + font.lineHeight + 4, bgColor);
        LegacyGui.drawOutline(graphics, x - 8, y - 4, textW + 16, font.lineHeight + 8, borderColor);
        LegacyGui.drawString(graphics, font, text, x, y, (alphaInt << 24) | (hint.tier.colorRgb() & 0xFFFFFF), true);
    }

    private static void renderDecisionCard(PoseStack graphics, Minecraft mc, float partialTick) {
        ActiveCard card = activeCard;
        if (card == null) {
            buttonsVisible = false;
            liveButtonVisible = false;
            return;
        }

        boolean showLiveBtn = canCaptureLiveLocally();
        int cardWidth = showLiveBtn ? CARD_WIDTH_THREE : CARD_WIDTH_TWO;

        Font font = mc.font;
        int screenW = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth();
        int screenH = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();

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

        GuiComponent.fill(graphics, x - 2, y - 2, x + cardWidth + 2, y + CARD_HEIGHT + 2, haloColor);
        GuiComponent.fill(graphics, x, y, x + cardWidth, y + CARD_HEIGHT, 0xEE1A130E);
        GuiComponent.fill(graphics, x, y, x + cardWidth, y + 3, accentColor);
        LegacyGui.drawOutline(graphics, x, y, cardWidth, CARD_HEIGHT, accentColor);

        // Fish specimen icon frame
        int iconX = x + 10;
        int iconY = y + 11;
        GuiComponent.fill(graphics, iconX - 2, iconY - 2, iconX + 18, iconY + 18, 0xCC2C2118);
        LegacyGui.drawOutline(graphics, iconX - 2, iconY - 2, 20, 20, accentColor);
        if (!card.previewStack.isEmpty()) {
            net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderAndDecorateFakeItem(card.previewStack, iconX, iconY);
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
        LegacyGui.drawString(graphics, font, title, textX, y + 9, 0xFFFFFF, true);

        if (card.data.isPersonalRecord()) {
            Component badge = Component.translatable("hud.forthefishking.new_record")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            int badgeW = font.width(badge);
            LegacyGui.drawString(graphics, font, badge, x + cardWidth - badgeW - 8, y + 9, 0xFFAA00, true);
        }

        // Measurements line
        Component stats = Component.translatable(
                "hud.forthefishking.stats_line",
                card.data.formattedLength(),
                card.data.formattedWeight()
        ).withStyle(ChatFormatting.GRAY);
        LegacyGui.drawString(graphics, font, stats, textX, y + 22, 0xDCDCDC, false);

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

            GuiComponent.fill(graphics, keepX, btnY, keepX + pillW, btnY + btnH, hoverKeep ? 0xF03E8547 : 0xDD285930);
            LegacyGui.drawOutline(graphics, keepX, btnY, pillW, btnH, hoverKeep ? 0xFF9BFFAA : 0xFF69D47A);
            GuiComponent.drawCenteredString(graphics, font, keepLabel, keepX + pillW / 2, btnY + 4, 0xF0FFF0);

            GuiComponent.fill(graphics, liveX, btnY, liveX + pillW, btnY + btnH, hoverLive ? 0xF0257B9E : 0xDD1A526B);
            LegacyGui.drawOutline(graphics, liveX, btnY, pillW, btnH, hoverLive ? 0xFF9BEFFF : 0xFF53C9E8);
            GuiComponent.drawCenteredString(graphics, font, liveLabel, liveX + pillW / 2, btnY + 4, 0xE6FBFF);

            GuiComponent.fill(graphics, filletX, btnY, filletX + pillW, btnY + btnH, hoverFillet ? 0xF054545E : 0xCC33333A);
            LegacyGui.drawOutline(graphics, filletX, btnY, pillW, btnH, hoverFillet ? 0xFFC0C0D0 : 0xFF7A7A88);
            GuiComponent.drawCenteredString(graphics, font, filletLabel, filletX + pillW / 2, btnY + 4, 0xDCDCE4);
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

            GuiComponent.fill(graphics, keepX, btnY, keepX + halfW, btnY + btnH, hoverKeep ? 0xF03E8547 : 0xDD285930);
            LegacyGui.drawOutline(graphics, keepX, btnY, halfW, btnH, hoverKeep ? 0xFF9BFFAA : 0xFF69D47A);
            GuiComponent.drawCenteredString(graphics, font, keepLabel, keepX + halfW / 2, btnY + 4, 0xF0FFF0);

            GuiComponent.fill(graphics, filletX, btnY, filletX + halfW, btnY + btnH, hoverFillet ? 0xF054545E : 0xCC33333A);
            LegacyGui.drawOutline(graphics, filletX, btnY, halfW, btnH, hoverFillet ? 0xFFC0C0D0 : 0xFF7A7A88);
            GuiComponent.drawCenteredString(graphics, font, filletLabel, filletX + halfW / 2, btnY + 4, 0xDCDCE4);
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
        GuiComponent.drawCenteredString(graphics, font, timerText, x + cardWidth / 2, y + 60, 0xCCCCCC);

        int barX = x + 3;
        int barY = y + CARD_HEIGHT - 4;
        int barTotalW = cardWidth - 6;
        int barFillW = Math.max(0, Math.round(barTotalW * fraction));
        int barColor = fraction < 0.25f ? 0xFFE05252 : (tier.isFishKing() ? 0xFFFFC83D : 0xFF69D47A);

        GuiComponent.fill(graphics, barX, barY, barX + barTotalW, barY + 3, 0x99101010);
        if (barFillW > 0) {
            GuiComponent.fill(graphics, barX, barY, barX + barFillW, barY + 3, barColor);
        }
    }

    static void drawOutline(PoseStack pose, int x, int y, int width, int height, int color) {
        LegacyGui.drawOutline(pose, x, y, width, height, color);
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
