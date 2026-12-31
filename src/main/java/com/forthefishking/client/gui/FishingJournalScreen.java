package com.forthefishking.client.gui;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.journal.FishingJournalData;
import com.forthefishking.journal.JournalStorage;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class FishingJournalScreen extends Screen {
    private static final int PANEL_W = 324;
    private static final int PANEL_H = 204;
    private static final int GRID_COLS = 4;
    private static final int GRID_ROWS = 4;
    private static final int PAGE_SIZE = GRID_COLS * GRID_ROWS;

    private enum SortMode {
        LONGEST("screen.forthefishking.journal.sort.longest"),
        HEAVIEST("screen.forthefishking.journal.sort.heaviest"),
        TIER("screen.forthefishking.journal.sort.tier"),
        COUNT("screen.forthefishking.journal.sort.count");

        final String key;

        SortMode(String key) {
            this.key = key;
        }

        SortMode next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    private SortMode sortMode = SortMode.LONGEST;
    private int page = 0;
    private ResourceLocation selectedSpecies;
    private List<Map.Entry<ResourceLocation, FishingJournalData.SpeciesRecord>> sortedEntries = List.of();
    private Button sortButton;
    private Button prevButton;
    private Button nextButton;

    public FishingJournalScreen() {
        super(Component.translatable("screen.forthefishking.journal.title"));
    }

    @Override
    protected void init() {
        refreshEntries();

        int left = (this.width - PANEL_W) / 2;
        int top = (this.height - PANEL_H) / 2;

        this.sortButton = Button.builder(sortLabel(), btn -> {
            sortMode = sortMode.next();
            page = 0;
            refreshEntries();
            btn.setMessage(sortLabel());
            updateNavButtons();
        }).bounds(left + PANEL_W - 104, top + 8, 94, 18).build();
        this.addRenderableWidget(this.sortButton);

        this.prevButton = Button.builder(Component.literal("<"), btn -> {
            if (page > 0) {
                page--;
                updateNavButtons();
            }
        }).bounds(left + 12, top + PANEL_H - 26, 22, 18).build();
        this.addRenderableWidget(this.prevButton);

        this.nextButton = Button.builder(Component.literal(">"), btn -> {
            if ((page + 1) * PAGE_SIZE < sortedEntries.size()) {
                page++;
                updateNavButtons();
            }
        }).bounds(left + 124, top + PANEL_H - 26, 22, 18).build();
        this.addRenderableWidget(this.nextButton);

        updateNavButtons();
    }

    private Component sortLabel() {
        return Component.translatable(sortMode.key);
    }

    private void updateNavButtons() {
        if (prevButton != null) {
            prevButton.active = page > 0;
        }
        if (nextButton != null) {
            nextButton.active = (page + 1) * PAGE_SIZE < sortedEntries.size();
        }
    }

    private FishingJournalData getJournal() {
        return JournalStorage.getClientJournal();
    }

    private FishingJournalData displayedJournal;
    private int displayedRevision;

    private void refreshEntries() {
        FishingJournalData journal = getJournal();
        displayedJournal = journal;
        displayedRevision = journal.revision();
        List<Map.Entry<ResourceLocation, FishingJournalData.SpeciesRecord>> list = new ArrayList<>(journal.entries().entrySet());

        Comparator<Map.Entry<ResourceLocation, FishingJournalData.SpeciesRecord>> cmp = switch (sortMode) {
            case LONGEST -> Comparator.comparingDouble((Map.Entry<ResourceLocation, FishingJournalData.SpeciesRecord> e) -> e.getValue().bestLengthCm()).reversed();
            case HEAVIEST -> Comparator.comparingDouble((Map.Entry<ResourceLocation, FishingJournalData.SpeciesRecord> e) -> e.getValue().bestWeightGrams()).reversed();
            case TIER -> Comparator.comparingInt((Map.Entry<ResourceLocation, FishingJournalData.SpeciesRecord> e) -> e.getValue().bestTier().ordinal()).reversed()
                    .thenComparing(Comparator.comparingDouble((Map.Entry<ResourceLocation, FishingJournalData.SpeciesRecord> e) -> e.getValue().bestLengthCm()).reversed());
            case COUNT -> Comparator.comparingInt((Map.Entry<ResourceLocation, FishingJournalData.SpeciesRecord> e) -> e.getValue().catchCount()).reversed();
        };
        list.sort(cmp);
        this.sortedEntries = list;

        if ((selectedSpecies == null || journal.getRecord(selectedSpecies).isEmpty()) && !list.isEmpty()) {
            selectedSpecies = list.get(0).getKey();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && !sortedEntries.isEmpty()) {
            int left = (this.width - PANEL_W) / 2;
            int top = (this.height - PANEL_H) / 2;
            int gridX = left + 14;
            int gridY = top + 46;

            int start = page * PAGE_SIZE;
            int end = Math.min(sortedEntries.size(), start + PAGE_SIZE);
            for (int i = start; i < end; i++) {
                int local = i - start;
                int col = local % GRID_COLS;
                int row = local / GRID_COLS;
                int cellX = gridX + col * 33;
                int cellY = gridY + row * 31;
                if (mouseX >= cellX && mouseX <= cellX + 28 && mouseY >= cellY && mouseY <= cellY + 28) {
                    selectedSpecies = sortedEntries.get(i).getKey();
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(guiGraphics);

        int left = (this.width - PANEL_W) / 2;
        int top = (this.height - PANEL_H) / 2;

        guiGraphics.fill(left, top, left + PANEL_W, top + PANEL_H, 0xF0241A13);
        guiGraphics.renderOutline(left, top, PANEL_W, PANEL_H, 0xFF9E7B48);
        guiGraphics.fill(left + 4, top + 34, left + PANEL_W - 4, top + 35, 0xFF7D5F39);
        guiGraphics.fill(left + 154, top + 38, left + 156, top + PANEL_H - 8, 0xAA6A5031);

        FishingJournalData journal = getJournal();
        if (journal != displayedJournal || journal.revision() != displayedRevision) refreshEntries();

        guiGraphics.drawString(this.font, this.title, left + 12, top + 10, 0xFFFFD86B, true);
        Component summary = Component.translatable(
                "screen.forthefishking.journal.summary",
                journal.discoveredSpeciesCount(),
                journal.totalCatchCount(),
                journal.totalFishKingCount()
        ).withStyle(ChatFormatting.GRAY);
        guiGraphics.drawString(this.font, summary, left + 12, top + 22, 0xFFCCCCCC, false);

        if (sortedEntries.isEmpty()) {
            Component emptyText = Component.translatable("screen.forthefishking.journal.empty")
                    .withStyle(ChatFormatting.GRAY);
            guiGraphics.drawCenteredString(this.font, emptyText, left + PANEL_W / 2, top + PANEL_H / 2, 0xFFAAAAAA);
            super.render(guiGraphics, mouseX, mouseY, partialTick);
            return;
        }

        int gridX = left + 14;
        int gridY = top + 46;
        int start = page * PAGE_SIZE;
        int end = Math.min(sortedEntries.size(), start + PAGE_SIZE);

        for (int i = start; i < end; i++) {
            Map.Entry<ResourceLocation, FishingJournalData.SpeciesRecord> entry = sortedEntries.get(i);
            ResourceLocation id = entry.getKey();
            FishingJournalData.SpeciesRecord rec = entry.getValue();

            int local = i - start;
            int col = local % GRID_COLS;
            int row = local / GRID_COLS;
            int cellX = gridX + col * 33;
            int cellY = gridY + row * 31;

            boolean isSelected = id.equals(selectedSpecies);
            boolean isHovered = mouseX >= cellX && mouseX <= cellX + 28 && mouseY >= cellY && mouseY <= cellY + 28;

            int bg = isSelected ? 0xFF4A3826 : (isHovered ? 0xFF392B1E : 0xFF2D2218);
            int border = isSelected ? 0xFFFFD86B : (0xFF000000 | (rec.bestTier().colorRgb() & 0xFFFFFF));

            guiGraphics.fill(cellX, cellY, cellX + 28, cellY + 28, bg);
            guiGraphics.renderOutline(cellX, cellY, 28, 28, border);

            Item item = ForgeRegistries.ITEMS.getValue(id);
            if (item != null) {
                guiGraphics.renderFakeItem(new ItemStack(item), cellX + 6, cellY + 6);
            }

            if (rec.fishKingCount() > 0) {
                guiGraphics.drawString(this.font, "★", cellX + 20, cellY + 2, 0xFFFFC83D, true);
            }
        }

        int totalPages = Math.max(1, (int) Math.ceil(sortedEntries.size() / (double) PAGE_SIZE));
        guiGraphics.drawCenteredString(this.font, (page + 1) + " / " + totalPages, left + 79, top + PANEL_H - 21, 0xFFD8C5A8);

        if (selectedSpecies != null) {
            journal.getRecord(selectedSpecies).ifPresent(rec -> renderDetailPanel(guiGraphics, left + 166, top + 46, selectedSpecies, rec));
        }

        super.render(guiGraphics, mouseX, mouseY, partialTick);
    }

    private void renderDetailPanel(
            GuiGraphics guiGraphics,
            int x,
            int y,
            ResourceLocation speciesId,
            FishingJournalData.SpeciesRecord rec
    ) {
        int cardW = 146;
        FishTier tier = rec.bestTier();
        int accent = 0xFF000000 | (tier.colorRgb() & 0xFFFFFF);

        guiGraphics.fill(x, y, x + cardW, y + 144, 0xFF2F241A);
        guiGraphics.fill(x, y, x + cardW, y + 2, accent);
        guiGraphics.renderOutline(x, y, cardW, 144, 0xFF6B5237);

        Item item = ForgeRegistries.ITEMS.getValue(speciesId);
        guiGraphics.fill(x + 8, y + 10, x + 32, y + 34, 0xFF211812);
        guiGraphics.renderOutline(x + 8, y + 10, 24, 24, accent);
        if (item != null) {
            guiGraphics.renderFakeItem(new ItemStack(item), x + 12, y + 14);
        }

        Component fishName = FishSpecimenItem.resolveFishDisplayName(speciesId);
        guiGraphics.drawString(this.font, fishName, x + 38, y + 12, 0xFFFFFFFF, true);
        guiGraphics.drawString(this.font, tier.displayName(), x + 38, y + 24, tier.colorRgb(), true);

        int rowY = y + 44;
        guiGraphics.fill(x + 8, rowY - 2, x + cardW - 8, rowY + 34, 0xAA1F1711);
        guiGraphics.drawString(this.font,
                Component.translatable("screen.forthefishking.journal.best_length", rec.formattedBestLength()),
                x + 12, rowY + 3, 0xFF7CE8FF, false);
        guiGraphics.drawString(this.font,
                Component.translatable("screen.forthefishking.journal.best_weight", rec.formattedBestWeight()),
                x + 12, rowY + 18, 0xFF88FF99, false);

        int metaY = rowY + 44;
        guiGraphics.drawString(this.font,
                Component.translatable("screen.forthefishking.journal.catch_count", rec.catchCount()),
                x + 10, metaY, 0xFFDDD2C0, false);
        guiGraphics.drawString(this.font,
                Component.translatable("screen.forthefishking.journal.king_count", rec.fishKingCount()),
                x + 10, metaY + 14, 0xFFFFD86B, false);
        guiGraphics.drawString(this.font,
                Component.translatable("screen.forthefishking.journal.first_day", rec.firstCaughtDay()),
                x + 10, metaY + 28, 0xFFAAAAAA, false);

        if (!rec.discoveredVariants().isEmpty()) {
            MutableComponent varsText = Component.translatable("screen.forthefishking.journal.variants");
            int shown = 0;
            for (FishVariant v : rec.discoveredVariants()) {
                if (shown > 0) {
                    varsText.append(Component.literal(" "));
                }
                varsText.append(v.displayName());
                if (++shown >= 3) {
                    break;
                }
            }
            if (rec.discoveredVariants().size() > 3) {
                varsText.append(Component.literal(" +" + (rec.discoveredVariants().size() - 3)).withStyle(ChatFormatting.GRAY));
            }
            guiGraphics.drawString(this.font, varsText, x + 10, metaY + 42, 0xFFD8D0E8, false);
        } else {
            guiGraphics.drawString(this.font,
                    Component.literal(speciesId.getNamespace()).withStyle(ChatFormatting.DARK_GRAY),
                    x + 10, metaY + 44, 0xFF777777, false);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
