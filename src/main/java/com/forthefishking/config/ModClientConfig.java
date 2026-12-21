package com.forthefishking.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class ModClientConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.EnumValue<CatchDecisionMode> CATCH_DECISION_MODE;
    public static final ModConfigSpec.BooleanValue ENABLE_INSPECT_HUD;
    public static final ModConfigSpec.BooleanValue HIDE_INSPECT_HUD_WHEN_JADE_PRESENT;

    public enum CatchDecisionMode {
        SMART_PROMPT,
        ALWAYS_PROMPT,
        AUTO_TROPHY_ONLY
    }

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("catchDecision");
        CATCH_DECISION_MODE = builder
                .comment("SMART_PROMPT: prompt for Large+/Fish King/Personal Record; ALWAYS_PROMPT: prompt for every fish; AUTO_TROPHY_ONLY: auto-keep Fish King/Record and fillet the rest.")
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

        SPEC = builder.build();
    }

    private ModClientConfig() {}
}
