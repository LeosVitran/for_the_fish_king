package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.fishing.CatchDecision;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/** Acknowledges the actual reward, including server-initiated fallback. */
public record S2CCatchResultPayload(UUID catchId, CatchDecision delivered, boolean fallback)
        implements CustomPacketPayload {
    public static final Type<S2CCatchResultPayload> TYPE = new Type<>(ForTheFishKing.id("catch_result"));
    public static final StreamCodec<FriendlyByteBuf, S2CCatchResultPayload> STREAM_CODEC = StreamCodec.of(
            (buf, result) -> {
                buf.writeUUID(result.catchId);
                CatchDecision.STREAM_CODEC.encode(buf, result.delivered);
                buf.writeBoolean(result.fallback);
            },
            buf -> new S2CCatchResultPayload(buf.readUUID(), CatchDecision.STREAM_CODEC.decode(buf), buf.readBoolean())
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
