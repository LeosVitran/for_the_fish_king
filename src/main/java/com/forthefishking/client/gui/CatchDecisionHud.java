package com.forthefishking.client.gui;

import com.forthefishking.client.ModKeyMappings;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.fishing.CatchDecision;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.network.C2SCatchDecisionPacket;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.network.S2CBiteHintPacket;
import com.forthefishking.network.S2CPendingCatchPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiComponent;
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
 * and clickable chat / HUD buttons (1.19.2 Forge).
 */
public final class CatchDecisionHud {
    private static final int CARD_WIDTH = 236;
    private static final int CARD_HEIGHT = 78;
    private static final int BITE_HINT_DURATION_TICKS = 36;

    private static ActiveCard activeCard;
    private static ActiveBiteHint activeBiteHint;

    private static int keepBtnX, keepBtnY, keepBtnW, keepBtnH;
    private static int filletBtnX, filletBtnY, filletBtnW, filletBtnH;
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
                                                CatchDecision decision = "keep".equalsIgnoreCase(choice)
                                                        ? CatchDecision.KEEP_SPECIMEN
                                                        : CatchDecision.FILLET;
                                                submitDecisionById(id, decision, true);
                                                return 1;
                                            } catch (IllegalArgumentException ignored) {
                                                return 0;
                                            }
                                        })))
        );
    }

    public static void onPendingCatchReceived(S2CPendingCatchPacket payload) {
        ModClientConfig.CatchDecisionMode mode = ModClientConfig.CATCH_DECISION_MODE.get();
        CatchDecisionPolicy.Action action = CatchDecisionPolicy.evaluate(mode, payload.specimenData());

        switch (action) {
            case AUTO_KEEP_SPECIMEN -> {
                ModNetworking.sendToServer(new C2SCatchDecisionPacket(payload.catchId(), CatchDecision.KEEP_SPECIMEN));
                showActionBarNotice(Component.translatable(
                        "hud.forthefishking.auto_kept",
                        payload.specimenData().tier().displayName(),
                        FishSpecimenItem.resolveFishDisplayName(payload.specimenData().sourceItem()),
                        payload.specimenData().formattedLength()
                ).withStyle(ChatFormatting.GOLD));
                activeCard = null;
            }
            case AUTO_FILLET -> {
                ModNetworking.sendToServer(new C2SCatchDecisionPacket(payload.catchId(), CatchDecision.FILLET));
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
                postClickableChatPrompt(payload.catchId(), payload.specimenData());
            }
        }
    }

    private static void postClickableChatPrompt(UUID catchId, SpecimenData data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }

        Component fishName = FishSpecimenItem.resolveFishDisplayName(data.sourceItem());
        String keepCmd = "/ftfk_decide " + catchId + " keep";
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
                .append(keepBtn)
                .append(Component.literal(" "))
                .append(filletBtn);

        mc.player.displayClientMessage(line, false);
    }

    public static void onBiteHintReceived(S2CBiteHintPacket payload) {
        activeBiteHint = new ActiveBiteHint(payload.tier());
    }

    public static void clear() {
        activeCard = null;
        activeBiteHint = null;
        buttonsVisible = false;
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
            while (ModKeyMappings.KEEP_SPECIMEN.consumeClick()) {
            }
            while (ModKeyMappings.FILLET_FISH.consumeClick()) {
            }
            return;
        }

        if (mc.screen == null) {
            if (ModKeyMappings.KEEP_SPECIMEN.consumeClick()) {
                submitDecisionById(activeCard.catchId, CatchDecision.KEEP_SPECIMEN, false);
                return;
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
        }

        ModNetworking.sendToServer(new C2SCatchDecisionPacket(catchId, decision));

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

    public static void render(ForgeGui gui, PoseStack poseStack, float partialTick, int screenW, int screenH) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) {
            buttonsVisible = false;
            return;
        }

        renderBiteHintBanner(poseStack, mc.font, partialTick, screenW, screenH);
        renderDecisionCard(poseStack, mc, partialTick, screenW, screenH);
    }

    private static void renderBiteHintBanner(PoseStack poseStack, Font font, float partialTick, int screenW, int screenH) {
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

        int textW = font.width(text);
        int x = (screenW - textW) / 2;
        int y = screenH - 72;

        int bgAlpha = (int) (alpha * 160.0f);
        int bgColor = (bgAlpha << 24) | 0x1A130D;
        int borderColor = (alphaInt << 24) | (hint.tier.colorRgb() & 0xFFFFFF);

        GuiComponent.fill(poseStack, x - 8, y - 4, x + textW + 8, y + font.lineHeight + 4, bgColor);
        drawOutline(poseStack, x - 8, y - 4, textW + 16, font.lineHeight + 8, borderColor);
        font.drawShadow(poseStack, text, x, y, (alphaInt << 24) | (hint.tier.colorRgb() & 0xFFFFFF));
    }

    private static void renderDecisionCard(PoseStack poseStack, Minecraft mc, float partialTick, int screenW, int screenH) {
        ActiveCard card = activeCard;
        if (card == null) {
            buttonsVisible = false;
            return;
        }

        Font font = mc.font;

        float slideProgress = Mth.clamp((card.ageTicks + partialTick) / 6.0f, 0.0f, 1.0f);
        float easeOut = 1.0f - (1.0f - slideProgress) * (1.0f - slideProgress);
        int targetY = Mth.clamp(screenH / 10, 22, 46);
        int slideOffset = (int) ((1.0f - easeOut) * (CARD_HEIGHT + 24));

        int x = (screenW - CARD_WIDTH) / 2;
        int y = targetY - slideOffset;

        FishTier tier = card.data.tier();
        int accentRgb = card.data.variant().isFantasy() ? card.data.variant().colorRgb() : tier.colorRgb();
        int accentColor = 0xFF000000 | (accentRgb & 0xFFFFFF);

        float pulse = 0.55f + 0.45f * Mth.sin((card.ageTicks + partialTick) * 0.25f);
        int haloAlpha = (int) (Mth.clamp(pulse * 150.0f + (card.ageTicks < 20 ? 70.0f : 0.0f), 40.0f, 220.0f));
        int haloColor = (haloAlpha << 24) | (accentRgb & 0xFFFFFF);

        GuiComponent.fill(poseStack, x - 2, y - 2, x + CARD_WIDTH + 2, y + CARD_HEIGHT + 2, haloColor);
        GuiComponent.fill(poseStack, x, y, x + CARD_WIDTH, y + CARD_HEIGHT, 0xEE1A130E);
        GuiComponent.fill(poseStack, x, y, x + CARD_WIDTH, y + 3, accentColor);
        drawOutline(poseStack, x, y, CARD_WIDTH, CARD_HEIGHT, accentColor);

        int iconX = x + 10;
        int iconY = y + 11;
        GuiComponent.fill(poseStack, iconX - 2, iconY - 2, iconX + 18, iconY + 18, 0xCC2C2118);
        drawOutline(poseStack, iconX - 2, iconY - 2, 20, 20, accentColor);
        if (!card.previewStack.isEmpty()) {
            mc.getItemRenderer().renderAndDecorateFakeItem(card.previewStack, iconX, iconY);
        }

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
        font.drawShadow(poseStack, title, textX, y + 9, 0xFFFFFF);

        if (card.data.isPersonalRecord()) {
            Component badge = Component.translatable("hud.forthefishking.new_record")
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD);
            int badgeW = font.width(badge);
            font.drawShadow(poseStack, badge, x + CARD_WIDTH - badgeW - 8, y + 9, 0xFFAA00);
        }

        Component stats = Component.translatable(
                "hud.forthefishking.stats_line",
                card.data.formattedLength(),
                card.data.formattedWeight()
        ).withStyle(ChatFormatting.GRAY);
        font.draw(poseStack, stats, textX, y + 22, 0xDCDCDC);

        int btnY = y + 39;
        int btnH = 17;
        int halfW = (CARD_WIDTH - 20) / 2;
        int keepX = x + 8;
        int filletX = keepX + halfW + 4;

        keepBtnX = keepX;
        keepBtnY = btnY;
        keepBtnW = halfW;
        keepBtnH = btnH;
        filletBtnX = filletX;
        filletBtnY = btnY;
        filletBtnW = halfW;
        filletBtnH = btnH;
        buttonsVisible = true;

        boolean chatOpen = mc.screen instanceof ChatScreen;
        double guiMouseX = mc.mouseHandler.xpos() * screenW / Math.max(1, mc.getWindow().getScreenWidth());
        double guiMouseY = mc.mouseHandler.ypos() * screenH / Math.max(1, mc.getWindow().getScreenHeight());

        boolean hoverKeep = chatOpen && isInside(guiMouseX, guiMouseY, keepX, btnY, halfW, btnH);
        boolean hoverFillet = chatOpen && isInside(guiMouseX, guiMouseY, filletX, btnY, halfW, btnH);

        String keepKeyName = ModKeyMappings.keepKeyDisplayName();
        Component keepLabel = keepKeyName.isEmpty()
                ? Component.translatable("hud.forthefishking.action.keep_btn")
                : Component.translatable("hud.forthefishking.action.keep_btn_key", keepKeyName);
        Component filletLabel = Component.translatable("hud.forthefishking.action.fillet_btn");

        GuiComponent.fill(poseStack, keepX, btnY, keepX + halfW, btnY + btnH, hoverKeep ? 0xF03E8547 : 0xDD285930);
        drawOutline(poseStack, keepX, btnY, halfW, btnH, hoverKeep ? 0xFF9BFFAA : 0xFF69D47A);
        GuiComponent.drawCenteredString(poseStack, font, keepLabel, keepX + halfW / 2, btnY + 4, 0xF0FFF0);

        GuiComponent.fill(poseStack, filletX, btnY, filletX + halfW, btnY + btnH, hoverFillet ? 0xF054545E : 0xCC33333A);
        drawOutline(poseStack, filletX, btnY, halfW, btnH, hoverFillet ? 0xFFC0C0D0 : 0xFF7A7A88);
        GuiComponent.drawCenteredString(poseStack, font, filletLabel, filletX + halfW / 2, btnY + 4, 0xDCDCE4);

        float fraction = Mth.clamp((card.remainingTicks - partialTick) / (float) card.totalTicks, 0.0f, 1.0f);
        int secondsLeft = Math.max(1, (int) Math.ceil(card.remainingTicks / 20.0));
        Component timerText;
        if (chatOpen) {
            timerText = Component.translatable("hud.forthefishking.click_now_hint", secondsLeft)
                    .withStyle(ChatFormatting.YELLOW);
        } else if (!keepKeyName.isEmpty()) {
            timerText = Component.translatable("hud.forthefishking.hotkey_timeout_hint", keepKeyName, secondsLeft)
                    .withStyle(ChatFormatting.GRAY);
        } else {
            timerText = Component.translatable("hud.forthefishking.timeout_hint", secondsLeft)
                    .withStyle(ChatFormatting.GRAY);
        }
        GuiComponent.drawCenteredString(poseStack, font, timerText, x + CARD_WIDTH / 2, y + 60, 0xCCCCCC);

        int barX = x + 3;
        int barY = y + CARD_HEIGHT - 4;
        int barTotalW = CARD_WIDTH - 6;
        int barFillW = Math.max(0, Math.round(barTotalW * fraction));
        int barColor = fraction < 0.25f ? 0xFFE05252 : (tier.isFishKing() ? 0xFFFFC83D : 0xFF69D47A);

        GuiComponent.fill(poseStack, barX, barY, barX + barTotalW, barY + 3, 0x99101010);
        if (barFillW > 0) {
            GuiComponent.fill(poseStack, barX, barY, barX + barFillW, barY + 3, barColor);
        }
    }

    static void drawOutline(PoseStack poseStack, int x, int y, int width, int height, int color) {
        GuiComponent.fill(poseStack, x, y, x + width, y + 1, color);
        GuiComponent.fill(poseStack, x, y + height - 1, x + width, y + height, color);
        GuiComponent.fill(poseStack, x, y + 1, x + 1, y + height - 1, color);
        GuiComponent.fill(poseStack, x + width - 1, y + 1, x + width, y + height - 1, color);
    }

    private static boolean isInside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
