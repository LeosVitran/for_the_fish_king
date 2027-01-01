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
    public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level, List<Component> tooltip, TooltipFlag flag) {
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

    record BaitSlot<T>(T bait, double luckBonus, int count) {}

    record ResolvedBait<T>(@Nullable T activeBait, int activeCount, int totalCount) {
        boolean hasBait() {
            return activeBait != null && activeCount > 0 && totalCount > 0;
        }

        boolean hasMultipleTypes() {
            return hasBait() && totalCount > activeCount;
        }
    }

    static <T> ResolvedBait<T> resolveBait(@Nullable BaitSlot<T> offhand, Iterable<BaitSlot<T>> otherSlots) {
        T activeBait = null;
        double bestLuck = Double.NEGATIVE_INFINITY;
        if (offhand != null && offhand.bait() != null && offhand.count() > 0) {
            activeBait = offhand.bait();
        } else if (otherSlots != null) {
            for (BaitSlot<T> slot : otherSlots) {
                if (slot != null && slot.bait() != null && slot.count() > 0) {
                    if (activeBait == null || slot.luckBonus() > bestLuck) {
                        activeBait = slot.bait();
                        bestLuck = slot.luckBonus();
                    }
                }
            }
        }
        if (activeBait == null) {
            return new ResolvedBait<>(null, 0, 0);
        }

        int activeCount = 0;
        int totalCount = 0;
        if (offhand != null && offhand.bait() != null && offhand.count() > 0) {
            totalCount += offhand.count();
            if (activeBait.equals(offhand.bait())) {
                activeCount += offhand.count();
            }
        }
        if (otherSlots != null) {
            for (BaitSlot<T> slot : otherSlots) {
                if (slot != null && slot.bait() != null && slot.count() > 0) {
                    totalCount += slot.count();
                    if (activeBait.equals(slot.bait())) {
                        activeCount += slot.count();
                    }
                }
            }
        }
        if (activeCount <= 0 || totalCount <= 0) {
            return new ResolvedBait<>(null, 0, 0);
        }
        return new ResolvedBait<>(activeBait, activeCount, totalCount);
    }

    public static BaitSummary summarizeBait(@Nullable ItemStack offhand, Iterable<ItemStack> otherStacks) {
        BaitSlot<TrophyBaitItem> offSlot = toBaitSlot(offhand);
        List<BaitSlot<TrophyBaitItem>> otherSlots = new ArrayList<>();
        if (otherStacks != null) {
            for (ItemStack stack : otherStacks) {
                BaitSlot<TrophyBaitItem> slot = toBaitSlot(stack);
                if (slot != null) {
                    otherSlots.add(slot);
                }
            }
        }
        ResolvedBait<TrophyBaitItem> resolved = resolveBait(offSlot, otherSlots);
        return resolved.hasBait()
                ? new BaitSummary(resolved.activeBait(), resolved.activeCount(), resolved.totalCount())
                : BaitSummary.EMPTY;
    }

    @Nullable
    private static BaitSlot<TrophyBaitItem> toBaitSlot(@Nullable ItemStack stack) {
        if (stack != null && !stack.isEmpty() && stack.getItem() instanceof TrophyBaitItem bait) {
            return new BaitSlot<>(bait, bait.luckBonus(), stack.getCount());
        }
        return null;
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
