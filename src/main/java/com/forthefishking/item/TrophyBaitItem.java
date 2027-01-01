package com.forthefishking.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Consumable trophy fishing bait automatically used from offhand or inventory when reeling in a fish.
 * Never wasted on missed bites or junk catches.
 */
public class TrophyBaitItem extends Item {
    private final double luckBonus;
    private final boolean foil;

    public record BaitMatch(ItemStack stack, TrophyBaitItem bait) {}

    public record BaitSummary(@Nullable TrophyBaitItem activeBait, int activeCount, int totalCount) {
        public static final BaitSummary EMPTY = new BaitSummary(null, 0, 0);

        public boolean hasBait() {
            return activeBait != null && activeCount > 0 && totalCount > 0;
        }

        public boolean hasMultipleTypes() {
            return hasBait() && totalCount > activeCount;
        }
    }

    public TrophyBaitItem(double luckBonus, boolean foil, Properties properties) {
        super(properties);
        this.luckBonus = luckBonus;
        this.foil = foil;
    }

    public double luckBonus() {
        return luckBonus;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return foil || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.forthefishking.bait.bonus",
                String.format(Locale.ROOT, "+%.1f", luckBonus))
                .withStyle(foil ? ChatFormatting.GOLD : ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.forthefishking.bait.usage")
                .withStyle(ChatFormatting.GRAY));
    }

    /**
     * Finds the strongest bait available to the player (offhand takes priority, otherwise highest bonus in inventory).
     */
    public static Optional<BaitMatch> findBestBait(Player player) {
        if (player == null) {
            return Optional.empty();
        }
        ItemStack offhand = player.getOffhandItem();
        if (!offhand.isEmpty() && offhand.getItem() instanceof TrophyBaitItem offBait) {
            return Optional.of(new BaitMatch(offhand, offBait));
        }

        BaitMatch best = null;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack candidate = inv.getItem(i);
            if (!candidate.isEmpty() && candidate.getItem() instanceof TrophyBaitItem bait) {
                if (best == null || bait.luckBonus() > best.bait().luckBonus()) {
                    best = new BaitMatch(candidate, bait);
                }
            }
        }
        return Optional.ofNullable(best);
    }

    /**
     * Summarizes the player's currently prioritized bait (matching {@link #findBestBait(Player)})
     * along with the count of that bait type and total trophy bait remaining across offhand and inventory.
     */
    public static BaitSummary summarizeBait(@Nullable Player player) {
        if (player == null) {
            return BaitSummary.EMPTY;
        }
        Inventory inv = player.getInventory();
        ItemStack offhand = player.getOffhandItem();
        List<ItemStack> otherStacks = new ArrayList<>(inv.items.size() + inv.armor.size());
        otherStacks.addAll(inv.items);
        otherStacks.addAll(inv.armor);
        return summarizeBait(offhand, otherStacks);
    }

    /**
     * Pure inventory-slot summary helper (offhand is separate from {@code otherStacks}).
     */
    public static BaitSummary summarizeBait(@Nullable ItemStack offhand, Iterable<ItemStack> otherStacks) {
        TrophyBaitItem activeBait = null;
        if (offhand != null && !offhand.isEmpty() && offhand.getItem() instanceof TrophyBaitItem offBait) {
            activeBait = offBait;
        }

        if (activeBait == null && otherStacks != null) {
            for (ItemStack stack : otherStacks) {
                if (stack != null && !stack.isEmpty() && stack.getItem() instanceof TrophyBaitItem bait) {
                    if (activeBait == null || bait.luckBonus() > activeBait.luckBonus()) {
                        activeBait = bait;
                    }
                }
            }
        }

        if (activeBait == null) {
            return BaitSummary.EMPTY;
        }

        int activeCount = 0;
        int totalCount = 0;

        if (offhand != null && !offhand.isEmpty() && offhand.getItem() instanceof TrophyBaitItem) {
            totalCount += offhand.getCount();
            if (offhand.is(activeBait)) {
                activeCount += offhand.getCount();
            }
        }

        if (otherStacks != null) {
            for (ItemStack stack : otherStacks) {
                if (stack != null && !stack.isEmpty() && stack.getItem() instanceof TrophyBaitItem) {
                    totalCount += stack.getCount();
                    if (stack.is(activeBait)) {
                        activeCount += stack.getCount();
                    }
                }
            }
        }

        if (activeCount <= 0 || totalCount <= 0) {
            return BaitSummary.EMPTY;
        }
        return new BaitSummary(activeBait, activeCount, totalCount);
    }

    /**
     * Consumes 1 unit of the active bait (unless Creative mode) when a fish is landed and returns its luck bonus.
     */
    public static double consumeSelectedBait(ServerPlayer player, TrophyBaitItem selected) {
        if (selected == null) return 0;
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.is(selected)) {
                if (!player.getAbilities().instabuild) stack.shrink(1);
                return selected.luckBonus();
            }
        }
        // No substitution. A removed bait grants neither size nor variant bonuses.
        return 0;
    }
}
