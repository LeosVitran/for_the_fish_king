package com.forthefishking.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class ModClientConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.EnumValue<CatchDecisionMode> CATCH_DECISION_MODE;
    public static final ForgeConfigSpec.BooleanValue ENABLE_INSPECT_HUD;
    public static final ForgeConfigSpec.BooleanValue HIDE_INSPECT_HUD_WHEN_JADE_PRESENT;
    public static final ForgeConfigSpec.IntValue ENTITY_TROPHY_LOD_DISTANCE;

    public enum CatchDecisionMode {
        SMART_PROMPT,
        ALWAYS_PROMPT,
        AUTO_TROPHY_ONLY
    }

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.push("catchDecision");
        CATCH_DECISION_MODE = builder
                .comment("SMART_PROMPT: prompt for Large+/Fish King/Personal Record/Rare Morphs; ALWAYS_PROMPT: prompt for every fish; AUTO_TROPHY_ONLY: auto-keep Fish King/Record/Fantasy Morphs and fillet the rest.")
                .defineEnum("catchDecisionMode", CatchDecisionMode.SMART_PROMPT);
        builder.pop();

        builder.push("hud");
        ENABLE_INSPECT_HUD = builder
                .comment("Show the native specimen inspection panel when looking at a mounted fish.")
                .define("enableInspectHud", true);
        HIDE_INSPECT_HUD_WHEN_JADE_PRESENT = builder
                .comment("Automatically yield to Jade/WTHIT tooltips if installed to avoid duplicate overlays.")
                .define("hideInspectHudWhenJadePresent", false);
        builder.pop();

        builder.push("rendering");
        ENTITY_TROPHY_LOD_DISTANCE = builder
                .comment("Max distance (in blocks) for rendering live 3D entity/GeckoLib trophy meshes; mounts beyond this distance gracefully fall back to lightweight baked 3D models.")
                .defineInRange("entityTrophyLodDistance", 32, 8, 96);
        builder.pop();

        SPEC = builder.build();
    }

    private ModClientConfig() {}
}
