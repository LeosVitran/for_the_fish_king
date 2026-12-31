package com.forthefishking.data;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FishSpecPriorityTest {
    @Test
    void externalAliasesOverrideBuiltinsInStableNamespaceOrder() {
        var builtin = new ResourceLocation("forthefishking:minecraft/cod");
        var first = new ResourceLocation("aaa:minecraft/cod");
        var last = new ResourceLocation("zzz:minecraft/cod");
        for (var ids : List.of(List.of(first, builtin, last), List.of(last, first, builtin))) {
            assertEquals(List.of(builtin, first, last), ids.stream().sorted(FishSpecManager.SPEC_ORDER).toList());
        }
    }

    @Test
    void externalSpecIsLoadedEvenWithoutItemRegistry() {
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
                    new ResourceLocation("forthefishking:minecraft/stick"), regular,
                    new ResourceLocation("aaa:minecraft/stick"), override,
                    new ResourceLocation("aaa:minecraft/cooked_cod"), override), null, null);
            assertEquals(165f, manager.findExact(new ResourceLocation("minecraft:stick")).orElseThrow().maxLengthCm());
            assertTrue(ModTags.hasExcludedPathPattern("cooked_cod"));
        } finally {
            manager.replaceFromServerSync(previous);
        }
    }
}
