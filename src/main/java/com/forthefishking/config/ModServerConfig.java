package com.forthefishking.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class ModServerConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.IntValue PENDING_CATCH_TIMEOUT_SECONDS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_BITE_HINT;
    public static final ForgeConfigSpec.BooleanValue BROADCAST_FISH_KING;
    public static final ForgeConfigSpec.EnumValue<ThirdPartySizePolicy> THIRD_PARTY_SIZE_POLICY;

    // 3D Line-Tension Reeling System configs
    public static final ForgeConfigSpec.EnumValue<ReelingMode> REELING_MODE;
    public static final ForgeConfigSpec.DoubleValue MAX_LINE_DISTANCE;
    public static final ForgeConfigSpec.IntValue REELING_IDLE_SECONDS;
    public static final ForgeConfigSpec.DoubleValue REELING_DIFFICULTY_SCALE;
    public static final ForgeConfigSpec.BooleanValue SKIP_REELING_FOR_TINY_AND_COMMON;

    // v1.1 Aquarium & Live Capture configs
    public static final ForgeConfigSpec.BooleanValue ENABLE_LIVE_CAPTURE;
    public static final ForgeConfigSpec.BooleanValue ALLOW_WATER_BUCKET_LIVE_CAPTURE;
    public static final ForgeConfigSpec.IntValue MAX_AQUARIUM_VOLUME;
    public static final ForgeConfigSpec.IntValue MAX_AQUARIUM_SIDE;
    public static final ForgeConfigSpec.IntValue MAX_FISH_PER_AQUARIUM;

    public enum ThirdPartySizePolicy {
        SKIP_EXISTING,
        IMPORT_EXISTING,
        OVERRIDE
    }

    public enum ReelingMode {
        AUTO,
        ENABLED,
        DISABLED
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
                .comment("Broadcast a server-wide message when a player catches a Fish King.")
                .define("broadcastFishKing", true);
        builder.pop();

        builder.push("reeling");
        REELING_MODE = builder
                .comment("3D line-tension reeling mode: AUTO (enable unless another fishing minigame mod like Stardew Fishing is installed), ENABLED (always on), DISABLED (vanilla instant catch).")
                .defineEnum("reelingMode", ReelingMode.AUTO);
        MAX_LINE_DISTANCE = builder
                .comment("Maximum line distance (in blocks) before a running fish throws the hook and escapes.")
                .defineInRange("maxLineDistance", 40.0, 20.0, 64.0);
        REELING_IDLE_SECONDS = builder
                .comment("Seconds of continuous release before a fish escapes. Lost input releases the line after 10 ticks.")
                .defineInRange("reelingIdleSeconds", 30, 5, 300);
        REELING_DIFFICULTY_SCALE = builder
                .comment("Global multiplier for fish pull tension during Large/Giant/Fish King fights (0.5 = relaxed, 1.0 = default, 2.0 = hardcore).")
                .defineInRange("reelingDifficultyScale", 1.0, 0.5, 2.0);
        SKIP_REELING_FOR_TINY_AND_COMMON = builder
                .comment("If true, Tiny and Common fish are caught instantly like vanilla; only Large/Giant/Fish King/Fantasy morphs enter 3D reeling.")
                .define("skipReelingForTinyAndCommon", false);
        builder.pop();

        builder.push("aquarium");
        ENABLE_LIVE_CAPTURE = builder
                .comment("Allow players to keep caught fish alive in a Live Fish Bag when carrying an empty container.")
                .define("enableLiveCapture", true);
        ALLOW_WATER_BUCKET_LIVE_CAPTURE = builder
                .comment("Allow using a vanilla Water Bucket (or empty Bucket) in addition to Empty Live Fish Bags for live capture.")
                .define("allowWaterBucketLiveCapture", true);
        MAX_AQUARIUM_VOLUME = builder
                .comment("Maximum interior fluid volume (in blocks) for a single multiblock aquarium.")
                .defineInRange("maxAquariumVolume", 400, 8, 4096);
        MAX_AQUARIUM_SIDE = builder
                .comment("Maximum interior length along any axis (X/Y/Z) for a single multiblock aquarium.")
                .defineInRange("maxAquariumSide", 11, 3, 32);
        MAX_FISH_PER_AQUARIUM = builder
                .comment("Hard upper limit of ornamental live fish that can reside in a single aquarium.")
                .defineInRange("maxFishPerAquarium", 24, 1, 64);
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
