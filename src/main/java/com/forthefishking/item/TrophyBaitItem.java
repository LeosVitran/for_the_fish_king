package com.forthefishking.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class TrophyBaitItem extends Item {
    private final double luckBonus;
    private final boolean foil;

    public record BaitMatch(ItemStack stack, TrophyBaitItem bait) {}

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
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.forthefishking.bait.bonus",
                String.format(Locale.ROOT, "+%.1f", luckBonus))
                .withStyle(foil ? ChatFormatting.GOLD : ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.forthefishking.bait.usage")
                .withStyle(ChatFormatting.GRAY));
    }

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

    public static double consumeBestBait(ServerPlayer player) {
        Optional<BaitMatch> matchOpt = findBestBait(player);
        if (matchOpt.isEmpty()) {
            return 0.0;
        }
        BaitMatch match = matchOpt.get();
        if (!player.getAbilities().instabuild) {
            match.stack().shrink(1);
        }
        return match.bait().luckBonus();
    }
}
