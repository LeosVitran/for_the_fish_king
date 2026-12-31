package com.forthefishking.aquarium;

import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.data.ModTags;
import com.forthefishking.mixin.MobBucketItemAccessor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MobBucketItem;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Resolves any vanilla or third-party {@link MobBucketItem} into its corresponding fish item ID
 * using {@link MobBucketItemAccessor} without interfering with bucket placement anywhere else.
 */
public final class MobBucketFishResolver {
    private static final Set<ResourceLocation> NON_FISH_BUCKET_ENTITIES = Set.of(
            ResourceLocation.withDefaultNamespace("axolotl"),
            ResourceLocation.withDefaultNamespace("tadpole")
    );

    private MobBucketFishResolver() {}

    /**
     * Resolves a held {@link MobBucketItem} into the fish item {@link ResourceLocation} to store in
     * {@code SpecimenData.sourceItem()}, or empty if the bucket contains a non-fish mob (e.g. axolotl/tadpole).
     */
    public static Optional<ResourceLocation> resolveFishItemId(ItemStack bucketStack) {
        if (bucketStack == null || bucketStack.isEmpty() || !(bucketStack.getItem() instanceof MobBucketItem bucket)) {
            return Optional.empty();
        }
        EntityType<?> entityType = ((MobBucketItemAccessor) bucket).forthefishking$getEntityType();
        if (entityType == null) {
            return Optional.empty();
        }
        ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
        if (entityId == null || NON_FISH_BUCKET_ENTITIES.contains(entityId)) {
            return Optional.empty();
        }

        // 1. Check if any loaded FishSpec explicitly binds this entity_type
        for (Map.Entry<ResourceLocation, FishSpec> entry : FishSpecManager.INSTANCE.getAllSpecs().entrySet()) {
            if (entry.getValue().entityType().isPresent() && entry.getValue().entityType().get().equals(entityId)) {
                return Optional.of(entry.getKey());
            }
        }

        // 2. Try matching a fish item in the same namespace with common naming variants
        String ns = entityId.getNamespace();
        String path = entityId.getPath();
        List<String> itemCandidates = List.of(
                path,
                "raw_" + path,
                path + "_fish",
                path.endsWith("_fish") ? path.substring(0, path.length() - 5) : path,
                path.endsWith("fish") && path.length() > 4 ? "raw_" + path : path
        );

        for (String candidatePath : itemCandidates) {
            ResourceLocation candidateId = ResourceLocation.tryBuild(ns, candidatePath);
            if (candidateId == null) {
                continue;
            }
            if (FishSpecManager.INSTANCE.findExact(candidateId).isPresent()) {
                return Optional.of(candidateId);
            }
            Optional<Item> itemOpt = BuiltInRegistries.ITEM.getOptional(candidateId);
            if (itemOpt.isPresent()) {
                ItemStack sample = new ItemStack(itemOpt.get());
                if (ModTags.isEligibleFish(sample)) {
                    return Optional.of(candidateId);
                }
            }
        }

        // 3. Fallback: accept any direct same-path item (if not a bucket/egg), or the bucket ID itself
        // (FishEntityResolver Stage 4 resolves MobBucketItem directly back to its 3D EntityType!)
        Optional<Item> directItem = BuiltInRegistries.ITEM.getOptional(entityId);
        if (directItem.isPresent() && !(directItem.get() instanceof MobBucketItem)) {
            return Optional.of(entityId);
        }

        ResourceLocation bucketId = BuiltInRegistries.ITEM.getKey(bucket);
        return Optional.ofNullable(bucketId);
    }
}
