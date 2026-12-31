package com.forthefishking.network;

import com.forthefishking.fishing.CatchDecision;
import net.minecraft.network.FriendlyByteBuf;

import java.util.UUID;

/** Acknowledges the actual reward, including server-initiated fallback. */
public record S2CCatchResultPayload(UUID catchId, CatchDecision delivered, boolean fallback) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeUUID(catchId);
        buf.writeEnum(delivered);
        buf.writeBoolean(fallback);
    }

    public static S2CCatchResultPayload decode(FriendlyByteBuf buf) {
        return new S2CCatchResultPayload(buf.readUUID(),
                buf.readEnum(CatchDecision.class),
                buf.readBoolean());
    }
}
