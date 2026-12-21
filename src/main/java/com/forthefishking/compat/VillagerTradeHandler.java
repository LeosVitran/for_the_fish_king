package com.forthefishking.compat;

import com.forthefishking.data.ModFishSpecies;
import com.forthefishking.registry.ModItems;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;

import java.util.List;

/**
 * Appends Fisherman villager trades for our stackable filleted original fish and Oak Specimen Mounts.
 */
public final class VillagerTradeHandler {

    @SubscribeEvent
    public void onVillagerTrades(VillagerTradesEvent event) {
        if (event.getType() != VillagerProfession.FISHERMAN) {
            return;
        }

        // Level 1 (Novice): buy freshwater fish for emeralds, sell oak specimen mount
        List<VillagerTrades.ItemListing> level1 = event.getTrades().get(1);
        if (level1 != null) {
            level1.add((trader, rand) -> new MerchantOffer(
                    new ItemCost(ModItems.rawFish(ModFishSpecies.LARGEMOUTH_BASS).get(), 6),
                    new ItemStack(Items.EMERALD, 1),
                    16, 2, 0.05f
            ));
            level1.add((trader, rand) -> new MerchantOffer(
                    new ItemCost(ModItems.rawFish(ModFishSpecies.RAINBOW_TROUT).get(), 6),
                    new ItemStack(Items.EMERALD, 1),
                    16, 2, 0.05f
            ));
            level1.add((trader, rand) -> new MerchantOffer(
                    new ItemCost(Items.EMERALD, 2),
                    new ItemStack(ModItems.OAK_SPECIMEN_MOUNT.get(), 1),
                    12, 3, 0.05f
            ));
        }

        // Level 2 (Apprentice): buy river/swamp/ocean catches
        List<VillagerTrades.ItemListing> level2 = event.getTrades().get(2);
        if (level2 != null) {
            level2.add((trader, rand) -> new MerchantOffer(
                    new ItemCost(ModItems.rawFish(ModFishSpecies.NORTHERN_PIKE).get(), 5),
                    new ItemStack(Items.EMERALD, 1),
                    12, 10, 0.05f
            ));
            level2.add((trader, rand) -> new MerchantOffer(
                    new ItemCost(ModItems.rawFish(ModFishSpecies.HAIRTAIL).get(), 5),
                    new ItemStack(Items.EMERALD, 1),
                    12, 10, 0.05f
            ));
        }

        // Level 3 (Journeyman): buy giant apex & rare catches for higher emerald rewards
        List<VillagerTrades.ItemListing> level3 = event.getTrades().get(3);
        if (level3 != null) {
            level3.add((trader, rand) -> new MerchantOffer(
                    new ItemCost(ModItems.rawFish(ModFishSpecies.BLUEFIN_TUNA).get(), 3),
                    new ItemStack(Items.EMERALD, 2),
                    10, 15, 0.05f
            ));
            level3.add((trader, rand) -> new MerchantOffer(
                    new ItemCost(ModItems.rawFish(ModFishSpecies.ARAPAIMA).get(), 3),
                    new ItemStack(Items.EMERALD, 2),
                    10, 15, 0.05f
            ));
        }
    }
}
