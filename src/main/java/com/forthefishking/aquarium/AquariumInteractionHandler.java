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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.TriState;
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
 * any glass block forming an aquarium's outer shell without ever hijacking bucket placement elsewhere.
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

    // Sent before vanilla use-on. A hint is never authorization to change the tank.
    private record Aim(C2SAquariumInteractPayload payload, Level level, long tick) {}
    private static final Map<ServerPlayer, Aim> AIM = new WeakHashMap<>();

    public static void rememberAim(ServerPlayer player, C2SAquariumInteractPayload payload) {
        if (!player.isSpectator() && player.getItemInHand(payload.hand()).getItem() instanceof EmptyLiveFishBagItem) {
            AIM.put(player, new Aim(payload, player.level(), player.level().getGameTime()));
        }
    }

    public static boolean canAccess(Player player, AquariumBlockEntity aquarium, BlockPos anchor) {
        Level level = player.level();
        BlockPos controller = aquarium.getBlockPos();
        if (player.isSpectator() || !player.isAlive() || player.isRemoved() || aquarium.isRemoved()
                || aquarium.getLevel() != level || !level.isLoaded(controller) || !level.isLoaded(anchor)
                || level.getBlockEntity(controller) != aquarium || !player.canInteractWithBlock(anchor, 1.0)
                || !level.mayInteract(player, anchor) || !level.mayInteract(player, controller)) return false;
        return controller.equals(anchor) || (aquarium.getGeometry().isOnShell(anchor)
                && AquariumGeometry.isGlassBlock(level.getBlockState(anchor)));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        Player player = event.getEntity();
        BlockPos clicked = event.getPos();
        InteractionHand hand = event.getHand();
        ItemStack held = event.getItemStack();
        Aim aim = player instanceof ServerPlayer server ? AIM.remove(server) : null;
        if (event.isCanceled() || event.getUseBlock() == TriState.FALSE || event.getUseItem() == TriState.FALSE
                || player.isSpectator() || !level.isLoaded(clicked)) return;
        BlockState clickedState = level.getBlockState(clicked);
        boolean controller = clickedState.getBlock() instanceof AquariumControllerBlock;
        if (!controller && !AquariumGeometry.isGlassBlock(clickedState)) return;
        if (!(controller && held.isEmpty()) && !isAquariumAction(player, held)) return;

        BlockPos pos = findControllerForBlock(level, clicked);
        if (pos == null || !level.isLoaded(pos)) return;
        boolean scoop = held.getItem() instanceof EmptyLiveFishBagItem;
        if (level.isClientSide()) {
            if (scoop) {
                PacketDistributor.sendToServer(new C2SAquariumInteractPayload(
                        pos, clicked, hand, aimedFishProvider.apply(pos)));
            }
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            return;
        }
        if (!(player instanceof ServerPlayer server)
                || !(level.getBlockEntity(pos) instanceof AquariumBlockEntity aquarium)) return;

        // Vanilla dispatch has already checked reach and other mods' cancellation.
        // Consume this action here, including rejection, so the bucket cannot spill.
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        if (!canAccess(player, aquarium, clicked)) return;
        UUID target = null;
        if (scoop) {
            if (aim == null || aim.level() != level || level.getGameTime() - aim.tick() > 5
                    || aim.payload().hand() != hand || !pos.equals(aim.payload().controllerPos())
                    || !clicked.equals(aim.payload().clickedPos())) return;
            target = aim.payload().aimedEntryId().orElse(null);
        }
        aquarium.handleServerInteraction(server, hand, clicked, target);
    }

    @SubscribeEvent
    public void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level level) {
            AQUARIUMS_BY_LEVEL.remove(level);
            if (!level.isClientSide()) AIM.values().removeIf(aim -> aim.level() == level);
        }
    }
}
