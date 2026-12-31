package com.forthefishking.fishing;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.LiveFishData;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.LiveFishBagItem;
import com.forthefishking.network.S2CCatchResultPayload;
import com.forthefishking.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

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

    public int activePendingCount() {
        return pendingByPlayer.size();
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
            deliverFallback(player, replaced, false);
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
        if (pending.isExpired(player.server.getTickCount()) || !player.isAlive()) {
            deliverFallback(player, pending, !player.isAlive());
            return false;
        }
        ItemStack reward;
        CatchDecision delivered = decision;
        switch (decision) {
            case KEEP_SPECIMEN -> reward = FishSpecimenItem.createStack(pending.specimenData());
            case KEEP_LIVE -> {
                if (!ModServerConfig.ENABLE_LIVE_CAPTURE.get()) {
                    player.displayClientMessage(
                            Component.translatable("chat.forthefishking.live_capture.disabled")
                                    .withStyle(ChatFormatting.RED), true);
                    delivered = CatchDecision.FILLET;
                    reward = pending.rawFishStack().copy();
                } else if (consumeLiveContainer(player)) {
                    reward = LiveFishBagItem.createStack(LiveFishData.wild(pending.specimenData()));
                } else {
                    player.displayClientMessage(
                            Component.translatable("chat.forthefishking.live_capture.no_container")
                                    .withStyle(ChatFormatting.YELLOW), true);
                    delivered = CatchDecision.FILLET;
                    reward = pending.rawFishStack().copy();
                }
            }
            case FILLET -> reward = pending.rawFishStack().copy();
            default -> reward = pending.rawFishStack().copy();
        }
        deliverItem(player, reward, false);
        confirm(player, pending, delivered, delivered != decision);
        return true;
    }

    /**
     * Checks whether a player currently carries a valid container for live capture
     * ({@code empty_live_fish_bag}, or water/empty bucket when enabled by server config).
     */
    public static boolean hasLiveContainer(Player player, boolean allowWaterBucket) {
        if (player == null) {
            return false;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }
            if (ModItems.EMPTY_LIVE_FISH_BAG.isBound() && stack.is(ModItems.EMPTY_LIVE_FISH_BAG.get())) {
                return true;
            }
            if (allowWaterBucket && (stack.is(Items.WATER_BUCKET) || stack.is(Items.BUCKET))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Consumes one live-capture container from the player's inventory (preferring {@code empty_live_fish_bag}
     * before falling back to allowed water/empty buckets). Does not shrink in Creative mode.
     */
    public static boolean consumeLiveContainer(ServerPlayer player) {
        boolean allowBucket = ModServerConfig.ALLOW_WATER_BUCKET_LIVE_CAPTURE.get();
        Inventory inv = player.getInventory();

        // Priority 1: Empty Live Fish Bag
        if (ModItems.EMPTY_LIVE_FISH_BAG.isBound()) {
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack stack = inv.getItem(i);
                if (!stack.isEmpty() && stack.is(ModItems.EMPTY_LIVE_FISH_BAG.get())) {
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    return true;
                }
            }
        }

        // Priority 2: Water Bucket or Empty Bucket (if allowed by config)
        if (allowBucket) {
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack stack = inv.getItem(i);
                if (!stack.isEmpty() && (stack.is(Items.WATER_BUCKET) || stack.is(Items.BUCKET))) {
                    if (!player.getAbilities().instabuild) {
                        stack.shrink(1);
                    }
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Immediately settles a player's active pending catch into the safe default (stackable raw fish).
     */
    public boolean settleFallback(ServerPlayer player, boolean forceDropAtFeet) {
        PendingCatch removed = pendingByPlayer.remove(player.getUUID());
        if (removed == null) {
            return false;
        }
        deliverFallback(player, removed, forceDropAtFeet);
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
                deliverFallback(player, pending, false);
            }
        }
    }

    /**
     * Gracefully settles every unresolved pending catch for online players before server shutdown
     * so no caught fish is ever lost during restarts.
     */
    public void settleAllOnlineAndClear(MinecraftServer server) {
        if (server != null && !pendingByPlayer.isEmpty()) {
            for (UUID playerUuid : List.copyOf(pendingByPlayer.keySet())) {
                ServerPlayer player = server.getPlayerList().getPlayer(playerUuid);
                if (player != null) {
                    settleFallback(player, false);
                }
            }
        }
        pendingByPlayer.clear();
    }

    public void clearAll() {
        pendingByPlayer.clear();
    }

    private static void deliverFallback(ServerPlayer player, PendingCatch pending, boolean forceDropAtFeet) {
        deliverItem(player, pending.rawFishStack().copy(), forceDropAtFeet);
        confirm(player, pending, CatchDecision.FILLET, true);
    }

    private static void confirm(ServerPlayer player, PendingCatch pending, CatchDecision delivered, boolean fallback) {
        if (player.connection != null && player.connection.isAcceptingMessages()) {
            PacketDistributor.sendToPlayer(player, new S2CCatchResultPayload(pending.catchId(), delivered, fallback));
        }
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
