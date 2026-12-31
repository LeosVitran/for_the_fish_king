package com.forthefishking.network;

import com.forthefishking.aquarium.AquariumBlockEntity;
import com.forthefishking.aquarium.AquariumInteractionHandler;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.fishing.BiteHintTracker;
import com.forthefishking.fishing.PendingCatchManager;
import com.forthefishking.fishing.reeling.ReelingManager;
import com.forthefishking.menu.AquariumMenu;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.function.Consumer;

/**
 * Central NeoForge 1.21.1 {@code CustomPacketPayload} registry and server/client bridge.
 * Keeps zero direct imports of client-only classes for dedicated-server safety.
 */
public final class ModNetworking {
    private static final String PROTOCOL_VERSION = "4";

    private static volatile Runnable clientSpecsChanged = () -> {};
    private static volatile Consumer<S2CPendingCatchPayload> clientPendingCatchHandler = payload -> {};
    private static volatile Consumer<S2CCatchResultPayload> clientCatchResultHandler = payload -> {};
    private static volatile Consumer<S2CBiteHintPayload> clientBiteHintHandler = payload -> {};
    private static volatile Consumer<S2CAquariumFeedPayload> clientAquariumFeedHandler = payload -> {};
    private static volatile Consumer<S2CReelingStatePayload> clientReelingStateHandler = payload -> {};
    private static volatile Consumer<S2CReelingOutcomePayload> clientReelingOutcomeHandler = payload -> {};

    private ModNetworking() {}

    public static void register(IEventBus modEventBus) {
        modEventBus.addListener(ModNetworking::onRegisterPayloads);
        NeoForge.EVENT_BUS.addListener(ModNetworking::onDatapackSync);

        // Wire server-side fishing subsystems to packet dispatch
        PendingCatchManager.INSTANCE.setDispatchHandler((player, pending) ->
                PacketDistributor.sendToPlayer(player, new S2CPendingCatchPayload(
                        pending.catchId(),
                        pending.specimenData(),
                        pending.timeoutTicks()
                )));

        BiteHintTracker.INSTANCE.setClientHintDispatcher((player, event) ->
                PacketDistributor.sendToPlayer(player, new S2CBiteHintPayload(
                        event.hookEntityId(),
                        event.tier()
                )));

        ReelingManager.INSTANCE.setDispatchers(
                (player, snap) -> PacketDistributor.sendToPlayer(player, new S2CReelingStatePayload(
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
                (player, evt) -> PacketDistributor.sendToPlayer(player, new S2CReelingOutcomePayload(
                        evt.outcome(),
                        evt.tier()
                ))
        );
    }

    public static void setClientHandlers(
            Runnable specsChanged,
            Consumer<S2CPendingCatchPayload> pendingCatchHandler,
            Consumer<S2CCatchResultPayload> catchResultHandler,
            Consumer<S2CBiteHintPayload> biteHintHandler,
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

    private static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(PROTOCOL_VERSION);

        registrar.playToClient(
                S2CSyncFishSpecsPayload.TYPE,
                S2CSyncFishSpecsPayload.STREAM_CODEC,
                ModNetworking::handleSyncFishSpecs
        );

        registrar.playToClient(
                S2CPendingCatchPayload.TYPE,
                S2CPendingCatchPayload.STREAM_CODEC,
                ModNetworking::handlePendingCatch
        );

        registrar.playToClient(S2CCatchResultPayload.TYPE, S2CCatchResultPayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> clientCatchResultHandler.accept(payload)));

        registrar.playToClient(
                S2CBiteHintPayload.TYPE,
                S2CBiteHintPayload.STREAM_CODEC,
                ModNetworking::handleBiteHint
        );

        registrar.playToClient(
                S2CAquariumFeedPayload.TYPE,
                S2CAquariumFeedPayload.STREAM_CODEC,
                ModNetworking::handleAquariumFeed
        );

        registrar.playToClient(
                S2CReelingStatePayload.TYPE,
                S2CReelingStatePayload.STREAM_CODEC,
                ModNetworking::handleReelingState
        );

        registrar.playToClient(
                S2CReelingOutcomePayload.TYPE,
                S2CReelingOutcomePayload.STREAM_CODEC,
                ModNetworking::handleReelingOutcome
        );

        registrar.playToServer(
                C2SCatchDecisionPayload.TYPE,
                C2SCatchDecisionPayload.STREAM_CODEC,
                ModNetworking::handleCatchDecision
        );

        registrar.playToServer(
                C2SReelingInputPayload.TYPE,
                C2SReelingInputPayload.STREAM_CODEC,
                ModNetworking::handleReelingInput
        );

        registrar.playToServer(
                C2SAquariumExtractFishPayload.TYPE,
                C2SAquariumExtractFishPayload.STREAM_CODEC,
                ModNetworking::handleAquariumExtractFish
        );

        registrar.playToServer(
                C2SAquariumInteractPayload.TYPE,
                C2SAquariumInteractPayload.STREAM_CODEC,
                ModNetworking::handleAquariumInteract
        );
    }

    private static void onDatapackSync(OnDatapackSyncEvent event) {
        S2CSyncFishSpecsPayload payload = new S2CSyncFishSpecsPayload(FishSpecManager.INSTANCE.getAllSpecs());
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }

    private static void handleSyncFishSpecs(S2CSyncFishSpecsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            FishSpecManager.INSTANCE.replaceFromServerSync(payload.specs());
            clientSpecsChanged.run();
        });
    }

    private static void handlePendingCatch(S2CPendingCatchPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> clientPendingCatchHandler.accept(payload));
    }

    private static void handleBiteHint(S2CBiteHintPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> clientBiteHintHandler.accept(payload));
    }

    private static void handleAquariumFeed(S2CAquariumFeedPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> clientAquariumFeedHandler.accept(payload));
    }

    private static void handleReelingState(S2CReelingStatePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> clientReelingStateHandler.accept(payload));
    }

    private static void handleReelingOutcome(S2CReelingOutcomePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> clientReelingOutcomeHandler.accept(payload));
    }

    private static void handleCatchDecision(C2SCatchDecisionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                PendingCatchManager.INSTANCE.resolveDecision(serverPlayer, payload.catchId(), payload.decision());
            }
        });
    }

    private static void handleReelingInput(C2SReelingInputPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                ReelingManager.INSTANCE.handlePlayerInput(
                        serverPlayer,
                        payload.hookEntityId(),
                        payload.reelingHeld(),
                        payload.yaw(),
                        payload.pitch(),
                        payload.abort()
                );
            }
        });
    }

    private static void handleAquariumExtractFish(C2SAquariumExtractFishPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)
                    || !(player.containerMenu instanceof AquariumMenu menu)
                    || menu.containerId != payload.containerId()
                    || !menu.getControllerPos().equals(payload.controllerPos()) || !menu.stillValid(player)) return;
            AquariumBlockEntity aquarium = menu.getBlockEntity();
            if (aquarium != null) aquarium.tryExtractFish(player, payload.entryId());
        });
    }

    private static void handleAquariumInteract(C2SAquariumInteractPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                AquariumInteractionHandler.rememberAim(player, payload);
            }
        });
    }
}
