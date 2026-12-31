package com.forthefishking.item;

import com.forthefishking.aquarium.AquariumGeometry;
import com.forthefishking.core.FishHabitat;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.LiveFishData;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;
import java.util.Optional;

/**
 * Unstackable (max 1) sealed transport bag holding a live ornamental fish ({@link LiveFishData}).
 * Strictly excluded from {@code #minecraft:fishes} and {@code #c:foods/raw_fish} to prevent accidental
 * eating, smelting, or feeding to cats.
 */
public class LiveFishBagItem extends Item {
    @Override
    public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        FishSpecimenItem.clientRenderer(consumer);
    }


    public LiveFishBagItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    public static ItemStack createStack(LiveFishData liveData) {
        ItemStack stack = new ItemStack(ModItems.LIVE_FISH_BAG.get());
        LiveFishData.CODEC.encodeStart(NbtOps.INSTANCE, liveData).result()
                .ifPresent(data -> stack.getOrCreateTag().put("LiveFish", data));
        return stack;
    }

    public static ItemStack createWildStack(SpecimenData specimen) {
        return createStack(LiveFishData.wild(specimen));
    }

    public static Optional<LiveFishData> getLiveFishData(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }
        if (!stack.hasTag() || !stack.getTag().contains("LiveFish")) return Optional.empty();
        return LiveFishData.CODEC.parse(NbtOps.INSTANCE, stack.getTag().get("LiveFish")).result();
    }

    public static Optional<SpecimenData> getSpecimenData(ItemStack stack) {
        return getLiveFishData(stack).map(LiveFishData::specimen);
    }

    public static ItemStack getSourceItemStack(ItemStack bagStack) {
        return getSpecimenData(bagStack)
                .map(SpecimenData::sourceItem)
                .flatMap(BuiltInRegistries.ITEM::getOptional)
                .map(ItemStack::new)
                .orElse(ItemStack.EMPTY);
    }

    public static float displayLength(LiveFishData live) {
        SpecimenData data = live.specimen();
        return FishSpec.computeMetricLengthBlocks(data.lengthCm())
                * FishSpecManager.INSTANCE.resolve(data.sourceItem()).renderScaleMultiplier();
    }

    public static FishHabitat resolveHabitat(LiveFishData liveData) {
        if (liveData == null) {
            return FishHabitat.WATER;
        }
        FishSpec spec = FishSpecManager.INSTANCE.resolve(liveData.specimen().sourceItem());
        return spec.resolveHabitat(liveData.specimen().sourceItem());
    }

    @Override
    public Component getName(ItemStack stack) {
        Optional<LiveFishData> dataOpt = getLiveFishData(stack);
        if (dataOpt.isEmpty()) {
            return super.getName(stack);
        }
        SpecimenData data = dataOpt.get().specimen();
        Component fishName = FishSpecimenItem.resolveFishDisplayName(data.sourceItem());
        FishTier tier = data.tier();
        String key = tier.isFishKing()
                ? "item.forthefishking.live_fish_bag.named_king"
                : "item.forthefishking.live_fish_bag.named";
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
    public void appendHoverText(ItemStack stack, net.minecraft.world.level.Level level, List<Component> tooltip, TooltipFlag flag) {
        Optional<LiveFishData> liveOpt = getLiveFishData(stack);
        if (liveOpt.isEmpty()) {
            tooltip.add(Component.translatable("tooltip.forthefishking.live_bag.empty")
                    .withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            return;
        }

        LiveFishData live = liveOpt.get();
        SpecimenData data = live.specimen();
        FishHabitat habitat = resolveHabitat(live);

        MutableComponent tierLine = Component.translatable("tooltip.forthefishking.specimen.tier", data.tier().displayName())
                .withStyle(ChatFormatting.GRAY);
        if (data.isPersonalRecord()) {
            tierLine.append(Component.literal(" "))
                    .append(Component.translatable("tooltip.forthefishking.specimen.record_badge")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }
        tooltip.add(tierLine);

        tooltip.add(Component.translatable("tooltip.forthefishking.live_bag.habitat", habitat.displayName())
                .withStyle(ChatFormatting.GRAY));

        float length = displayLength(live);
        int reqHoriz = (int) Math.ceil(AquariumGeometry.requiredHorizontalSpan(length));
        int reqTurn = (int) Math.ceil(AquariumGeometry.requiredTurningSpan(length));
        int reqHeight = (int) Math.ceil(AquariumGeometry.requiredHeight(length));
        tooltip.add(Component.translatable(
                "tooltip.forthefishking.live_bag.tank_size",
                Component.literal(String.valueOf(reqHoriz)).withStyle(ChatFormatting.AQUA),
                Component.literal(String.valueOf(reqTurn)).withStyle(ChatFormatting.AQUA),
                Component.literal(String.valueOf(reqHeight)).withStyle(ChatFormatting.AQUA)
        ).withStyle(ChatFormatting.GRAY));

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

        tooltip.add(Component.translatable("tooltip.forthefishking.live_bag.usage")
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.forthefishking.live_bag.convert_hint")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
