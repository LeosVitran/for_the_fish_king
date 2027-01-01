package com.forthefishking.item;

import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class FishSpecimenItem extends Item {
    public static final String TAG_SPECIMEN_DATA = "SpecimenData";

    private static volatile Supplier<IClientItemExtensions> clientExtensionsSupplier = () -> IClientItemExtensions.DEFAULT;

    public FishSpecimenItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static void setClientExtensionsSupplier(Supplier<IClientItemExtensions> supplier) {
        clientExtensionsSupplier = supplier != null ? supplier : () -> IClientItemExtensions.DEFAULT;
    }

    @Override
    public void initializeClient(Consumer<IClientItemExtensions> consumer) {
        clientRenderer(consumer);
    }

    static void clientRenderer(Consumer<IClientItemExtensions> consumer) {
        consumer.accept(clientExtensionsSupplier.get());
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return 72000;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.NONE;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand == InteractionHand.OFF_HAND || getSpecimenData(stack).isEmpty()) {
            return InteractionResultHolder.pass(stack);
        }
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    public static ItemStack createStack(SpecimenData data) {
        ItemStack stack = new ItemStack(ModItems.FISH_SPECIMEN.get());
        stack.getOrCreateTag().put(TAG_SPECIMEN_DATA, data.toTag());
        return stack;
    }

    public static Optional<SpecimenData> getSpecimenData(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !stack.hasTag()) {
            return Optional.empty();
        }
        CompoundTag tag = stack.getTag();
        if (tag == null || !tag.contains(TAG_SPECIMEN_DATA, Tag.TAG_COMPOUND)) {
            return Optional.empty();
        }
        return SpecimenData.fromTag(tag.getCompound(TAG_SPECIMEN_DATA));
    }

    public static ItemStack getSourceItemStack(ItemStack specimenStack) {
        return getSpecimenData(specimenStack)
                .map(SpecimenData::sourceItem)
                .map(net.minecraftforge.registries.ForgeRegistries.ITEMS::getValue)
                .map(ItemStack::new)
                .orElse(ItemStack.EMPTY);
    }

    public static Component resolveFishDisplayName(ResourceLocation sourceItemId) {
        Item item = sourceItemId != null ? net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(sourceItemId) : null;
        if (item != null && item != net.minecraft.world.item.Items.AIR) {
            return item.getName(new ItemStack(item));
        }
        return Component.literal(sourceItemId != null ? sourceItemId.getPath() : "fish");
    }

    @Override
    public Component getName(ItemStack stack) {
        Optional<SpecimenData> dataOpt = getSpecimenData(stack);
        if (dataOpt.isEmpty()) {
            return super.getName(stack);
        }
        SpecimenData data = dataOpt.get();
        Component fishName = resolveFishDisplayName(data.sourceItem());
        FishTier tier = data.tier();
        String key = tier.isFishKing()
                ? "item.forthefishking.fish_specimen.named_king"
                : "item.forthefishking.fish_specimen.named";
        MutableComponent base = Component.translatable(key, tier.displayName(), fishName)
                .withStyle(tier.chatFormatting());
        if (data.variant().isVariant()) {
            return data.variant().displayName()
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(base);
        }
        return base;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return getSpecimenData(stack)
                .map(data -> data.tier().isFishKing()
                        || data.isPersonalRecord()
                        || data.variant().isFantasy()
                        || data.variant() == FishVariant.GOLDEN)
                .orElse(false);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        Optional<SpecimenData> dataOpt = getSpecimenData(stack);
        if (dataOpt.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.forthefishking.specimen.empty")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }

        SpecimenData data = dataOpt.get();
        MutableComponent tierLine = Component.translatable("tooltip.forthefishking.specimen.tier", data.tier().displayName())
                .withStyle(ChatFormatting.GRAY);
        if (data.isPersonalRecord()) {
            tierLine.append(Component.literal(" "))
                    .append(Component.translatable("tooltip.forthefishking.specimen.record_badge")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }
        tooltip.add(tierLine);

        if (data.variant().isVariant()) {
            String varKey = switch (data.variant().category()) {
                case FANTASY -> "tooltip.forthefishking.specimen.variant_fantasy";
                case REALISTIC -> "tooltip.forthefishking.specimen.variant_realistic";
                default -> "tooltip.forthefishking.specimen.variant_common";
            };
            tooltip.add(Component.translatable(varKey, data.variant().displayName())
                    .withStyle(data.variant().isFantasy() ? ChatFormatting.LIGHT_PURPLE : ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.translatable("tooltip.forthefishking.specimen.variant_common", data.variant().displayName())
                    .withStyle(ChatFormatting.GRAY));
        }

        tooltip.add(Component.translatable("tooltip.forthefishking.specimen.length",
                Component.literal(data.formattedLength()).withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.GRAY));

        tooltip.add(Component.translatable("tooltip.forthefishking.specimen.weight",
                Component.literal(data.formattedWeight()).withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.GRAY));

        if (!data.catcherName().isEmpty()) {
            tooltip.add(Component.translatable("tooltip.forthefishking.specimen.catcher",
                    Component.literal(data.catcherName()).withStyle(ChatFormatting.AQUA))
                    .withStyle(ChatFormatting.GRAY));
        }

        Component biomeName = Component.translatable("biome." + data.biomeId().getNamespace() + "." + data.biomeId().getPath());
        tooltip.add(Component.translatable("tooltip.forthefishking.specimen.origin",
                biomeName.copy().withStyle(ChatFormatting.GREEN),
                Component.literal(String.valueOf(data.caughtGameDay())).withStyle(ChatFormatting.YELLOW))
                .withStyle(ChatFormatting.GRAY));

        tooltip.add(Component.translatable("tooltip.forthefishking.specimen.mount_hint")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
