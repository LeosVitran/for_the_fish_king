package com.forthefishking.network;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Client -> Server player reeling input packet (right-click reel hold, look yaw/pitch for counter-pulling, or abort).
 */
public record C2SReelingInputPayload(
        int hookEntityId,
        boolean reelingHeld,
        float yaw,
        float pitch,
        boolean abort
) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(hookEntityId);
        buf.writeBoolean(reelingHeld);
        buf.writeFloat(yaw);
        buf.writeFloat(pitch);
        buf.writeBoolean(abort);
    }

    public static C2SReelingInputPayload decode(FriendlyByteBuf buf) {
        return new C2SReelingInputPayload(buf.readVarInt(),
                buf.readBoolean(),
                buf.readFloat(),
                buf.readFloat(),
                buf.readBoolean());
    }
}
