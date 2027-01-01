package com.forthefishking.client;

import net.minecraftforge.client.event.TextureStitchEvent;
import com.forthefishking.ForTheFishKing;
import com.forthefishking.aquarium.AquariumBlockEntity;
import com.forthefishking.aquarium.AquariumInteractionHandler;
import com.forthefishking.client.aquarium.AquariumBlockEntityRenderer;
import com.forthefishking.client.aquarium.AquariumEntityPool;
import com.forthefishking.client.aquarium.AquariumScreen;
import com.forthefishking.client.aquarium.AquariumSwimSimulator;
import com.forthefishking.client.gui.BaitStatusHud;
import com.forthefishking.client.gui.CatchDecisionHud;
import com.forthefishking.client.gui.FishingJournalScreen;
import com.forthefishking.client.gui.SpecimenCaseScreen;
import com.forthefishking.client.gui.SpecimenInspectHud;
import com.forthefishking.client.reeling.ClientReelingState;
import com.forthefishking.client.reeling.ReelingHud;
import com.forthefishking.client.render.FishEntityResolver;
import com.forthefishking.client.render.LiveFishBagItemDecorator;
import com.forthefishking.client.render.SpecimenItemDecorator;
import com.forthefishking.client.render.SpecimenItemRenderer;
import com.forthefishking.client.render.SpecimenModelRegistry;
import com.forthefishking.client.render.SpecimenMountRenderer;
import com.forthefishking.client.render.SpecimenPose;
import com.forthefishking.client.render.TrophyEntityRenderer;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.core.VariantParticleHelper;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.FishingJournalItem;
import com.forthefishking.journal.JournalStorage;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.network.S2CAquariumFeedPayload;
import com.forthefishking.registry.ModBlockEntities;
import com.forthefishking.registry.ModEntities;
import com.forthefishking.registry.ModItems;
import com.forthefishking.registry.ModMenus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.common.ToolActions;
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
            public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                return entity instanceof Player && hand == InteractionHand.OFF_HAND && stack.getItem() instanceof FishSpecimenItem
                        ? HumanoidModel.ArmPose.EMPTY : null;
            }

            @Override
            public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) {
                    renderer = new SpecimenItemRenderer();
                }
                return renderer;
            }
        });
        ModNetworking.setClientHandlers(
                ForTheFishKingClient::clearRenderCaches,
                CatchDecisionHud::onPendingCatchReceived,
                CatchDecisionHud::onCatchResult,
                CatchDecisionHud::onBiteHintReceived,
                ForTheFishKingClient::onAquariumFeedReceived,
                ClientReelingState::onStatePayload,
                ClientReelingState::onOutcomePayload
        );
        AquariumInteractionHandler.setAimedFishProvider(SpecimenInspectHud::getAimedFishFor);
        FishingJournalItem.setClientOpenCallback(() -> Minecraft.getInstance().setScreen(new FishingJournalScreen()));
    }

    @Mod.EventBusSubscriber(modid = ForTheFishKing.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBusEvents {
        @SubscribeEvent
        public static void onModelsBaked(ModelEvent.BakingCompleted event) {
            clearRenderCaches();
        }

        @SubscribeEvent
        public static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> MenuScreens.register(ModMenus.AQUARIUM.get(), AquariumScreen::new));
            event.enqueueWork(() -> MenuScreens.register(ModMenus.SPECIMEN_CASE.get(), SpecimenCaseScreen::new));
        }

        @SubscribeEvent
        public static void onTextureStitch(TextureStitchEvent.Pre event) {
            SpecimenModelRegistry.onTextureStitch(event);
        }

        @SubscribeEvent
        public static void onRegisterAdditionalModels(ModelEvent.RegisterAdditional event) {
            SpecimenModelRegistry.onRegisterAdditionalModels(event);
        }

        @SubscribeEvent
        public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
            ModKeyMappings.onRegisterKeyMappings(event);
        }

        @SubscribeEvent
        public static void onRegisterGuiOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "reeling_hud", ReelingHud::render);
            event.registerAbove(
                    VanillaGuiOverlay.HOTBAR.id(),
                    "catch_decision",
                    CatchDecisionHud::render
            );
            event.registerAbove(
                    VanillaGuiOverlay.HOTBAR.id(),
                    "bait_status",
                    BaitStatusHud::render
            );
            event.registerAbove(
                    VanillaGuiOverlay.CROSSHAIR.id(),
                    "specimen_inspect",
                    SpecimenInspectHud::render
            );
        }

        @SubscribeEvent
        public static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(ModBlockEntities.AQUARIUM_CONTROLLER.get(), AquariumBlockEntityRenderer::new);
            event.registerEntityRenderer(ModEntities.SPECIMEN_MOUNT.get(), SpecimenMountRenderer::new);
        }

        @SubscribeEvent
        public static void onRegisterItemDecorations(RegisterItemDecorationsEvent event) {
            event.register(ModItems.LIVE_FISH_BAG.get(), new LiveFishBagItemDecorator());
            event.register(ModItems.FISH_SPECIMEN.get(), new SpecimenItemDecorator());
        }
    }

    @Mod.EventBusSubscriber(modid = ForTheFishKing.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class ForgeBusEvents {
        @SubscribeEvent
        public static void onClientRightClickItem(InputEvent.InteractionKeyMappingTriggered event) {
            Player player = Minecraft.getInstance().player;
            if (event.isUseItem() && player != null && ClientReelingState.shouldBlockRodRightClick()
                    && player.getItemInHand(event.getHand()).canPerformAction(ToolActions.FISHING_ROD_CAST)) {
                event.setSwingHand(false);
                event.setCanceled(true);
            }
        }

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
                BaitStatusHud.onClientTick();
                SpecimenInspectHud.onClientTick();
                ClientReelingState.onClientTick();
                Minecraft mc = Minecraft.getInstance();
                AquariumSwimSimulator.onClientTick(mc.level);
                tickHandheldSpecimenParticles(mc);
            }
        }

        @SubscribeEvent
        public static void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            CatchDecisionHud.clear();
            BaitStatusHud.clear();
            SpecimenInspectHud.clear();
            JournalStorage.clearClientJournal();
            ClientReelingState.clear();
            clearRenderCaches();
            AquariumInteractionHandler.clearAll();
        }
    }

    private static void onAquariumFeedReceived(S2CAquariumFeedPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        Level level = mc.level;
        if (level == null) {
            return;
        }
        Vec3 feedPos = new Vec3(payload.feedX(), payload.feedY(), payload.feedZ());
        if (level.getBlockEntity(payload.controllerPos()) instanceof AquariumBlockEntity aquarium) {
            aquarium.applyClientFeedEvent(feedPos, level.getGameTime());
        }

        // Spawn appetizing surface ripple / bubble / ember particles
        for (int i = 0; i < 16; i++) {
            double ox = (level.random.nextDouble() - 0.5) * 0.65;
            double oy = (level.random.nextDouble() - 0.5) * 0.25;
            double oz = (level.random.nextDouble() - 0.5) * 0.65;
            if (payload.lavaHabitat()) {
                level.addParticle(
                        i % 2 == 0 ? ParticleTypes.LAVA : ParticleTypes.FLAME,
                        feedPos.x + ox, feedPos.y + oy, feedPos.z + oz,
                        0.0, 0.03, 0.0
                );
            } else {
                level.addParticle(
                        i % 3 == 0 ? ParticleTypes.SPLASH : (i % 3 == 1 ? ParticleTypes.BUBBLE : ParticleTypes.HAPPY_VILLAGER),
                        feedPos.x + ox, feedPos.y + oy, feedPos.z + oz,
                        0.0, 0.04, 0.0
                );
            }
        }
    }

    private static void tickHandheldSpecimenParticles(Minecraft mc) {
        Level level = mc.level;
        Player self = mc.player;
        if (level == null || self == null || mc.isPaused()) {
            return;
        }
        long now = level.getGameTime();
        boolean selfFirstPerson = mc.options.getCameraType().isFirstPerson();

        for (Player player : level.players()) {
            if (player.distanceToSqr(self) > 24.0 * 24.0) {
                continue;
            }
            // Waist-mounted specimens must not emit particles in front of the camera.
            ItemStack held = player.getMainHandItem();
            if (!(held.getItem() instanceof FishSpecimenItem)) {
                continue;
            }
            HumanoidArm arm = player.getMainArm();
            SpecimenData data = FishSpecimenItem.getSpecimenData(held).orElse(null);
            if (data == null || !data.variant().hasAmbientParticles()) {
                continue;
            }

            FishVariant variant = data.variant();
            boolean showcasing = SpecimenPose.isShowcasing(player);
            int interval = VariantParticleHelper.handheldIntervalTicks(variant, showcasing);
            if (Math.floorMod(now + player.getId() * 7L, interval) != 0L) {
                continue;
            }

            double px;
            double py;
            double pz;
            if (player == self && selfFirstPerson) {
                Vec3 eye = player.getEyePosition();
                Vec3 look = player.getLookAngle();
                Vec3 right = look.cross(new Vec3(0.0, 1.0, 0.0));
                right = right.lengthSqr() > 1.0e-5 ? right.normalize() : new Vec3(1.0, 0.0, 0.0);
                Vec3 up = right.cross(look).normalize();
                double armSign = arm == HumanoidArm.RIGHT ? 1.0 : -1.0;

                Vec3 center = showcasing
                        ? eye.add(look.scale(1.05)).add(up.scale(-0.04))
                        : eye.add(look.scale(0.82)).add(right.scale(0.28 * armSign)).add(up.scale(-0.20));
                double spread = showcasing ? 0.28 : 0.16;
                px = center.x + (level.random.nextDouble() - 0.5) * spread * 2.0;
                py = center.y + (level.random.nextDouble() - 0.5) * spread * 1.2;
                pz = center.z + (level.random.nextDouble() - 0.5) * spread * 2.0;
            } else {
                float bodyYawRad = player.yBodyRot * Mth.DEG_TO_RAD;
                double forwardX = -Mth.sin(bodyYawRad);
                double forwardZ = Mth.cos(bodyYawRad);
                if (showcasing) {
                    boolean both = SpecimenPose.usesBothArms(player, data);
                    double side = both ? 0.0 : (arm == HumanoidArm.RIGHT ? -0.44 : 0.44);
                    double forward = both ? 0.33 : 0.47;
                    px = player.getX() + forwardX * forward + forwardZ * side + (level.random.nextDouble() - 0.5) * 0.42;
                    py = player.getY() + player.getBbHeight() + (both ? 0.22 : 0.02) + (level.random.nextDouble() - 0.5) * 0.22;
                    pz = player.getZ() + forwardZ * forward - forwardX * side + (level.random.nextDouble() - 0.5) * 0.42;
                } else {
                    px = player.getX() + forwardX * 0.46 + (level.random.nextDouble() - 0.5) * 0.42;
                    py = player.getY() + player.getBbHeight() * 0.60 + (level.random.nextDouble() - 0.5) * 0.24;
                    pz = player.getZ() + forwardZ * 0.46 + (level.random.nextDouble() - 0.5) * 0.42;
                }
            }

            VariantParticleHelper.spawnSubtleVariantParticle(level, variant, px, py, pz);
        }
    }

    private static void clearRenderCaches() {
        FishEntityResolver.clearCache();
        TrophyEntityRenderer.clearCache();
        SpecimenMountRenderer.clearCache();
        AquariumEntityPool.clearCache();
        AquariumSwimSimulator.clearAll();
    }
}
