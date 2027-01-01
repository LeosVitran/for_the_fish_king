package com.forthefishking.config;

import net.minecraftforge.common.ForgeConfigSpec;

public final class ModClientConfig {
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.EnumValue<CatchDecisionMode> CATCH_DECISION_MODE;
    public static final ForgeConfigSpec.BooleanValue AUTO_KEEP_LIVE_NATURAL_VARIANTS;
    public static final ForgeConfigSpec.BooleanValue AUTO_KEEP_LIVE_FANTASY_VARIANTS;
    public static final ForgeConfigSpec.BooleanValue ENABLE_INSPECT_HUD;
    public static final ForgeConfigSpec.BooleanValue ENABLE_BAIT_STATUS_HUD;
    public static final ForgeConfigSpec.BooleanValue HIDE_INSPECT_HUD_WHEN_JADE_PRESENT;
    public static final ForgeConfigSpec.EnumValue<ReelingHudStyle> REELING_HUD_STYLE;
    public static final ForgeConfigSpec.IntValue ENTITY_TROPHY_LOD_DISTANCE;
    public static final ForgeConfigSpec.BooleanValue DYNAMIC_ROD;
    public static final ForgeConfigSpec.BooleanValue DYNAMIC_MODDED_RODS;

    public enum CatchDecisionMode {
        SMART_PROMPT,
        ALWAYS_PROMPT,
        AUTO_TROPHY_ONLY
    }

    public enum ReelingHudStyle {
        MINIMAL,
        DETAILED,
        NONE_3D_ONLY
    }

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.push("catchDecision");
        CATCH_DECISION_MODE = builder
                .comment("SMART_PROMPT: prompt for Large+/Fish King/Personal Record/Rare Morphs; ALWAYS_PROMPT: prompt for every fish; AUTO_TROPHY_ONLY: auto-keep Fish King/Record/Fantasy Morphs and fillet the rest.")
                .defineEnum("catchDecisionMode", CatchDecisionMode.SMART_PROMPT);
        AUTO_KEEP_LIVE_NATURAL_VARIANTS = builder
                .comment("Automatically keep caught Rare Realistic morphs (Plump/Slender/Crimson/Albino/Melanistic/Golden) alive when carrying an Empty Live Fish Bag or allowed bucket.")
                .define("autoKeepLiveNaturalVariants", false);
        AUTO_KEEP_LIVE_FANTASY_VARIANTS = builder
                .comment("Automatically keep caught Ultra-Rare Fantasy morphs (Starlight/Abyssal/Celestial) alive when carrying an Empty Live Fish Bag or allowed bucket.")
                .define("autoKeepLiveFantasyVariants", false);
        builder.pop();

        builder.push("hud");
        ENABLE_INSPECT_HUD = builder
                .comment("Show the native specimen inspection panel when looking at a mounted fish.")
                .define("enableInspectHud", true);
        ENABLE_BAIT_STATUS_HUD = builder
                .comment("Show a brief remaining-bait HUD notice when switching to a fishing rod or landing a fish.")
                .define("enableBaitStatusHud", true);
        HIDE_INSPECT_HUD_WHEN_JADE_PRESENT = builder
                .comment("Automatically yield to Jade/WTHIT tooltips if installed to avoid duplicate overlays.")
                .define("hideInspectHudWhenJadePresent", false);
        REELING_HUD_STYLE = builder
                .comment("3D reeling HUD overlay style: MINIMAL (slim tension bar + distance + directional arrow), DETAILED (adds stamina bar & state label), NONE_3D_ONLY (rely purely on 3D line color & sound).")
                .defineEnum("reelingHudStyle", ReelingHudStyle.MINIMAL);
        builder.pop();

        builder.push("rendering");
        DYNAMIC_ROD = builder.comment("Render the flexible rod and ribbon line while cast.")
                .define("dynamicRod", true);
        DYNAMIC_MODDED_RODS = builder.comment("Also replace other mods' rods and lines. Off preserves custom models.")
                .define("dynamicModdedRods", false);
        ENTITY_TROPHY_LOD_DISTANCE = builder
                .comment("Max distance (in blocks) for rendering live 3D entity/GeckoLib trophy meshes; mounts beyond this distance gracefully fall back to lightweight baked 3D models to keep 50+ specimen walls silky smooth.")
                .defineInRange("entityTrophyLodDistance", 32, 8, 96);
        builder.pop();

        SPEC = builder.build();
    }

    private ModClientConfig() {}
}
