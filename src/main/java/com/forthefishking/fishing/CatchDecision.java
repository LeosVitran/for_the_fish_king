package com.forthefishking.fishing;

import net.minecraft.network.FriendlyByteBuf;

public enum CatchDecision {
    KEEP_SPECIMEN,
    FILLET,
    KEEP_LIVE;

    public void toNetwork(FriendlyByteBuf buf) {
        buf.writeEnum(this);
    }

    public static CatchDecision fromNetwork(FriendlyByteBuf buf) {
        return buf.readEnum(CatchDecision.class);
    }
}
