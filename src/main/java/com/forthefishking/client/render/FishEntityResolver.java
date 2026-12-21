package com.forthefishking.client.render;

import com.forthefishking.data.FishSpec;
import com.forthefishking.mixin.MobBucketItemAccessor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Universal zero-config EntityType discovery engine for modded and vanilla fish items.
 * Resolves a fish item ID into its living 3D {@link EntityType} using a 5-stage chain:
 * <ol>
 *   <li>Explicit {@link FishSpec#entityType()}</li>
 *   <li>Direct {@code ENTITY_TYPE} match with prefix/suffix normalization</li>
 *   <li>Companion {@link SpawnEggItem} lookup ({@code *_spawn_egg})</li>
 *   <li>Companion {@link MobBucketItem} lookup ({@code *_bucket})</li>
 *   <li>Direct inspection if the source item itself is a bucket or spawn egg</li>
 * </ol>
 */
public final class FishEntityResolver {
    private static final List<String> STRIP_PREFIXES = List.of("raw_", "fresh_", "live_", "wild_");
    private static final List<String> STRIP_SUFFIXES = List.of("_raw", "_item", "_meat", "_fish");

    private static final Map<ResourceLocation, Optional<EntityType<?>>> CACHE = new ConcurrentHashMap<>();

    private FishEntityResolver() {}

    public static void clearCache() {
        CACHE.clear();
    }

    public static Optional<EntityType<?>> resolve(ResourceLocation sourceItemId, FishSpec spec) {
        if (sourceItemId == null) {
            return Optional.empty();
        }
        // If FishSpec explicitly pins an entity_type, resolve it directly without mixing with auto cache
        if (spec != null && spec.entityType().isPresent()) {
            return BuiltInRegistries.ENTITY_TYPE.getOptional(spec.entityType().get());
        }
        return CACHE.computeIfAbsent(sourceItemId, FishEntityResolver::discoverAutomatically);
    }

    private static Optional<EntityType<?>> discoverAutomatically(ResourceLocation sourceItemId) {
        String ns = sourceItemId.getNamespace();
        List<String> candidates = buildCandidatePaths(sourceItemId.getPath());

        // Stage 1: Direct ENTITY_TYPE lookup in same namespace
        for (String path : candidates) {
            ResourceLocation id = ResourceLocation.tryBuild(ns, path);
            if (id != null && BuiltInRegistries.ENTITY_TYPE.containsKey(id)) {
                return Optional.of(BuiltInRegistries.ENTITY_TYPE.get(id));
            }
        }

        // Stage 2: Companion SpawnEggItem lookup (works for BetterVannilaFishes, Hybrid Aquatic, Naturalist, Tide, etc.)
        for (String path : candidates) {
            Optional<EntityType<?>> fromEgg = findViaSpawnEgg(ns, path);
            if (fromEgg.isPresent()) {
                return fromEgg;
            }
        }

        // Stage 3: Companion MobBucketItem lookup (works for mods whose fish items have companion buckets)
        for (String path : candidates) {
            Optional<EntityType<?>> fromBucket = findViaMobBucket(ns, path);
            if (fromBucket.isPresent()) {
                return fromBucket;
            }
        }

        // Stage 4: Check if the source item itself is a SpawnEggItem or MobBucketItem
        Optional<Item> selfItemOpt = BuiltInRegistries.ITEM.getOptional(sourceItemId);
        if (selfItemOpt.isPresent()) {
            Item self = selfItemOpt.get();
            if (self instanceof SpawnEggItem egg) {
                EntityType<?> type = egg.getType(new ItemStack(egg));
                if (type != null) {
                    return Optional.of(type);
                }
            } else if (self instanceof MobBucketItem bucket) {
                EntityType<?> type = ((MobBucketItemAccessor) bucket).forthefishking$getEntityType();
                if (type != null) {
                    return Optional.of(type);
                }
            }
        }

        return Optional.empty();
    }

    private static Optional<EntityType<?>> findViaSpawnEgg(String ns, String basePath) {
        List<String> eggPaths = List.of(
                basePath + "_spawn_egg",
                "spawn_egg_" + basePath,
                basePath + "_egg"
        );
        for (String eggPath : eggPaths) {
            ResourceLocation id = ResourceLocation.tryBuild(ns, eggPath);
            if (id == null) {
                continue;
            }
            Optional<Item> itemOpt = BuiltInRegistries.ITEM.getOptional(id);
            if (itemOpt.isPresent() && itemOpt.get() instanceof SpawnEggItem egg) {
                EntityType<?> type = egg.getType(new ItemStack(egg));
                if (type != null) {
                    return Optional.of(type);
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<EntityType<?>> findViaMobBucket(String ns, String basePath) {
        List<String> bucketPaths = List.of(
                basePath + "_bucket",
                "bucket_of_" + basePath,
                "bucket_" + basePath,
                basePath + "_in_a_bucket"
        );
        for (String bucketPath : bucketPaths) {
            ResourceLocation id = ResourceLocation.tryBuild(ns, bucketPath);
            if (id == null) {
                continue;
            }
            Optional<Item> itemOpt = BuiltInRegistries.ITEM.getOptional(id);
            if (itemOpt.isPresent() && itemOpt.get() instanceof MobBucketItem bucket) {
                EntityType<?> type = ((MobBucketItemAccessor) bucket).forthefishking$getEntityType();
                if (type != null) {
                    return Optional.of(type);
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Pure deterministic candidate generator for entity path matching (unit-testable).
     */
    public static List<String> buildCandidatePaths(String rawItemPath) {
        if (rawItemPath == null || rawItemPath.isBlank()) {
            return List.of();
        }
        Set<String> out = new LinkedHashSet<>();
        out.add(rawItemPath);

        String strippedPrefix = rawItemPath;
        for (String prefix : STRIP_PREFIXES) {
            if (strippedPrefix.startsWith(prefix) && strippedPrefix.length() > prefix.length()) {
                strippedPrefix = strippedPrefix.substring(prefix.length());
                out.add(strippedPrefix);
            }
        }

        List<String> current = new ArrayList<>(out);
        for (String base : current) {
            for (String suffix : STRIP_SUFFIXES) {
                if (base.endsWith(suffix) && base.length() > suffix.length()) {
                    out.add(base.substring(0, base.length() - suffix.length()));
                }
            }
        }

        if (!strippedPrefix.endsWith("_fish") && !strippedPrefix.endsWith("fish")) {
            out.add(strippedPrefix + "_fish");
        }
        return List.copyOf(out);
    }
}
