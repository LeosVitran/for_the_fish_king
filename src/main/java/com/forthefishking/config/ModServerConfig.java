package com.forthefishking.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class ModServerConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue PENDING_CATCH_TIMEOUT_SECONDS;
    public static final ModConfigSpec.BooleanValue ENABLE_BITE_HINT;
    public static final ModConfigSpec.BooleanValue BROADCAST_FISH_KING;
    public static final ModConfigSpec.DoubleValue ORIGINAL_FISH_REPLACE_CHANCE;
    public static final ModConfigSpec.EnumValue<ThirdPartySizePolicy> THIRD_PARTY_SIZE_POLICY;

    public enum ThirdPartySizePolicy {
        SKIP_EXISTING,
        IMPORT_EXISTING,
        OVERRIDE
    }

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("fishing");
        PENDING_CATCH_TIMEOUT_SECONDS = builder
                .comment("Seconds before a pending catch decision automatically falls back to filleting into a normal stackable fish.")
                .defineInRange("pendingCatchTimeoutSeconds", 8, 3, 60);
        ENABLE_BITE_HINT = builder
                .comment("Enable extra bobber dip, splash particles, and deep sound cues when a Large/Giant/Fish King bites.")
                .define("enableBiteHint", true);
        BROADCAST_FISH_KING = builder
                .comment("Broadcast a server-wide message when a player catches a Fish King.")
                .define("broadcastFishKing", true);
        ORIGINAL_FISH_REPLACE_CHANCE = builder
                .comment("Probability (0.0 to 1.0) that a caught vanilla fish is replaced by a habitat-appropriate For the Fish King! species.")
                .defineInRange("originalFishReplaceChance", 0.45, 0.0, 1.0);
        builder.pop();

        builder.push("compatibility");
        THIRD_PARTY_SIZE_POLICY = builder
                .comment("How to handle fish that already carry third-party length data (e.g. Tide): SKIP_EXISTING, IMPORT_EXISTING, or OVERRIDE.")
                .defineEnum("thirdPartySizePolicy", ThirdPartySizePolicy.SKIP_EXISTING);
        builder.pop();

        SPEC = builder.build();
    }

    private ModServerConfig() {}
}
