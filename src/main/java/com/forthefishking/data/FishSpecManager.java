package com.forthefishking.data;

import com.forthefishking.ForTheFishKing;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Loads datapack-driven FishSpec definitions from:
 * data/&lt;ns&gt;/forthefishking/fish_specs/&lt;item_ns&gt;/&lt;item_path&gt;.json
 */
public class FishSpecManager extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "forthefishking/fish_specs";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    public static final FishSpecManager INSTANCE = new FishSpecManager();

    private volatile Map<ResourceLocation, FishSpec> specs = Collections.emptyMap();

    // ResourceManager already resolves identical paths by pack priority. For aliases,
    // load built-ins first, then external namespaces in a stable lexical order.
    static final Comparator<ResourceLocation> SPEC_ORDER = Comparator
            .comparing((ResourceLocation id) -> !id.getNamespace().equals(ForTheFishKing.MOD_ID))
            .thenComparing(ResourceLocation::toString);

    private FishSpecManager() {
        super(GSON, DIRECTORY);
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> objects, ResourceManager resourceManager, ProfilerFiller profiler) {
        Map<ResourceLocation, FishSpec> loaded = new HashMap<>();
        Map<ResourceLocation, ResourceLocation> sources = new HashMap<>();
        for (ResourceLocation fileId : objects.keySet().stream().sorted(SPEC_ORDER).toList()) {
            ResourceLocation targetItemId = resolveTargetItemId(fileId);
            if (targetItemId == null) {
                ForTheFishKing.LOGGER.warn("Skipping FishSpec with invalid target item path: {}", fileId);
                continue;
            }
            FishSpec.CODEC.parse(JsonOps.INSTANCE, objects.get(fileId))
                    .resultOrPartial(err -> ForTheFishKing.LOGGER.error("Failed to parse FishSpec {} (item {}): {}", fileId, targetItemId, err))
                    .ifPresent(spec -> {
                        ResourceLocation previous = sources.put(targetItemId, fileId);
                        if (previous != null) {
                            ForTheFishKing.LOGGER.warn("Conflicting fish specs for {}. Using {} instead of {}",
                                    targetItemId, fileId, previous);
                        }
                        loaded.put(targetItemId, spec);
                    });
        }
        this.specs = Collections.unmodifiableMap(loaded);
        ForTheFishKing.LOGGER.info("Loaded {} FishSpec definitions", this.specs.size());
    }

    /**
     * Maps datapack file id {@code <pack_ns>:<item_ns>/<item_path>} to {@code <item_ns>:<item_path>}.
     * Falls back to {@code fileId} directly if no slash is present.
     */
    public static ResourceLocation resolveTargetItemId(ResourceLocation fileId) {
        String path = fileId.getPath();
        int slash = path.indexOf('/');
        if (slash > 0 && slash < path.length() - 1) {
            String itemNs = path.substring(0, slash);
            String itemPath = path.substring(slash + 1);
            return ResourceLocation.tryBuild(itemNs, itemPath);
        }
        return fileId;
    }

    public Optional<FishSpec> findExact(ResourceLocation itemId) {
        return Optional.ofNullable(specs.get(itemId));
    }

    public FishSpec resolve(ItemStack stack) {
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
        FishSpec exact = specs.get(itemId);
        if (exact != null) {
            return exact;
        }
        return FishSpec.fallbackForRarity(stack.getRarity());
    }

    public FishSpec resolve(ResourceLocation itemId) {
        FishSpec exact = specs.get(itemId);
        if (exact != null) {
            return exact;
        }
        if (BuiltInRegistries.ITEM.containsKey(itemId)) {
            ItemStack sample = new ItemStack(BuiltInRegistries.ITEM.get(itemId));
            return FishSpec.fallbackForRarity(sample.getRarity());
        }
        return FishSpec.fallbackForRarity(Rarity.COMMON);
    }

    public Map<ResourceLocation, FishSpec> getAllSpecs() {
        return specs;
    }

    /**
     * Updates the local cache on the client when receiving a server sync packet.
     */
    public void replaceFromServerSync(Map<ResourceLocation, FishSpec> synced) {
        this.specs = Collections.unmodifiableMap(new HashMap<>(synced));
    }
}
