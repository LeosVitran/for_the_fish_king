package com.forthefishking.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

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

    private ModKeyMappings() {}

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(KEEP_SPECIMEN);
        event.register(FILLET_FISH);
    }

    public static String keepKeyDisplayName() {
        return KEEP_SPECIMEN.isUnbound() ? "" : KEEP_SPECIMEN.getTranslatedKeyMessage().getString();
    }
}
