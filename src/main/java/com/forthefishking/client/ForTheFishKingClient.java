package com.forthefishking.client;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.client.gui.CatchDecisionHud;
import com.forthefishking.client.gui.FishingJournalScreen;
import com.forthefishking.client.gui.SpecimenCaseScreen;
import com.forthefishking.client.gui.SpecimenInspectHud;
import com.forthefishking.client.render.FishEntityResolver;
import com.forthefishking.client.render.SpecimenItemDecorator;
import com.forthefishking.client.render.SpecimenItemRenderer;
import com.forthefishking.client.render.SpecimenModelRegistry;
import com.forthefishking.client.render.SpecimenMountRenderer;
import com.forthefishking.client.render.TrophyEntityRenderer;
import com.forthefishking.item.FishingJournalItem;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.registry.ModEntities;
import com.forthefishking.registry.ModItems;
import com.forthefishking.registry.ModMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = ForTheFishKing.MOD_ID, dist = Dist.CLIENT)
public class ForTheFishKingClient {

    public ForTheFishKingClient(IEventBus modEventBus, ModContainer modContainer) {
        ModNetworking.setClientHandlers(
                CatchDecisionHud::onPendingCatchReceived,
                CatchDecisionHud::onBiteHintReceived
        );
        FishingJournalItem.setClientOpenCallback(() -> Minecraft.getInstance().setScreen(new FishingJournalScreen()));

        modEventBus.addListener(SpecimenModelRegistry::onRegisterAdditionalModels);
        modEventBus.addListener(ModKeyMappings::onRegisterKeyMappings);
        modEventBus.addListener(this::onRegisterGuiLayers);
        modEventBus.addListener(this::onRegisterRenderers);
        modEventBus.addListener(this::onRegisterClientExtensions);
        modEventBus.addListener(this::onRegisterItemDecorations);
        modEventBus.addListener(this::onRegisterMenuScreens);

        NeoForge.EVENT_BUS.addListener(this::onRegisterClientCommands);
        NeoForge.EVENT_BUS.addListener(this::onScreenMouseClick);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(this::onClientLoggingOut);

        ForTheFishKing.LOGGER.info("Initialized For the Fish King! client module");
    }

    private void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.SPECIMEN_CASE.get(), SpecimenCaseScreen::new);
    }

    private void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        CatchDecisionHud.registerClientCommands(event);
    }

    private void onScreenMouseClick(ScreenEvent.MouseButtonPressed.Pre event) {
        CatchDecisionHud.onScreenMouseClick(event);
    }

    private void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(
                VanillaGuiLayers.HOTBAR,
                ForTheFishKing.id("catch_decision"),
                CatchDecisionHud::render
        );
        event.registerAbove(
                VanillaGuiLayers.CROSSHAIR,
                ForTheFishKing.id("specimen_inspect"),
                SpecimenInspectHud::render
        );
    }

    private void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SPECIMEN_MOUNT.get(), SpecimenMountRenderer::new);
    }

    private void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private SpecimenItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new SpecimenItemRenderer();
                }
                return renderer;
            }
        }, ModItems.FISH_SPECIMEN.get());
    }

    private void onRegisterItemDecorations(RegisterItemDecorationsEvent event) {
        event.register(ModItems.FISH_SPECIMEN.get(), new SpecimenItemDecorator());
    }

    private void onClientTick(ClientTickEvent.Post event) {
        CatchDecisionHud.onClientTick();
        SpecimenInspectHud.onClientTick();
    }

    private void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CatchDecisionHud.clear();
        SpecimenInspectHud.clear();
        FishEntityResolver.clearCache();
        TrophyEntityRenderer.clearCache();
    }
}
