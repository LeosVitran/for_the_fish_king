package com.forthefishking.data;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FishSpecPriorityTest {
    @Test
    void externalAliasesOverrideBuiltinsInStableNamespaceOrder() {
        var builtin = ResourceLocation.parse("forthefishking:minecraft/cod");
        var first = ResourceLocation.parse("aaa:minecraft/cod");
        var last = ResourceLocation.parse("zzz:minecraft/cod");
        for (var ids : List.of(List.of(first, builtin, last), List.of(last, first, builtin))) {
            assertEquals(List.of(builtin, first, last), ids.stream().sorted(FishSpecManager.SPEC_ORDER).toList());
        }
    }

    @Test
    void explicitSpecQualifiesUntaggedItemButDoesNotOverrideExclusions() {
        var manager = FishSpecManager.INSTANCE;
        var previous = manager.getAllSpecs();
        var regular = JsonParser.parseString("""
                {"min_length":20,"avg_length":50,"max_length":100}
                """);
        var override = JsonParser.parseString("""
                {"min_length":35,"avg_length":75,"max_length":165}
                """);
        try {
            manager.apply(Map.of(
                    ResourceLocation.parse("forthefishking:minecraft/stick"), regular,
                    ResourceLocation.parse("aaa:minecraft/stick"), override,
                    ResourceLocation.parse("aaa:minecraft/cooked_cod"), override), null, null);
            var untagged = new ItemStack(Items.STICK);
            assertEquals(165f, manager.resolve(untagged).maxLengthCm());
            assertTrue(ModTags.isEligibleFish(untagged));
            assertFalse(ModTags.isEligibleFish(new ItemStack(Items.COOKED_COD)));
        } finally {
            manager.replaceFromServerSync(previous);
        }
    }
}
