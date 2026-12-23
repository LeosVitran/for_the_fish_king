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
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.FishingJournalItem;
import com.forthefishking.journal.JournalStorage;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.registry.ModEntities;
import com.forthefishking.registry.ModItems;
import com.forthefishking.registry.ModMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

public final class ForTheFishKingClient {

    private ForTheFishKingClient() {}

    /**
     * Called early on {@link Dist#CLIENT} before item registration so {@link FishSpecimenItem#initializeClient}
     * receives our custom BEWLR without leaking client classes onto dedicated servers.
     */
    public static void initEarlyClientHooks() {
        FishSpecimenItem.setClientExtensionsSupplier(() -> new IClientItemExtensions() {
            private SpecimenItemRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new SpecimenItemRenderer();
                }
                return renderer;
            }
        });
        ModNetworking.setClientHandlers(
                CatchDecisionHud::onPendingCatchReceived,
                CatchDecisionHud::onBiteHintReceived
        );
        FishingJournalItem.setClientOpenCallback(() -> Minecraft.getInstance().setScreen(new FishingJournalScreen()));
    }

    @Mod.EventBusSubscriber(modid = ForTheFishKing.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBusEvents {
        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> MenuScreens.register(ModMenus.SPECIMEN_CASE.get(), SpecimenCaseScreen::new));
        }

        @SubscribeEvent
        public static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
            SpecimenModelRegistry.onRegisterAdditionalModels(event);
        }

        @SubscribeEvent
        public static void onTextureStitch(TextureStitchEvent.Pre event) {
            SpecimenModelRegistry.onTextureStitch(event);
        }

        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            ModKeyMappings.onRegisterKeyMappings(event);
        }

        @SubscribeEvent
        public static void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAbove(
                    VanillaGuiOverlay.HOTBAR.id(),
                    "catch_decision",
                    CatchDecisionHud::render
            );
            event.registerAbove(
                    VanillaGuiOverlay.CROSSHAIR.id(),
                    "specimen_inspect",
                    SpecimenInspectHud::render
            );
        }

        @SubscribeEvent
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModEntities.SPECIMEN_MOUNT.get(), SpecimenMountRenderer::new);
        }

        @SubscribeEvent
        public static void onRegisterItemDecorations(RegisterItemDecorationsEvent event) {
            event.register(ModItems.FISH_SPECIMEN.get(), new SpecimenItemDecorator());
        }
    }

    @Mod.EventBusSubscriber(modid = ForTheFishKing.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBusEvents {
        @SubscribeEvent
        public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
            CatchDecisionHud.registerClientCommands(event);
        }

        @SubscribeEvent
        public static void onScreenMouseClick(ScreenEvent.MouseButtonPressed.Pre event) {
            CatchDecisionHud.onScreenMouseClick(event);
        }

        @SubscribeEvent
        public static void onClientTick(TickEvent.ClientTickEvent event) {
            if (event.phase == TickEvent.Phase.END) {
                CatchDecisionHud.onClientTick();
                SpecimenInspectHud.onClientTick();
            }
        }

        @SubscribeEvent
        public static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            CatchDecisionHud.clear();
            SpecimenInspectHud.clear();
            FishEntityResolver.clearCache();
            TrophyEntityRenderer.clearCache();
            JournalStorage.clearClientJournal();
        }
    }
}
