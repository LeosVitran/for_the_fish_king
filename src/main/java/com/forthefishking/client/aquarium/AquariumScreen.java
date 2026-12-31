package com.forthefishking.client.aquarium;

import com.forthefishking.aquarium.AquariumBlockEntity;
import com.forthefishking.aquarium.AquariumFishEntry;
import com.forthefishking.aquarium.AquariumGeometry;
import com.forthefishking.client.gui.LegacyGui;
import com.forthefishking.core.FishHabitat;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.LiveFishBagItem;
import com.forthefishking.menu.AquariumMenu;
import com.forthefishking.network.C2SAquariumExtractFishPayload;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.registry.ModItems;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiComponent;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Pure-code oceanic/volcanic management screen for {@link AquariumMenu}.
 * Shows aquarium validation status, dimensions, habitat, aquascaping decor score,
 * and every resident fish with one-click extraction into an empty live fish bag.
 */
public class AquariumScreen extends AbstractContainerScreen<AquariumMenu> {
    private static final int PANEL_W = 264;
    private static final int PANEL_H = 216;
    private static final int LIST_TOP = 64;
    private static final int ROW_H = 26;
    private static final int VISIBLE_ROWS = 5;

    private int scrollOffset = 0;

    public AquariumScreen(AquariumMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = PANEL_W;
        this.imageHeight = PANEL_H;
    }

