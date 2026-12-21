package com.forthefishking.loot;

import com.forthefishking.data.ModFishSpecies;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

import java.util.List;

/**
 * Resolves biome, dimension, and depth into curated Phase 2 fish species candidates.
 */
public final class HabitatFishPool {

    private static final List<ModFishSpecies> NETHER_POOL = List.of(
            ModFishSpecies.MAGMA_BONEFISH,
            ModFishSpecies.OBSIDIAN_SCALEFISH
    );

    private static final List<ModFishSpecies> CAVE_POOL = List.of(
            ModFishSpecies.GLOWING_CAVE_BLINDFISH,
            ModFishSpecies.GLOWING_CAVE_BLINDFISH,
            ModFishSpecies.GIANT_CATFISH
    );

    private static final List<ModFishSpecies> DEEP_OCEAN_POOL = List.of(
            ModFishSpecies.BLUEFIN_TUNA,
            ModFishSpecies.HAIRTAIL,
            ModFishSpecies.DEEPSEA_ANGLERFISH,
            ModFishSpecies.DEEPSEA_ANGLERFISH
    );

    private static final List<ModFishSpecies> OCEAN_POOL = List.of(
            ModFishSpecies.BLUEFIN_TUNA,
            ModFishSpecies.HAIRTAIL,
            ModFishSpecies.HAIRTAIL
    );

    private static final List<ModFishSpecies> JUNGLE_POOL = List.of(
            ModFishSpecies.ARAPAIMA,
            ModFishSpecies.ARAPAIMA,
            ModFishSpecies.GIANT_CATFISH,
            ModFishSpecies.LARGEMOUTH_BASS
    );

    private static final List<ModFishSpecies> SWAMP_POOL = List.of(
            ModFishSpecies.NORTHERN_PIKE,
            ModFishSpecies.NORTHERN_PIKE,
            ModFishSpecies.RIVER_EEL,
            ModFishSpecies.GIANT_CATFISH
    );

    private static final List<ModFishSpecies> COLD_POOL = List.of(
            ModFishSpecies.ARCTIC_CHAR,
            ModFishSpecies.ARCTIC_CHAR,
            ModFishSpecies.RAINBOW_TROUT,
            ModFishSpecies.NORTHERN_PIKE
    );

    private static final List<ModFishSpecies> FRESHWATER_POOL = List.of(
            ModFishSpecies.LARGEMOUTH_BASS,
            ModFishSpecies.RAINBOW_TROUT,
            ModFishSpecies.GIANT_KOI,
            ModFishSpecies.RIVER_EEL,
            ModFishSpecies.GIANT_CATFISH
    );

    private HabitatFishPool() {}

    public static ModFishSpecies.Habitat classify(
            boolean isNether,
            boolean isDeepOcean,
            boolean isOcean,
            boolean isJungle,
            boolean isSwamp,
            boolean isCaveBiome,
            boolean isCold,
            int posY,
            boolean canSeeSky
    ) {
        if (isNether) {
            return ModFishSpecies.Habitat.NETHER;
        }
        if (isCaveBiome || (!canSeeSky && posY < 48)) {
            return ModFishSpecies.Habitat.CAVE;
        }
        if (isDeepOcean) {
            return ModFishSpecies.Habitat.DEEP_OCEAN;
        }
        if (isOcean) {
            return ModFishSpecies.Habitat.OCEAN;
        }
        if (isJungle) {
            return ModFishSpecies.Habitat.JUNGLE;
        }
        if (isSwamp) {
            return ModFishSpecies.Habitat.SWAMP;
        }
        if (isCold) {
            return ModFishSpecies.Habitat.COLD;
        }
        return ModFishSpecies.Habitat.FRESHWATER;
    }

    public static List<ModFishSpecies> candidatesFor(ModFishSpecies.Habitat habitat) {
        return switch (habitat) {
            case NETHER -> NETHER_POOL;
            case CAVE -> CAVE_POOL;
            case DEEP_OCEAN -> DEEP_OCEAN_POOL;
            case OCEAN -> OCEAN_POOL;
            case JUNGLE -> JUNGLE_POOL;
            case SWAMP -> SWAMP_POOL;
            case COLD -> COLD_POOL;
            case FRESHWATER -> FRESHWATER_POOL;
        };
    }

    public static List<ModFishSpecies> resolveCandidates(ServerLevel level, BlockPos pos) {
        boolean isNether = level.dimension() == Level.NETHER;
        Holder<Biome> biomeHolder = level.getBiome(pos);
        ResourceLocation biomeId = biomeHolder.unwrapKey()
                .map(key -> key.location())
                .orElse(ResourceLocation.withDefaultNamespace("plains"));
        String path = biomeId.getPath();

        boolean isDeepOcean = biomeHolder.is(BiomeTags.IS_DEEP_OCEAN);
        boolean isOcean = biomeHolder.is(BiomeTags.IS_OCEAN) || biomeHolder.is(BiomeTags.IS_BEACH);
        boolean isJungle = biomeHolder.is(BiomeTags.IS_JUNGLE);
        boolean isSwamp = path.contains("swamp") || path.contains("marsh") || path.contains("bog");
        boolean isCaveBiome = path.contains("cave") || path.contains("deep_dark");
        boolean isCold = biomeHolder.value().getBaseTemperature() <= 0.15f
                || path.contains("snow") || path.contains("frozen") || path.contains("ice");

        ModFishSpecies.Habitat habitat = classify(
                isNether, isDeepOcean, isOcean, isJungle, isSwamp, isCaveBiome, isCold,
                pos.getY(), level.canSeeSky(pos)
        );
        return candidatesFor(habitat);
    }
}
