package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.fishing.CatchDecision;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/**
 * Sent from client back to server with the player's (or client auto-filter's) decision for a pending catch.
 */
public record C2SCatchDecisionPayload(
        UUID catchId,
        CatchDecision decision
) implements CustomPacketPayload {

    public static final Type<C2SCatchDecisionPayload> TYPE =
            new Type<>(ForTheFishKing.id("catch_decision"));

    public static final StreamCodec<RegistryFriendlyByteBuf, C2SCatchDecisionPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.catchId);
                CatchDecision.STREAM_CODEC.encode(buf, payload.decision);
            },
            buf -> new C2SCatchDecisionPayload(
                    buf.readUUID(),
                    CatchDecision.STREAM_CODEC.decode(buf)
            )
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
