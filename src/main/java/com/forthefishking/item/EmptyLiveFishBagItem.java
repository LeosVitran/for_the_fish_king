package com.forthefishking.item;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Stackable (max 16) empty live-fish transport bag.
 * Carrying at least one enables the "[Keep Live]" catch decision option when fishing,
 * and right-clicking an aquarium glass or controller scoops out the aimed fish.
 */
public class EmptyLiveFishBagItem extends Item {

    public EmptyLiveFishBagItem(Properties properties) {
        super(properties.stacksTo(16));
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.forthefishking.empty_live_bag.fishing")
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.forthefishking.empty_live_bag.scoop")
                .withStyle(ChatFormatting.GRAY));
    }
}
