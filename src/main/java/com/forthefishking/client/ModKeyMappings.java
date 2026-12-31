package com.forthefishking.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/**
 * Client keybindings for quick catch decisions.
 * Defaults {@link #KEEP_SPECIMEN} to {@code K} (rarely used in modpacks, fully rebindable in Controls)
 * while leaving {@link #FILLET_FISH} unbound by default to minimize key conflicts.
 */
public final class ModKeyMappings {
    public static final String CATEGORY = "key.categories.forthefishking";

    public static final KeyMapping KEEP_SPECIMEN = new KeyMapping(
            "key.forthefishking.keep_specimen",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_K,
            CATEGORY
    );

    public static final KeyMapping FILLET_FISH = new KeyMapping(
            "key.forthefishking.fillet_fish",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(),
            CATEGORY
    );

    public static final KeyMapping KEEP_LIVE_FISH = new KeyMapping(
            "key.forthefishking.keep_live_fish",
            KeyConflictContext.IN_GAME,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_J,
            CATEGORY
    );

    private ModKeyMappings() {}

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(KEEP_SPECIMEN);
        event.register(FILLET_FISH);
        event.register(KEEP_LIVE_FISH);
    }

    public static String keepKeyDisplayName() {
        return KEEP_SPECIMEN.isUnbound() ? "" : KEEP_SPECIMEN.getTranslatedKeyMessage().getString();
    }

    public static String keepLiveKeyDisplayName() {
        return KEEP_LIVE_FISH.isUnbound() ? "" : KEEP_LIVE_FISH.getTranslatedKeyMessage().getString();
    }
}
