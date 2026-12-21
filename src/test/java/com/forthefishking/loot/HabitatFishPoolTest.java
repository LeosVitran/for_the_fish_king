package com.forthefishking.loot;

import com.forthefishking.data.ModFishSpecies;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HabitatFishPoolTest {

    @Test
    void everyOriginalFishSpeciesIsObtainableInAtLeastOneHabitat() {
        Set<ModFishSpecies> obtainable = EnumSet.noneOf(ModFishSpecies.class);
        for (ModFishSpecies.Habitat habitat : ModFishSpecies.Habitat.values()) {
            var candidates = HabitatFishPool.candidatesFor(habitat);
            assertFalse(candidates.isEmpty(), "Habitat pool must not be empty: " + habitat);
            obtainable.addAll(candidates);
        }
        assertEquals(EnumSet.allOf(ModFishSpecies.class), obtainable,
                "Every Phase 2 fish species must be obtainable through fishing loot habitats");
    }

    @Test
    void habitatClassificationPrioritizesNetherCaveAndOceanCorrectly() {
        assertEquals(ModFishSpecies.Habitat.NETHER,
                HabitatFishPool.classify(true, false, false, false, false, false, false, 64, false));
        assertEquals(ModFishSpecies.Habitat.CAVE,
                HabitatFishPool.classify(false, false, false, false, false, false, false, 20, false));
        assertEquals(ModFishSpecies.Habitat.DEEP_OCEAN,
                HabitatFishPool.classify(false, true, true, false, false, false, false, 62, true));
        assertEquals(ModFishSpecies.Habitat.JUNGLE,
                HabitatFishPool.classify(false, false, false, true, false, false, false, 64, true));
        assertEquals(ModFishSpecies.Habitat.SWAMP,
                HabitatFishPool.classify(false, false, false, false, true, false, false, 63, true));
        assertEquals(ModFishSpecies.Habitat.COLD,
                HabitatFishPool.classify(false, false, false, false, false, false, true, 64, true));
        assertEquals(ModFishSpecies.Habitat.FRESHWATER,
                HabitatFishPool.classify(false, false, false, false, false, false, false, 64, true));
    }
}
