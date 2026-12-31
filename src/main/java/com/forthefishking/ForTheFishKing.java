package com.forthefishking;

import com.forthefishking.aquarium.AquariumInteractionHandler;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.fishing.FishingInterceptHandler;
import com.forthefishking.journal.FishKingCommands;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.registry.ModAttachments;
import com.forthefishking.registry.ModBlockEntities;
import com.forthefishking.registry.ModBlocks;
import com.forthefishking.registry.ModCreativeTabs;
import com.forthefishking.registry.ModDataComponents;
import com.forthefishking.registry.ModEntities;
import com.forthefishking.registry.ModItems;
import com.forthefishking.registry.ModMenus;
import com.forthefishking.registry.ModRecipes;
import com.forthefishking.registry.ModSounds;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import org.slf4j.Logger;

@Mod(ForTheFishKing.MOD_ID)
public class ForTheFishKing {
    public static final String MOD_ID = "forthefishking";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ForTheFishKing(IEventBus modEventBus, ModContainer modContainer) {
        ModDataComponents.register(modEventBus);
        ModAttachments.register(modEventBus);
        ModBlocks.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModItems.register(modEventBus);
        ModEntities.register(modEventBus);
        ModMenus.register(modEventBus);
        ModRecipes.register(modEventBus);
        ModCreativeTabs.register(modEventBus);
        ModSounds.register(modEventBus);
        ModNetworking.register(modEventBus);

        modContainer.registerConfig(ModConfig.Type.SERVER, ModServerConfig.SPEC);
        modContainer.registerConfig(ModConfig.Type.CLIENT, ModClientConfig.SPEC);

        NeoForge.EVENT_BUS.addListener(this::onAddReloadListeners);
        NeoForge.EVENT_BUS.addListener(FishKingCommands::onRegisterCommands);
        NeoForge.EVENT_BUS.register(new FishingInterceptHandler());
        NeoForge.EVENT_BUS.register(new AquariumInteractionHandler());

        LOGGER.info("Initialized For the Fish King! (mod_id={})", MOD_ID);
    }

    private void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(FishSpecManager.INSTANCE);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
