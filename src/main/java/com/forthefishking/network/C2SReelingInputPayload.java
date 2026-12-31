package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client -> Server player reeling input packet (right-click reel hold, look yaw/pitch for counter-pulling, or abort).
 */
public record C2SReelingInputPayload(
        int hookEntityId,
        boolean reelingHeld,
        float yaw,
        float pitch,
        boolean abort
) implements CustomPacketPayload {
    public static final Type<C2SReelingInputPayload> TYPE =
            new Type<>(ForTheFishKing.id("reeling_input"));

    public static final StreamCodec<ByteBuf, C2SReelingInputPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, C2SReelingInputPayload::hookEntityId,
                    ByteBufCodecs.BOOL, C2SReelingInputPayload::reelingHeld,
                    ByteBufCodecs.FLOAT, C2SReelingInputPayload::yaw,
                    ByteBufCodecs.FLOAT, C2SReelingInputPayload::pitch,
                    ByteBufCodecs.BOOL, C2SReelingInputPayload::abort,
                    C2SReelingInputPayload::new
            );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
