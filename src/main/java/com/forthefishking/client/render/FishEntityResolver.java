package com.forthefishking.client.render;

import com.forthefishking.data.FishSpec;
import com.forthefishking.mixin.MobBucketItemAccessor;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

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
        if (spec != null && spec.entityType().isPresent()) {
            EntityType<?> explicit = ForgeRegistries.ENTITY_TYPES.getValue(spec.entityType().get());
            return Optional.ofNullable(explicit);
        }
        return CACHE.computeIfAbsent(sourceItemId, FishEntityResolver::discoverAutomatically);
    }

    private static Optional<EntityType<?>> discoverAutomatically(ResourceLocation sourceItemId) {
        String ns = sourceItemId.getNamespace();
        List<String> candidates = buildCandidatePaths(sourceItemId.getPath());

        for (String path : candidates) {
            ResourceLocation id = ResourceLocation.tryParse(ns + ":" + path);
            if (id != null && ForgeRegistries.ENTITY_TYPES.containsKey(id)) {
                EntityType<?> type = ForgeRegistries.ENTITY_TYPES.getValue(id);
                if (type != null) {
                    return Optional.of(type);
                }
            }
        }

        for (String path : candidates) {
            Optional<EntityType<?>> fromEgg = findViaSpawnEgg(ns, path);
            if (fromEgg.isPresent()) {
                return fromEgg;
            }
        }

        for (String path : candidates) {
            Optional<EntityType<?>> fromBucket = findViaMobBucket(ns, path);
            if (fromBucket.isPresent()) {
                return fromBucket;
            }
        }

        Item self = ForgeRegistries.ITEMS.getValue(sourceItemId);
        if (self instanceof SpawnEggItem egg) {
            EntityType<?> type = egg.getType(null);
            if (type != null) {
                return Optional.of(type);
            }
        } else if (self instanceof MobBucketItem bucket) {
            EntityType<?> type = ((MobBucketItemAccessor) bucket).forthefishking$getEntityType();
            if (type != null) {
                return Optional.of(type);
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
            ResourceLocation id = ResourceLocation.tryParse(ns + ":" + eggPath);
            if (id == null) {
                continue;
            }
            Item item = ForgeRegistries.ITEMS.getValue(id);
            if (item instanceof SpawnEggItem egg) {
                EntityType<?> type = egg.getType(null);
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
            ResourceLocation id = ResourceLocation.tryParse(ns + ":" + bucketPath);
            if (id == null) {
                continue;
            }
            Item item = ForgeRegistries.ITEMS.getValue(id);
            if (item instanceof MobBucketItem bucket) {
                EntityType<?> type = ((MobBucketItemAccessor) bucket).forthefishking$getEntityType();
                if (type != null) {
                    return Optional.of(type);
                }
            }
        }
        return Optional.empty();
    }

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
