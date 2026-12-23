package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.fishing.BiteHintTracker;
import com.forthefishking.fishing.PendingCatchManager;
import com.forthefishking.journal.JournalStorage;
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
 * Central Forge 1.19.2 {@link SimpleChannel} networking bridge.
 * Keeps zero direct imports of client-only classes for dedicated-server safety.
 */
public final class ModNetworking {
    private static final String PROTOCOL_VERSION = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ForTheFishKing.id("main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private static volatile Consumer<S2CPendingCatchPacket> clientPendingCatchHandler = pkt -> {};
    private static volatile Consumer<S2CBiteHintPacket> clientBiteHintHandler = pkt -> {};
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

        JournalStorage.setSyncDispatcher((player, journal) ->
                sendToPlayer(player, new S2CSyncJournalPacket(journal)));
    }

    public static void setClientHandlers(
            Consumer<S2CPendingCatchPacket> pendingCatchHandler,
            Consumer<S2CBiteHintPacket> biteHintHandler
    ) {
        clientPendingCatchHandler = pendingCatchHandler != null ? pendingCatchHandler : pkt -> {};
        clientBiteHintHandler = biteHintHandler != null ? biteHintHandler : pkt -> {};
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

    private static void handleSyncFishSpecs(S2CSyncFishSpecsPacket pkt, Supplier<NetworkEvent.Context> ctxSupplier) {
        NetworkEvent.Context ctx = ctxSupplier.get();
        ctx.enqueueWork(() -> FishSpecManager.INSTANCE.replaceFromServerSync(pkt.specs()));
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
        ctx.enqueueWork(() -> JournalStorage.replaceClientJournal(pkt.journal()));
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
