package com.forthefishking.loot;

import com.forthefishking.config.ModServerConfig;
import com.forthefishking.data.ModFishSpecies;
import com.forthefishking.registry.ModItems;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

import java.util.List;

/**
 * Non-invasive NeoForge Global Loot Modifier injecting biome-appropriate original fish into
 * {@code minecraft:gameplay/fishing/fish} without overwriting vanilla or other mods' fishing loot tables.
 */
public class FishKingLootModifier extends LootModifier {

    public static final MapCodec<FishKingLootModifier> CODEC = RecordCodecBuilder.mapCodec(instance ->
            codecStart(instance).apply(instance, FishKingLootModifier::new));

    public FishKingLootModifier(LootItemCondition[] conditionsIn) {
        super(conditionsIn);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        double chance = ModServerConfig.ORIGINAL_FISH_REPLACE_CHANCE.get();
        if (chance <= 0.0 || generatedLoot.isEmpty()) {
            return generatedLoot;
        }

        // Only replace vanilla fish slots so treasure/junk and modded fish remain undisturbed
        int fishIndex = -1;
        for (int i = 0; i < generatedLoot.size(); i++) {
            ItemStack candidate = generatedLoot.get(i);
            if (!candidate.isEmpty() && candidate.is(ItemTags.FISHES)) {
                fishIndex = i;
                break;
            }
        }
        if (fishIndex < 0) {
            return generatedLoot;
        }

        if (context.getRandom().nextDouble() >= chance) {
            return generatedLoot;
        }

        Vec3 origin = context.getParamOrNull(LootContextParams.ORIGIN);
        BlockPos pos = origin != null ? BlockPos.containing(origin) : BlockPos.ZERO;
        List<ModFishSpecies> pool = HabitatFishPool.resolveCandidates(context.getLevel(), pos);
        if (pool.isEmpty()) {
            return generatedLoot;
        }

        ModFishSpecies chosen = pool.get(context.getRandom().nextInt(pool.size()));
        generatedLoot.set(fishIndex, new ItemStack(ModItems.rawFish(chosen).get()));
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