    private boolean playerHasEmptyBag() {
        if (this.minecraft == null || this.minecraft.player == null) {
            return false;
        }
        if (this.minecraft.player.getAbilities().instabuild) {
            return true;
        }
        Inventory inv = this.minecraft.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.is(ModItems.EMPTY_LIVE_FISH_BAG.get())) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void renderBg(PoseStack graphics, float partialTick, int mouseX, int mouseY) {
        AquariumBlockEntity aquarium = this.menu.getBlockEntity();
        boolean isLava = aquarium != null && aquarium.getGeometry().valid()
                && aquarium.getGeometry().habitat() == FishHabitat.LAVA;

        int x = this.leftPos;
        int y = this.topPos;

        int outerBorder = isLava ? 0xFFB85A26 : 0xFF3E8FA8;
        int frameBg = isLava ? 0xFF1F1410 : 0xFF111D24;
        int bodyBg = isLava ? 0xFF2B1C16 : 0xFF182831;
        int headerBg = isLava ? 0xFF3B241A : 0xFF1F3643;
        int accentLine = isLava ? 0xFFFF8833 : 0xFF53C9E8;

        // Outer frame & themed body
        GuiComponent.fill(graphics, x, y, x + PANEL_W, y + PANEL_H, frameBg);
        LegacyGui.drawOutline(graphics, x, y, PANEL_W, PANEL_H, outerBorder);
        GuiComponent.fill(graphics, x + 3, y + 3, x + PANEL_W - 3, y + PANEL_H - 3, bodyBg);

        // Header bar
        GuiComponent.fill(graphics, x + 3, y + 3, x + PANEL_W - 3, y + 22, headerBg);
        GuiComponent.fill(graphics, x + 3, y + 22, x + PANEL_W - 3, y + 23, accentLine);

        // Status info strip
        GuiComponent.fill(graphics, x + 8, y + 27, x + PANEL_W - 8, y + 58, 0x990D1418);
        LegacyGui.drawOutline(graphics, x + 8, y + 27, PANEL_W - 16, 31, isLava ? 0xFF6B3A22 : 0xFF2B5466);

        // Fish roster viewport
        int listBottom = y + LIST_TOP + VISIBLE_ROWS * ROW_H + 2;
        GuiComponent.fill(graphics, x + 8, y + LIST_TOP - 2, x + PANEL_W - 8, listBottom, 0x880B1014);
        LegacyGui.drawOutline(graphics, x + 8, y + LIST_TOP - 2, PANEL_W - 16, VISIBLE_ROWS * ROW_H + 4, 0xFF2A3D47);

        if (aquarium == null) {
            return;
        }

        AquariumGeometry.Result geom = aquarium.getGeometry();
        List<AquariumFishEntry> fish = aquarium.getFishList();
        int maxScroll = Math.max(0, fish.size() - VISIBLE_ROWS);
        scrollOffset = Mth.clamp(scrollOffset, 0, maxScroll);

        // Header title & habitat badge
        LegacyGui.drawString(graphics, this.font, this.title, x + 10, y + 8, isLava ? 0xFFFFC078 : 0xFF9BEFFF, true);
        Component badge = geom.valid()
                ? geom.habitat().displayName()
                : Component.translatable("screen.forthefishking.aquarium.invalid_badge").withStyle(ChatFormatting.RED);
        int badgeW = this.font.width(badge);
        LegacyGui.drawString(graphics, this.font, badge, x + PANEL_W - badgeW - 10, y + 8, 0xFFFFFF, true);

        // Status strip content
        if (geom.valid()) {
            Component dimLine = Component.translatable(
                    "screen.forthefishking.aquarium.dimensions",
                    geom.sizeX(), geom.sizeY(), geom.sizeZ(), geom.interiorVolume()
            ).withStyle(ChatFormatting.WHITE);
            Component statsLine = Component.translatable(
                    "screen.forthefishking.aquarium.stats",
                    fish.size(), aquarium.getMaxFishCapacity(), geom.decorScore()
            ).withStyle(ChatFormatting.GRAY);
            LegacyGui.drawString(graphics, this.font, dimLine, x + 14, y + 32, 0xE6F7FF, false);
            LegacyGui.drawString(graphics, this.font, statsLine, x + 14, y + 45, 0xB8CDD6, false);
        } else {
            Component errText;
            BlockPos prob = geom.problemPos();
            if (prob != null && (geom.failure() == AquariumGeometry.ValidationFailure.UNSEALED_WALL
                    || geom.failure() == AquariumGeometry.ValidationFailure.UNSEALED_FLOOR
                    || geom.failure() == AquariumGeometry.ValidationFailure.NOT_RECTANGULAR)) {
                errText = Component.translatable(geom.failure().translationKey(), prob.getX(), prob.getY(), prob.getZ())
                        .withStyle(ChatFormatting.RED);
            } else {
                errText = Component.translatable(geom.failure().translationKey()).withStyle(ChatFormatting.RED);
            }
            LegacyGui.drawString(graphics, this.font, errText, x + 14, y + 33, 0xFF6B6B, false);
            Component tip = Component.translatable("screen.forthefishking.aquarium.build_tip")
                    .withStyle(ChatFormatting.GRAY);
            LegacyGui.drawString(graphics, this.font, tip, x + 14, y + 45, 0xAAAAAA, false);
        }

        // Fish roster rows (or interactive 4-step build guide when structure is incomplete)
        boolean hasBag = playerHasEmptyBag();
        if (!geom.valid() && fish.isEmpty()) {
            renderBuildGuide(graphics, x + 14, y + LIST_TOP + 4, PANEL_W - 28);
        } else if (fish.isEmpty()) {
            Component emptyText = Component.translatable("screen.forthefishking.aquarium.empty_fish")
                    .withStyle(ChatFormatting.GRAY);
            GuiComponent.drawCenteredString(graphics, this.font, emptyText, x + PANEL_W / 2, y + LIST_TOP + 54, 0x99AAB2);
        } else {
            int end = Math.min(fish.size(), scrollOffset + VISIBLE_ROWS);
            for (int i = scrollOffset; i < end; i++) {
                int rowIdx = i - scrollOffset;
                AquariumFishEntry entry = fish.get(i);
                int rowY = y + LIST_TOP + rowIdx * ROW_H;
                renderFishRow(graphics, entry, x + 11, rowY, PANEL_W - 22, mouseX, mouseY, hasBag,
                        aquarium.getSwimmingFish().contains(entry));
            }
        }

        // Scroll indicator
        if (fish.size() > VISIBLE_ROWS) {
            String pageStr = (scrollOffset + 1) + "-" + Math.min(fish.size(), scrollOffset + VISIBLE_ROWS) + " / " + fish.size();
            LegacyGui.drawString(graphics, this.font, pageStr, x + PANEL_W - this.font.width(pageStr) - 12, y + PANEL_H - 16, 0x8BA8B5, false);
        }

        // Footer hint
        Component footer = hasBag
                ? Component.translatable("screen.forthefishking.aquarium.footer_ready").withStyle(ChatFormatting.AQUA)
                : Component.translatable("screen.forthefishking.aquarium.footer_no_bag").withStyle(ChatFormatting.YELLOW);
        LegacyGui.drawString(graphics, this.font, footer, x + 10, y + PANEL_H - 16, 0xCCCCCC, false);
    }

    private void renderBuildGuide(PoseStack graphics, int gx, int gy, int gw) {
        Component header = Component.translatable("screen.forthefishking.aquarium.guide_title")
                .withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD);
        LegacyGui.drawString(graphics, this.font, header, gx, gy, 0x80E5FF, true);
        int y = gy + 14;

