package com.forthefishking.network;

import com.forthefishking.data.FishSpecManager;
import com.forthefishking.fishing.BiteHintTracker;
import com.forthefishking.fishing.PendingCatchManager;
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
    private static final String PROTOCOL_VERSION = "1";

    private static volatile Consumer<S2CPendingCatchPayload> clientPendingCatchHandler = payload -> {};
    private static volatile Consumer<S2CBiteHintPayload> clientBiteHintHandler = payload -> {};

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
    }

    public static void setClientHandlers(
            Consumer<S2CPendingCatchPayload> pendingCatchHandler,
            Consumer<S2CBiteHintPayload> biteHintHandler
    ) {
        clientPendingCatchHandler = pendingCatchHandler != null ? pendingCatchHandler : payload -> {};
        clientBiteHintHandler = biteHintHandler != null ? biteHintHandler : payload -> {};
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

        registrar.playToClient(
                S2CBiteHintPayload.TYPE,
                S2CBiteHintPayload.STREAM_CODEC,
                ModNetworking::handleBiteHint
        );

        registrar.playToServer(
                C2SCatchDecisionPayload.TYPE,
                C2SCatchDecisionPayload.STREAM_CODEC,
                ModNetworking::handleCatchDecision
        );
    }

    private static void onDatapackSync(OnDatapackSyncEvent event) {
        S2CSyncFishSpecsPayload payload = new S2CSyncFishSpecsPayload(FishSpecManager.INSTANCE.getAllSpecs());
        event.getRelevantPlayers().forEach(player -> PacketDistributor.sendToPlayer(player, payload));
    }

    private static void handleSyncFishSpecs(S2CSyncFishSpecsPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> FishSpecManager.INSTANCE.replaceFromServerSync(payload.specs()));
    }

    private static void handlePendingCatch(S2CPendingCatchPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> clientPendingCatchHandler.accept(payload));
    }

    private static void handleBiteHint(S2CBiteHintPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> clientBiteHintHandler.accept(payload));
    }

    private static void handleCatchDecision(C2SCatchDecisionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer) {
                PendingCatchManager.INSTANCE.resolveDecision(serverPlayer, payload.catchId(), payload.decision());
            }
        });
    }
}
