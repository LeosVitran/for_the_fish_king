package com.forthefishking.fishing;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Server-authoritative anti-duplication state machine for pending fish catch decisions.
 * Every pending catch has a one-time {@code catchId} bound to the catching player's UUID.
 * Records are removed atomically before item delivery, and automatically fall back to filleting
 * on timeout, disconnect, death, or recast.
 */
public final class PendingCatchManager {
    public static final PendingCatchManager INSTANCE = new PendingCatchManager();

    private static final String RECORDS_TAG = "forthefishking_personal_records";
    private static final String KEY_BEST_LENGTH = "best_length";
    private static final String KEY_BEST_WEIGHT = "best_weight";

    private final Map<UUID, PendingCatch> pendingByPlayer = new ConcurrentHashMap<>();
    private volatile BiConsumer<ServerPlayer, PendingCatch> dispatchHandler = (player, pending) -> {};

    PendingCatchManager() {}

    public void setDispatchHandler(BiConsumer<ServerPlayer, PendingCatch> handler) {
        this.dispatchHandler = handler != null ? handler : (player, pending) -> {};
    }

    public boolean hasPending(UUID playerUuid) {
        return pendingByPlayer.containsKey(playerUuid);
    }

    public Optional<PendingCatch> getPending(UUID playerUuid) {
        return Optional.ofNullable(pendingByPlayer.get(playerUuid));
    }

    /**
     * Checks and updates the player's persistent personal length/weight records for this species.
     *
     * @return {@code true} if either the longest or heaviest record was broken (or first catch of this species)
     */
    public boolean checkAndUpdatePersonalRecord(ServerPlayer player, SpecimenData data) {
        CompoundTag persistent = player.getPersistentData();
        CompoundTag recordsRoot = persistent.getCompound(RECORDS_TAG);
        String key = data.sourceItem().toString();
        CompoundTag speciesTag = recordsRoot.getCompound(key);

        float prevLength = speciesTag.getFloat(KEY_BEST_LENGTH);
        float prevWeight = speciesTag.getFloat(KEY_BEST_WEIGHT);

        boolean brokeLength = data.lengthCm() > prevLength;
        boolean brokeWeight = data.weightGrams() > prevWeight;
        boolean isFirstCatch = prevLength <= 0.0f && prevWeight <= 0.0f;

        if (brokeLength) {
            speciesTag.putFloat(KEY_BEST_LENGTH, data.lengthCm());
        }
        if (brokeWeight) {
            speciesTag.putFloat(KEY_BEST_WEIGHT, data.weightGrams());
        }
        if (brokeLength || brokeWeight) {
            recordsRoot.put(key, speciesTag);
            persistent.put(RECORDS_TAG, recordsRoot);
        }

        // First catch establishes a baseline; breaking an existing record or landing a Fish King counts as record
        return !isFirstCatch && (brokeLength || brokeWeight);
    }

    /**
     * Registers a new pending catch for the player and dispatches it to the client.
     * Any previous unresolved pending catch for the same player is immediately settled as {@link CatchDecision#FILLET}.
     */
    public PendingCatch registerPendingCatch(ServerPlayer player, ItemStack rawFish, SpecimenData data, long currentServerTick) {
        int timeoutSeconds = ModServerConfig.PENDING_CATCH_TIMEOUT_SECONDS.get();
        int timeoutTicks = Math.max(20, timeoutSeconds * 20);

        PendingCatch created = new PendingCatch(
                UUID.randomUUID(),
                player.getUUID(),
                rawFish.copy(),
                data,
                currentServerTick,
                currentServerTick + timeoutTicks,
                timeoutTicks
        );

        PendingCatch replaced = putPending(created);
        if (replaced != null) {
            deliverItem(player, replaced.rawFishStack().copy(), false);
        }

        dispatchHandler.accept(player, created);
        return created;
    }

    /**
     * Pure state-table insertion (returns any previously active pending catch for the same player).
     */
    PendingCatch putPending(PendingCatch pending) {
        return pendingByPlayer.put(pending.playerUuid(), pending);
    }

    /**
     * Atomically consumes a pending catch if and only if both player UUID and one-time {@code catchId} match.
     */
    Optional<PendingCatch> consumeMatching(UUID playerUuid, UUID catchId) {
        PendingCatch[] consumed = new PendingCatch[1];
        pendingByPlayer.computeIfPresent(playerUuid, (uuid, existing) -> {
            if (existing.catchId().equals(catchId)) {
                consumed[0] = existing;
                return null;
            }
            return existing;
        });
        return Optional.ofNullable(consumed[0]);
    }

    /**
     * Collects and atomically removes all expired pending catches at {@code currentServerTick}.
     */
    List<PendingCatch> drainExpired(long currentServerTick) {
        List<PendingCatch> expired = new ArrayList<>();
        for (Map.Entry<UUID, PendingCatch> entry : pendingByPlayer.entrySet()) {
            PendingCatch pending = entry.getValue();
            if (pending.isExpired(currentServerTick)) {
                if (pendingByPlayer.remove(entry.getKey(), pending)) {
                    expired.add(pending);
                }
            }
        }
        return expired;
    }

    /**
     * Handles a client decision packet securely. Rejects duplicate, expired, or forged catch IDs.
     */
    public boolean resolveDecision(ServerPlayer player, UUID catchId, CatchDecision decision) {
        Optional<PendingCatch> consumedOpt = consumeMatching(player.getUUID(), catchId);
        if (consumedOpt.isEmpty()) {
            ForTheFishKing.LOGGER.debug("Ignored invalid/duplicate catch decision from {} for catchId={}",
                    player.getScoreboardName(), catchId);
            return false;
        }

        PendingCatch pending = consumedOpt.get();
        ItemStack reward = switch (decision) {
            case KEEP_SPECIMEN -> FishSpecimenItem.createStack(pending.specimenData());
            case FILLET -> pending.rawFishStack().copy();
        };
        deliverItem(player, reward, false);
        return true;
    }

    /**
     * Immediately settles a player's active pending catch into the safe default (stackable raw fish).
     */
    public boolean settleFallback(ServerPlayer player, boolean forceDropAtFeet) {
        PendingCatch removed = pendingByPlayer.remove(player.getUUID());
        if (removed == null) {
            return false;
        }
        deliverItem(player, removed.rawFishStack().copy(), forceDropAtFeet);
        return true;
    }

    public void tick(MinecraftServer server) {
        if (pendingByPlayer.isEmpty()) {
            return;
        }
        long currentTick = server.getTickCount();
        List<PendingCatch> expired = drainExpired(currentTick);
        for (PendingCatch pending : expired) {
            ServerPlayer player = server.getPlayerList().getPlayer(pending.playerUuid());
            if (player != null) {
                deliverItem(player, pending.rawFishStack().copy(), false);
            }
        }
    }

    public void clearAll() {
        pendingByPlayer.clear();
    }

    private static void deliverItem(ServerPlayer player, ItemStack stack, boolean forceDropAtFeet) {
        if (stack.isEmpty()) {
            return;
        }
        if (forceDropAtFeet) {
            ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getY() + 0.25, player.getZ(), stack);
            drop.setDefaultPickUpDelay();
            player.level().addFreshEntity(drop);
            return;
        }
        boolean added = player.getInventory().add(stack);
        if (!added && !stack.isEmpty()) {
            player.drop(stack, false);
        }
    }
}
