package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.aquarium.AquariumBlockEntity;
import com.forthefishking.aquarium.AquariumInteractionHandler;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.fishing.BiteHintTracker;
import com.forthefishking.fishing.PendingCatchManager;
import com.forthefishking.fishing.reeling.ReelingManager;
import com.forthefishking.journal.JournalStorage;
import com.forthefishking.menu.AquariumMenu;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Central Forge {@link SimpleChannel} networking bridge.
 * Keeps zero direct imports of client-only classes for dedicated-server safety.
 */
public final class ModNetworking {
    private static final String PROTOCOL_VERSION = "4";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ForTheFishKing.id("main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static volatile Runnable clientSpecsChanged = () -> {};
    private static volatile Consumer<S2CPendingCatchPacket> clientPendingCatchHandler = payload -> {};
    private static volatile Consumer<S2CCatchResultPayload> clientCatchResultHandler = payload -> {};
    private static volatile Consumer<S2CBiteHintPacket> clientBiteHintHandler = payload -> {};
    private static volatile Consumer<S2CAquariumFeedPayload> clientAquariumFeedHandler = payload -> {};
    private static volatile Consumer<S2CReelingStatePayload> clientReelingStateHandler = payload -> {};
    private static volatile Consumer<S2CReelingOutcomePayload> clientReelingOutcomeHandler = payload -> {};

    private static boolean registered = false;

    private ModNetworking() {}

    public static void register() {
        if (registered) {
            return;
        }
        registered = true;

        int id = 0;
        CHANNEL.registerMessage(
                id++,
                S2CSyncFishSpecsPacket.class,
                S2CSyncFishSpecsPacket::encode,
                S2CSyncFishSpecsPacket::decode,
                ModNetworking::handleSyncFishSpecs,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                id++,
                S2CPendingCatchPacket.class,
                S2CPendingCatchPacket::encode,
                S2CPendingCatchPacket::decode,
                ModNetworking::handlePendingCatch,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                id++,
                S2CBiteHintPacket.class,
                S2CBiteHintPacket::encode,
                S2CBiteHintPacket::decode,
                ModNetworking::handleBiteHint,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                id++,
                S2CSyncJournalPacket.class,
                S2CSyncJournalPacket::encode,
                S2CSyncJournalPacket::decode,
                ModNetworking::handleSyncJournal,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                id++,
                C2SCatchDecisionPacket.class,
                C2SCatchDecisionPacket::encode,
                C2SCatchDecisionPacket::decode,
                ModNetworking::handleCatchDecision,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );

        CHANNEL.registerMessage(id++, S2CCatchResultPayload.class, S2CCatchResultPayload::encode,
                S2CCatchResultPayload::decode, (pkt, ctx) -> enqueue(ctx, () -> clientCatchResultHandler.accept(pkt)),
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, S2CAquariumFeedPayload.class, S2CAquariumFeedPayload::encode,
                S2CAquariumFeedPayload::decode, (pkt, ctx) -> enqueue(ctx, () -> clientAquariumFeedHandler.accept(pkt)),
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, S2CReelingStatePayload.class, S2CReelingStatePayload::encode,
                S2CReelingStatePayload::decode, (pkt, ctx) -> enqueue(ctx, () -> clientReelingStateHandler.accept(pkt)),
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, S2CReelingOutcomePayload.class, S2CReelingOutcomePayload::encode,
                S2CReelingOutcomePayload::decode, (pkt, ctx) -> enqueue(ctx, () -> clientReelingOutcomeHandler.accept(pkt)),
                Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(id++, C2SAquariumInteractPayload.class, C2SAquariumInteractPayload::encode,
                C2SAquariumInteractPayload::decode, (pkt, ctx) -> onServer(ctx, player -> {
            AquariumInteractionHandler.rememberAim(player, pkt);
        }),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, C2SAquariumExtractFishPayload.class, C2SAquariumExtractFishPayload::encode,
                C2SAquariumExtractFishPayload::decode, (pkt, ctx) -> onServer(ctx, player -> {
            if (!(player.containerMenu instanceof AquariumMenu menu)
                    || menu.containerId != pkt.containerId()
                    || !menu.getControllerPos().equals(pkt.controllerPos()) || !menu.stillValid(player)) return;
            AquariumBlockEntity aquarium = menu.getBlockEntity();
            if (aquarium != null) aquarium.tryExtractFish(player, pkt.entryId());
        }),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id++, C2SReelingInputPayload.class, C2SReelingInputPayload::encode,
                C2SReelingInputPayload::decode, (pkt, ctx) -> onServer(ctx, player -> {
            ReelingManager.INSTANCE.handlePlayerInput(player, pkt.hookEntityId(),
                    pkt.reelingHeld(), pkt.yaw(), pkt.pitch(), pkt.abort());
        }),
                Optional.of(NetworkDirection.PLAY_TO_SERVER));

        MinecraftForge.EVENT_BUS.addListener(ModNetworking::onDatapackSync);

        PendingCatchManager.INSTANCE.setDispatchHandler((player, pending) ->
                sendToPlayer(player, new S2CPendingCatchPacket(
                        pending.catchId(),
                        pending.specimenData(),
                        pending.timeoutTicks()
                )));

        BiteHintTracker.INSTANCE.setClientHintDispatcher((player, event) ->
                sendToPlayer(player, new S2CBiteHintPacket(
                        event.hookEntityId(),
                        event.tier()
                )));

        ReelingManager.INSTANCE.setDispatchers(
                (player, snap) -> sendToPlayer(player, new S2CReelingStatePayload(
                        snap.hookEntityId(),
                        snap.active(),
                        snap.tension(),
                        snap.staminaRatio(),
                        snap.distance(),
                        snap.maxDistance(),
                        snap.overstressRatio(),
                        snap.behaviorState(),
                        snap.lateralSign(),
                        snap.counterBonus(),
                        snap.tier()
                )),
                (player, evt) -> sendToPlayer(player, new S2CReelingOutcomePayload(
                        evt.outcome(),
                        evt.tier()
                ))
        );

        JournalStorage.setSyncDispatcher((player, journal) ->
                sendToPlayer(player, new S2CSyncJournalPacket(journal)));
    }

    public static void setClientHandlers(
            Runnable specsChanged,
            Consumer<S2CPendingCatchPacket> pendingCatchHandler,
            Consumer<S2CCatchResultPayload> catchResultHandler,
            Consumer<S2CBiteHintPacket> biteHintHandler,
            Consumer<S2CAquariumFeedPayload> aquariumFeedHandler,
            Consumer<S2CReelingStatePayload> reelingStateHandler,
            Consumer<S2CReelingOutcomePayload> reelingOutcomeHandler
    ) {
        clientSpecsChanged = specsChanged;
        clientPendingCatchHandler = pendingCatchHandler != null ? pendingCatchHandler : payload -> {};
        clientCatchResultHandler = catchResultHandler;
        clientBiteHintHandler = biteHintHandler != null ? biteHintHandler : payload -> {};
        clientAquariumFeedHandler = aquariumFeedHandler != null ? aquariumFeedHandler : payload -> {};
        clientReelingStateHandler = reelingStateHandler != null ? reelingStateHandler : payload -> {};
        clientReelingOutcomeHandler = reelingOutcomeHandler != null ? reelingOutcomeHandler : payload -> {};
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }

    private static void onDatapackSync(OnDatapackSyncEvent event) {
        S2CSyncFishSpecsPacket packet = new S2CSyncFishSpecsPacket(FishSpecManager.INSTANCE.getAllSpecs());
        if (event.getPlayer() != null) {
            sendToPlayer(event.getPlayer(), packet);
        } else {
            for (ServerPlayer player : event.getPlayerList().getPlayers()) {
                sendToPlayer(player, packet);
            }
        }
    }

    private static void enqueue(Supplier<NetworkEvent.Context> supplier, Runnable action) {
        NetworkEvent.Context ctx = supplier.get();
        ctx.enqueueWork(action);
        ctx.setPacketHandled(true);
    }

    private static void onServer(Supplier<NetworkEvent.Context> supplier, Consumer<ServerPlayer> action) {
        ServerPlayer sender = supplier.get().getSender();
        if (sender != null) enqueue(supplier, () -> action.accept(sender));
    }

    private static void handleSyncFishSpecs(S2CSyncFishSpecsPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            FishSpecManager.INSTANCE.replaceFromServerSync(pkt.specs());
            clientSpecsChanged.run();
        });
        ctx.setPacketHandled(true);
    }

    private static void handlePendingCatch(S2CPendingCatchPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> clientPendingCatchHandler.accept(pkt));
        ctx.setPacketHandled(true);
    }

    private static void handleBiteHint(S2CBiteHintPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> clientBiteHintHandler.accept(pkt));
        ctx.setPacketHandled(true);
    }

    private static void handleSyncJournal(S2CSyncJournalPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            if (pkt.delta()) JournalStorage.getClientJournal().merge(pkt.journal());
            else JournalStorage.replaceClientJournal(pkt.journal());
        });
        ctx.setPacketHandled(true);
    }

    private static void handleCatchDecision(C2SCatchDecisionPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender != null) {
                PendingCatchManager.INSTANCE.resolveDecision(sender, pkt.catchId(), pkt.decision());
            }
        });
        ctx.setPacketHandled(true);
    }
}
