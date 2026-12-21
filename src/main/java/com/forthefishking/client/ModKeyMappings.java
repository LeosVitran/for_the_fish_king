package com.forthefishking.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

public final class ModKeyMappings {
    public static final String CATEGORY = "key.categories.forthefishking";

    public static final KeyMapping KEEP_SPECIMEN = new KeyMapping(
            "key.forthefishking.keep_specimen",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_Y,
            CATEGORY
    );

    public static final KeyMapping FILLET_FISH = new KeyMapping(
            "key.forthefishking.fillet_fish",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_N,
            CATEGORY
    );

    private ModKeyMappings() {}

    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(KEEP_SPECIMEN);
        event.register(FILLET_FISH);
    }
}
