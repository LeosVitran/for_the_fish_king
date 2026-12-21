package com.forthefishking.item;

import com.forthefishking.menu.SpecimenCaseMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.List;

/**
 * Portable 18-slot storage case dedicated to unstackable {@link FishSpecimenItem} trophies.
 */
public class SpecimenCaseItem extends Item {

    public SpecimenCaseItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide() && player instanceof ServerPlayer serverPlayer) {
            int lockedSlot = hand == InteractionHand.OFF_HAND
                    ? Inventory.SLOT_OFFHAND
                    : player.getInventory().selected;
            serverPlayer.openMenu(
                    new SimpleMenuProvider(
                            (id, inv, p) -> new SpecimenCaseMenu(id, inv, lockedSlot),
                            stack.getHoverName()
                    ),
                    buf -> buf.writeVarInt(lockedSlot)
            );
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        List<ItemStack> stored = new ArrayList<>();
        for (ItemStack item : contents.nonEmptyItems()) {
            stored.add(item);
        }

        tooltip.add(Component.translatable("tooltip.forthefishking.case.capacity",
                stored.size(), SpecimenCaseMenu.CASE_SLOTS)
                .withStyle(ChatFormatting.AQUA));

        int previewLimit = Math.min(3, stored.size());
        for (int i = 0; i < previewLimit; i++) {
            ItemStack item = stored.get(i);
            String extra = FishSpecimenItem.getSpecimenData(item)
                    .map(d -> " (" + d.formattedLength() + ")")
                    .orElse("");
            tooltip.add(Component.literal(" • ")
                    .append(item.getHoverName())
                    .append(Component.literal(extra).withStyle(ChatFormatting.GRAY)));
        }
        if (stored.size() > previewLimit) {
            tooltip.add(Component.translatable("tooltip.forthefishking.case.more", stored.size() - previewLimit)
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }

        tooltip.add(Component.translatable("tooltip.forthefishking.case.usage")
                .withStyle(ChatFormatting.GRAY));
    }
}
