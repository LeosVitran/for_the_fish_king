package com.forthefishking.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class ModServerConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.IntValue PENDING_CATCH_TIMEOUT_SECONDS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_BITE_HINT;
    public static final ForgeConfigSpec.BooleanValue BROADCAST_FISH_KING;
    public static final ForgeConfigSpec.EnumValue<ThirdPartySizePolicy> THIRD_PARTY_SIZE_POLICY;

    public enum ThirdPartySizePolicy {
        SKIP_EXISTING,
        IMPORT_EXISTING,
        OVERRIDE
    }

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.push("fishing");
        PENDING_CATCH_TIMEOUT_SECONDS = builder
                .comment("Seconds before a pending catch decision automatically falls back to filleting into a normal stackable fish.")
                .defineInRange("pendingCatchTimeoutSeconds", 8, 3, 60);
        ENABLE_BITE_HINT = builder
                .comment("Enable extra bobber dip, splash particles, and deep sound cues when a Large/Giant/Fish King bites.")
                .define("enableBiteHint", true);
        BROADCAST_FISH_KING = builder
                .comment("Broadcast a server-wide message when a player catches a Fish King or ultra-rare mythic morph.")
                .define("broadcastFishKing", true);
        builder.pop();

        builder.push("compatibility");
        THIRD_PARTY_SIZE_POLICY = builder
                .comment("How to handle fish that already carry third-party length data: SKIP_EXISTING, IMPORT_EXISTING, or OVERRIDE.")
                .defineEnum("thirdPartySizePolicy", ThirdPartySizePolicy.SKIP_EXISTING);
        builder.pop();

        SPEC = builder.build();
    }

    private ModServerConfig() {}
}
