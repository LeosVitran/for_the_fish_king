package com.forthefishking.fishing;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.item.FishSpecimenItem;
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

    PendingCatch putPending(PendingCatch pending) {
        return pendingByPlayer.put(pending.playerUuid(), pending);
    }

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

    public boolean settleFallback(ServerPlayer player, boolean forceDropAtFeet) {
        PendingCatch removed = pendingByPlayer.remove(player.getUUID());
        if (removed == null) {
            return false;
        }
        deliverItem(player, removed.rawFishStack().copy(), forceDropAtFeet);
        return true;
    }

    public void tick(MinecraftServer server) {
        if (server == null || pendingByPlayer.isEmpty()) {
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
