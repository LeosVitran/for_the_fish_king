package com.forthefishking.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * Portable Fishing Journal book displaying discovered fish species, catch counts,
 * Fish King counts, and separate Longest / Heaviest personal records.
 */
public class FishingJournalItem extends Item {
    private static volatile Runnable clientOpenJournalCallback = () -> {};

    public FishingJournalItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static void setClientOpenCallback(Runnable callback) {
        clientOpenJournalCallback = callback != null ? callback : () -> {};
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            clientOpenJournalCallback.run();
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.forthefishking.journal.usage")
                .withStyle(ChatFormatting.GRAY));
    }
}
