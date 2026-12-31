package com.forthefishking;

import com.forthefishking.aquarium.AquariumInteractionHandler;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.fishing.FishingInterceptHandler;
import com.forthefishking.journal.FishKingCommands;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.registry.ModBlockEntities;
import com.forthefishking.registry.ModBlocks;
import com.forthefishking.registry.ModCreativeTabs;
import com.forthefishking.registry.ModEntities;
import com.forthefishking.registry.ModItems;
import com.forthefishking.registry.ModMenus;
import com.forthefishking.registry.ModRecipes;
import com.forthefishking.registry.ModSounds;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

@Mod(ForTheFishKing.MOD_ID)
public class ForTheFishKing {
    public static final String MOD_ID = "forthefishking";
    public static final Logger LOGGER = LogUtils.getLogger();

    public ForTheFishKing() {
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> com.forthefishking.client.ForTheFishKingClient::initEarlyClientHooks);

        IEventBus modEventBus = FMLJavaModLoadingContext.get().getModEventBus();

        ModBlocks.register(modEventBus);
        ModBlockEntities.register(modEventBus);
        ModRecipes.register(modEventBus);
        MinecraftForge.EVENT_BUS.register(new AquariumInteractionHandler());
        ModItems.register(modEventBus);
        ModCreativeTabs.register(modEventBus);
        ModEntities.register(modEventBus);
        ModMenus.register(modEventBus);
        ModSounds.register(modEventBus);
        ModNetworking.register();

        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, ModServerConfig.SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, ModClientConfig.SPEC);

        MinecraftForge.EVENT_BUS.addListener(this::onAddReloadListeners);
        MinecraftForge.EVENT_BUS.addListener(FishKingCommands::onRegisterCommands);
        MinecraftForge.EVENT_BUS.register(new FishingInterceptHandler());

        LOGGER.info("Initialized For the Fish King! 1.20.1 Forge (mod_id={})", MOD_ID);
    }

    private void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(FishSpecManager.INSTANCE);
    }

    public static ResourceLocation id(String path) {
        return new ResourceLocation(MOD_ID, path);
    }
}
