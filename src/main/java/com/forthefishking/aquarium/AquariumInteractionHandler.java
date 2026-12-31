package com.forthefishking.aquarium;

import com.forthefishking.data.ModTags;
import com.forthefishking.item.EmptyLiveFishBagItem;
import com.forthefishking.item.LiveFishBagItem;
import com.forthefishking.network.C2SAquariumInteractPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Spatial index and glass-shell interaction proxy for multiblock aquariums.
 * Allows players to insert/scoop/feed fish or open the management screen by right-clicking
 * ANY glass pane forming an aquarium's outer shell without ever hijacking bucket placement elsewhere.
 */
public final class AquariumInteractionHandler {
    private static final Map<Level, Map<BlockPos, AquariumGeometry.Result>> AQUARIUMS_BY_LEVEL =
            Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Client-registered callback returning the UUID of the fish currently under the crosshair
     * for the given aquarium controller (keeps dedicated-server classloading 100% safe).
     */
    private static volatile Function<BlockPos, Optional<UUID>> aimedFishProvider = pos -> Optional.empty();

    public static void setAimedFishProvider(Function<BlockPos, Optional<UUID>> provider) {
        aimedFishProvider = provider != null ? provider : pos -> Optional.empty();
    }

    public static void registerAquarium(Level level, BlockPos controllerPos, AquariumGeometry.Result geometry) {
        if (level == null || controllerPos == null || geometry == null || !geometry.valid()) {
            return;
        }
        Map<BlockPos, AquariumGeometry.Result> map = AQUARIUMS_BY_LEVEL.computeIfAbsent(level, k -> new ConcurrentHashMap<>());
        map.put(controllerPos.immutable(), geometry);
    }

    public static void unregisterAquarium(Level level, BlockPos controllerPos) {
        if (level == null || controllerPos == null) {
            return;
        }
        Map<BlockPos, AquariumGeometry.Result> map = AQUARIUMS_BY_LEVEL.get(level);
        if (map != null) {
            map.remove(controllerPos);
        }
    }

    public static void clearAll() {
        AQUARIUMS_BY_LEVEL.clear();
    }

    /**
     * Finds the {@link AquariumBlockEntity} controller associated with a clicked controller block
     * or any outer-shell glass block belonging to a valid aquarium.
     */
    @Nullable
    public static BlockPos findControllerForBlock(Level level, BlockPos pos) {
        if (level == null || pos == null) {
            return null;
        }
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof AquariumControllerBlock) {
            return pos;
        }
        if (!AquariumGeometry.isGlassBlock(state)) {
            return null;
        }
        Map<BlockPos, AquariumGeometry.Result> map = AQUARIUMS_BY_LEVEL.get(level);
        if (map == null || map.isEmpty()) {
            return null;
        }
        for (Map.Entry<BlockPos, AquariumGeometry.Result> entry : map.entrySet()) {
            if (entry.getValue().isOnShell(pos)) {
                return entry.getKey();
            }
        }
        return null;
    }

    public static boolean isAquariumAction(Player player, ItemStack held) {
        if (held.getItem() instanceof LiveFishBagItem) {
            return true;
        }
        if (held.getItem() instanceof EmptyLiveFishBagItem) {
            return true;
        }
        if (held.getItem() instanceof MobBucketItem) {
            return true;
        }
        if (ModTags.isAquariumFishFood(held)) {
            return true;
        }
        return player.isShiftKeyDown() && held.isEmpty();
    }

    @SubscribeEvent
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        Player player = event.getEntity();
        BlockPos clickedPos = event.getPos();
        InteractionHand hand = event.getHand();
        ItemStack held = event.getItemStack();

        BlockState clickedState = level.getBlockState(clickedPos);
        boolean isController = clickedState.getBlock() instanceof AquariumControllerBlock;
        boolean isGlass = !isController && AquariumGeometry.isGlassBlock(clickedState);
        if (!isController && !isGlass) {
            return;
        }

        // For glass blocks, only intercept explicit aquarium interactions (never block normal building)
        if (isGlass && !isAquariumAction(player, held)) {
            return;
        }

        // For controller block, only intercept on client when carrying EmptyLiveFishBagItem (to send aimed fish ID)
        // or MobBucketItem (to ensure zero client-side bucket splash prediction)
        if (isController && !(held.getItem() instanceof EmptyLiveFishBagItem || held.getItem() instanceof MobBucketItem)) {
            return;
        }

        BlockPos controllerPos = isController ? clickedPos : findControllerForBlock(level, clickedPos);
        if (controllerPos == null) {
            return;
        }

        if (level.isClientSide()) {
            Optional<UUID> aimedFish = (held.getItem() instanceof EmptyLiveFishBagItem)
                    ? aimedFishProvider.apply(controllerPos)
                    : Optional.empty();
            PacketDistributor.sendToServer(new C2SAquariumInteractPayload(controllerPos, clickedPos, hand, aimedFish));
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        } else if (isGlass && player instanceof ServerPlayer serverPlayer) {
            // Defensive server-side cancel if a client without our proxy somehow sends a vanilla block-use packet
            BlockEntity be = level.getBlockEntity(controllerPos);
            if (be instanceof AquariumBlockEntity aquarium) {
                aquarium.handleServerInteraction(serverPlayer, hand, clickedPos, null);
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
            }
        }
    }

    @SubscribeEvent
    public void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level) {
            AQUARIUMS_BY_LEVEL.remove(level);
        }
    }
}
