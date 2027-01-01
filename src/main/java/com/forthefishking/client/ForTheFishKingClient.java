package com.forthefishking.client;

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
import com.forthefishking.client.render.SpecimenPose;
import com.forthefishking.client.render.SpecimenMountRenderer;
import com.forthefishking.client.render.TrophyEntityRenderer;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.core.VariantParticleHelper;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.FishingJournalItem;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.network.S2CAquariumFeedPayload;
import com.forthefishking.registry.ModBlockEntities;
import com.forthefishking.registry.ModEntities;
import com.forthefishking.registry.ModItems;
import com.forthefishking.registry.ModMenus;
import net.minecraft.client.Minecraft;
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
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = ForTheFishKing.MOD_ID, dist = Dist.CLIENT)
public class ForTheFishKingClient {

    public ForTheFishKingClient(IEventBus modEventBus, ModContainer modContainer) {
        ModNetworking.setClientHandlers(
                ForTheFishKingClient::clearRenderCaches,
                CatchDecisionHud::onPendingCatchReceived,
                CatchDecisionHud::onCatchResult,
                CatchDecisionHud::onBiteHintReceived,
                ForTheFishKingClient::onAquariumFeedReceived,
                ClientReelingState::onStatePayload,
                ClientReelingState::onOutcomePayload
        );
        FishingJournalItem.setClientOpenCallback(() -> Minecraft.getInstance().setScreen(new FishingJournalScreen()));
        AquariumInteractionHandler.setAimedFishProvider(SpecimenInspectHud::getAimedFishFor);

        modEventBus.addListener(SpecimenModelRegistry::onRegisterAdditionalModels);
        modEventBus.addListener(ModKeyMappings::onRegisterKeyMappings);
        modEventBus.addListener(this::onRegisterGuiLayers);
        modEventBus.addListener(this::onRegisterRenderers);
        modEventBus.addListener(this::onModelsBaked);
        modEventBus.addListener(this::onRegisterClientExtensions);
        modEventBus.addListener(this::onRegisterItemDecorations);
        modEventBus.addListener(this::onRegisterMenuScreens);

        NeoForge.EVENT_BUS.addListener(this::onRegisterClientCommands);
        NeoForge.EVENT_BUS.addListener(this::onScreenMouseClick);
        NeoForge.EVENT_BUS.addListener(this::onClientRightClickItem);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(this::onClientLoggingOut);

        ForTheFishKing.LOGGER.info("Initialized For the Fish King! client module");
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

    private void onRegisterMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.SPECIMEN_CASE.get(), SpecimenCaseScreen::new);
        event.register(ModMenus.AQUARIUM.get(), AquariumScreen::new);
    }

    private void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        CatchDecisionHud.registerClientCommands(event);
    }

    private void onScreenMouseClick(ScreenEvent.MouseButtonPressed.Pre event) {
        CatchDecisionHud.onScreenMouseClick(event);
    }

    // Cancel before MultiPlayerGameMode starts prediction and sends a use-item packet.
    private void onClientRightClickItem(InputEvent.InteractionKeyMappingTriggered event) {
        Player player = Minecraft.getInstance().player;
        if (event.isUseItem() && player != null && ClientReelingState.shouldBlockRodRightClick()
                && player.getItemInHand(event.getHand()).canPerformAction(ItemAbilities.FISHING_ROD_CAST)) {
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    private void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAbove(
                VanillaGuiLayers.HOTBAR,
                ForTheFishKing.id("catch_decision"),
                CatchDecisionHud::render
        );
        event.registerAbove(
                VanillaGuiLayers.HOTBAR,
                ForTheFishKing.id("bait_status"),
                BaitStatusHud::render
        );
        event.registerAbove(
                VanillaGuiLayers.CROSSHAIR,
                ForTheFishKing.id("specimen_inspect"),
                SpecimenInspectHud::render
        );
        event.registerAbove(
                VanillaGuiLayers.CROSSHAIR,
                ForTheFishKing.id("reeling_hud"),
                ReelingHud::render
        );
    }

    private void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ModEntities.SPECIMEN_MOUNT.get(), SpecimenMountRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.AQUARIUM_CONTROLLER.get(), AquariumBlockEntityRenderer::new);
    }

    private void onRegisterClientExtensions(RegisterClientExtensionsEvent event) {
        IClientItemExtensions sharedSpecimenExt = new IClientItemExtensions() {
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
        };
        event.registerItem(sharedSpecimenExt, ModItems.FISH_SPECIMEN.get(), ModItems.LIVE_FISH_BAG.get());
    }

    private void onRegisterItemDecorations(RegisterItemDecorationsEvent event) {
        event.register(ModItems.FISH_SPECIMEN.get(), new SpecimenItemDecorator());
        event.register(ModItems.LIVE_FISH_BAG.get(), new LiveFishBagItemDecorator());
    }

    private void onClientTick(ClientTickEvent.Post event) {
        CatchDecisionHud.onClientTick();
        BaitStatusHud.onClientTick();
        SpecimenInspectHud.onClientTick();
        ClientReelingState.onClientTick();
        Minecraft mc = Minecraft.getInstance();
        AquariumSwimSimulator.onClientTick(mc.level);
        tickHandheldSpecimenParticles(mc);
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

    private void onClientLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CatchDecisionHud.clear();
        BaitStatusHud.clear();
        SpecimenInspectHud.clear();
        ClientReelingState.clear();
        clearRenderCaches();
        AquariumInteractionHandler.clearAll();
    }

    private void onModelsBaked(ModelEvent.BakingCompleted event) {
        clearRenderCaches();
    }

    private static void clearRenderCaches() {
        FishEntityResolver.clearCache();
        TrophyEntityRenderer.clearCache();
        SpecimenMountRenderer.clearCache();
        AquariumEntityPool.clearCache();
        AquariumSwimSimulator.clearAll();
    }
}