        String[] stepKeys = {
                "screen.forthefishking.aquarium.guide_step1",
                "screen.forthefishking.aquarium.guide_step2",
                "screen.forthefishking.aquarium.guide_step3",
                "screen.forthefishking.aquarium.guide_step4",
                "screen.forthefishking.aquarium.guide_step5"
        };
        for (String key : stepKeys) {
            Component line = Component.translatable(key);
            LegacyGui.drawWordWrap(graphics, this.font, line, gx, y, gw, 0xD2E4EC);
            y += this.font.wordWrapHeight(line, gw) + 4;
        }
    }

    private void renderFishRow(
            PoseStack graphics,
            AquariumFishEntry entry,
            int rx,
            int ry,
            int rw,
            int mouseX,
            int mouseY,
            boolean hasBag,
            boolean swimming
    ) {
        SpecimenData data = entry.liveFish().specimen();
        int rowH = ROW_H - 2;
        int accentRgb = data.variant().isFantasy() ? data.variant().colorRgb() : data.tier().colorRgb();

        GuiComponent.fill(graphics, rx, ry, rx + rw, ry + rowH, 0xCC162229);
        GuiComponent.fill(graphics, rx, ry, rx + 2, ry + rowH, 0xFF000000 | (accentRgb & 0xFFFFFF));
        LegacyGui.drawOutline(graphics, rx, ry, rw, rowH, 0xFF2F4957);

        // Render live fish bag preview icon
        ItemStack iconStack = LiveFishBagItem.createStack(entry.liveFish());
        net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderAndDecorateFakeItem(iconStack, rx + 5, ry + 4);

        // Line 1: [Grade] Variant Fish Name
        Component fishName = FishSpecimenItem.resolveFishDisplayName(data.sourceItem());
        MutableComponent title = Component.literal("[")
                .append(data.tier().displayName())
                .append(Component.literal("] "));
        if (data.variant().isVariant()) {
            title.append(data.variant().displayName()).append(Component.literal(" "));
        }
        title.append(fishName.copy().withStyle(ChatFormatting.WHITE));
        LegacyGui.drawString(graphics, this.font, title, rx + 25, ry + 3, 0xFFFFFF, false);

        // Line 2: Length · Weight · Angler
        String angler = data.catcherName().isEmpty() ? "?" : data.catcherName();
        Component sub = Component.literal(data.formattedLength() + " · " + data.formattedWeight() + " · " + angler)
                .withStyle(ChatFormatting.GRAY);
        if (!swimming) {
            sub = Component.translatable("screen.forthefishking.aquarium.relocate").withStyle(ChatFormatting.YELLOW);
        }
        LegacyGui.drawString(graphics, this.font, sub, rx + 25, ry + 13, 0xAABBCC, false);

        // Extract button
        int btnW = 42;
        int btnH = 16;
        int btnX = rx + rw - btnW - 4;
        int btnY = ry + 4;
        boolean hovered = mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH;

        int btnBg = !hasBag ? 0x99262A2E : (hovered ? 0xFF287D9E : 0xFF1D5B75);
        int btnBorder = !hasBag ? 0xFF4C535A : (hovered ? 0xFF9BEFFF : 0xFF53C9E8);
        int textColor = hasBag ? 0xFFE6FBFF : 0xFF77828A;

        GuiComponent.fill(graphics, btnX, btnY, btnX + btnW, btnY + btnH, btnBg);
        LegacyGui.drawOutline(graphics, btnX, btnY, btnW, btnH, btnBorder);
        Component takeLabel = Component.translatable("screen.forthefishking.aquarium.btn_extract");
        GuiComponent.drawCenteredString(graphics, this.font, takeLabel, btnX + btnW / 2, btnY + 4, textColor);
    }

    @Override
    protected void renderLabels(PoseStack graphics, int mouseX, int mouseY) {
        // All labels rendered cleanly in renderBg with theme colors
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            AquariumBlockEntity aquarium = this.menu.getBlockEntity();
            if (aquarium != null) {
                List<AquariumFishEntry> fish = aquarium.getFishList();
                int end = Math.min(fish.size(), scrollOffset + VISIBLE_ROWS);
                int rx = this.leftPos + 11;
                int rw = PANEL_W - 22;
                int btnW = 42;
                int btnH = 16;
                int btnX = rx + rw - btnW - 4;

                for (int i = scrollOffset; i < end; i++) {
                    int rowIdx = i - scrollOffset;
                    int btnY = this.topPos + LIST_TOP + rowIdx * ROW_H + 4;
                    if (mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= btnY && mouseY <= btnY + btnH) {
                        if (!playerHasEmptyBag()) return true;
                        AquariumFishEntry entry = fish.get(i);
                        ModNetworking.sendToServer(new C2SAquariumExtractFishPayload(
                                this.menu.containerId, this.menu.getControllerPos(), entry.entryId()
                        ));
                        if (this.minecraft != null && this.minecraft.player != null) {
                            this.minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK, 0.5f, 1.1f);
                        }
                        return true;
                    }
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollY) {
        AquariumBlockEntity aquarium = this.menu.getBlockEntity();
        if (aquarium != null) {
            int maxScroll = Math.max(0, aquarium.getFishCount() - VISIBLE_ROWS);
            if (maxScroll > 0) {
                int delta = scrollY > 0 ? -1 : 1;
                scrollOffset = Mth.clamp(scrollOffset + delta, 0, maxScroll);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, scrollY);
    }

    @Override
    public void render(PoseStack graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        this.renderTooltip(graphics, mouseX, mouseY);
    }
}
