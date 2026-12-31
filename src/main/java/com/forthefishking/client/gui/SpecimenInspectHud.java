package com.forthefishking.client.gui;

import com.forthefishking.aquarium.AquariumBlockEntity;
import com.forthefishking.aquarium.AquariumControllerBlock;
import com.forthefishking.aquarium.AquariumFishEntry;
import com.forthefishking.aquarium.AquariumGeometry;
import com.forthefishking.aquarium.AquariumInteractionHandler;
import com.forthefishking.client.aquarium.AquariumSwimSimulator;
import com.forthefishking.compat.CompatHooks;
import com.forthefishking.config.ModClientConfig;
import com.forthefishking.core.FishHabitat;
import com.forthefishking.core.FishTier;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.entity.SpecimenMountEntity;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.LiveFishBagItem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiComponent;
import com.forthefishking.client.gui.LegacyGui;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.gui.overlay.ForgeGui;

import java.util.Optional;
import java.util.UUID;

/**
 * Native crosshair inspection panel for both:
 * <ul>
 *   <li>Wall-mounted {@link SpecimenMountEntity} trophies</li>
 *   <li>Live ornamental fish swimming behind aquarium glass (via client ray-sphere intersection)
 *       and aquarium controller status summaries</li>
 * </ul>
 * Smoothly fades in/out and respects Jade/WTHIT configuration.
 */
public final class SpecimenInspectHud {
    private static SpecimenMountEntity lastTarget;
    private static BlockPos lastAquariumController;
    private static AquariumFishEntry lastAquariumFish;
    private static AquariumBlockEntity lastAquariumStatus;
    private static boolean aimingAtFish;
    private static float fadeProgress = 0.0f;

    private SpecimenInspectHud() {}

    public static void clear() {
        aimingAtFish = false;
        lastTarget = null;
        lastAquariumController = null;
        lastAquariumFish = null;
        lastAquariumStatus = null;
        fadeProgress = 0.0f;
    }

    /**
     * Returns the UUID of the swimming fish currently under the player's crosshair for the given aquarium,
     * allowing {@code EmptyLiveFishBagItem} right-click to prioritize scooping that exact fish.
     */
    public static Optional<UUID> getAimedFishFor(BlockPos controllerPos) {
        if (aimingAtFish && controllerPos != null && controllerPos.equals(lastAquariumController) && lastAquariumFish != null) {
            return Optional.of(lastAquariumFish.entryId());
        }
        return Optional.empty();
    }

    public static void onClientTick() {
        // A fading card is not a valid selection for a new scoop.
        aimingAtFish = false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }

        // Priority 1: Wall-mounted specimen entity
        if (mc.crosshairPickEntity instanceof SpecimenMountEntity mount && mount.isAlive()) {
            lastTarget = mount;
            lastAquariumController = null;
            lastAquariumFish = null;
            lastAquariumStatus = null;
            fadeProgress = Math.min(1.0f, fadeProgress + 0.25f);
            return;
        }

        // Priority 2: Looking through aquarium glass or at an Aquarium Controller
        if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            BlockPos hitPos = bhr.getBlockPos();
            BlockPos controllerPos = AquariumInteractionHandler.findControllerForBlock(mc.level, hitPos);
            if (controllerPos != null) {
                BlockEntity be = mc.level.getBlockEntity(controllerPos);
                if (be instanceof AquariumBlockEntity aquarium) {
                    Vec3 eyePos = mc.player.getEyePosition(1.0f);
                    Vec3 lookVec = mc.player.getViewVector(1.0f).normalize();
                    Optional<AquariumFishEntry> hitFish = AquariumSwimSimulator.raycastFish(
                            controllerPos, aquarium.getSwimmingFish(), eyePos, lookVec, 10.0, 1.0f
                    );
                    if (hitFish.isPresent()) {
                        aimingAtFish = true;
                        lastTarget = null;
                        lastAquariumController = controllerPos.immutable();
                        lastAquariumFish = hitFish.get();
                        lastAquariumStatus = null;
                        fadeProgress = Math.min(1.0f, fadeProgress + 0.25f);
                        return;
                    }
                    if (mc.level.getBlockState(hitPos).getBlock() instanceof AquariumControllerBlock) {
                        lastTarget = null;
                        lastAquariumController = controllerPos.immutable();
                        lastAquariumFish = null;
                        lastAquariumStatus = aquarium;
                        fadeProgress = Math.min(1.0f, fadeProgress + 0.25f);
                        return;
                    }
                }
            }
        }

        fadeProgress = Math.max(0.0f, fadeProgress - 0.25f);
        if (fadeProgress <= 0.0f) {
            lastTarget = null;
            lastAquariumController = null;
            lastAquariumFish = null;
            lastAquariumStatus = null;
        }
    }

    public static void render(ForgeGui gui, PoseStack graphics, float partialTick, int screenWidth, int screenHeight) {
        if (!ModClientConfig.ENABLE_INSPECT_HUD.get()) {
            return;
        }
        if (ModClientConfig.HIDE_INSPECT_HUD_WHEN_JADE_PRESENT.get() && CompatHooks.isAnyTooltipOverlayModLoaded()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || fadeProgress <= 0.02f) {
            return;
        }

        int alpha = (int) (Mth.clamp(fadeProgress, 0.0f, 1.0f) * 255.0f);
        if (alpha < 10) {
            return;
        }

        if (lastTarget != null) {
            Optional<SpecimenData> dataOpt = lastTarget.getSpecimenData();
            if (dataOpt.isEmpty()) {
                renderEmptyMountHint(graphics, mc.font, alpha);
            } else {
                renderSpecimenCard(graphics, mc.font, dataOpt.get(), alpha, false, FishHabitat.WATER);
            }
        } else if (lastAquariumFish != null) {
            FishHabitat hab = LiveFishBagItem.resolveHabitat(lastAquariumFish.liveFish());
            renderSpecimenCard(graphics, mc.font, lastAquariumFish.liveFish().specimen(), alpha, true, hab);
        } else if (lastAquariumStatus != null) {
            renderAquariumStatusCard(graphics, mc.font, lastAquariumStatus, alpha);
        }
    }

    private static void renderEmptyMountHint(PoseStack graphics, Font font, int alpha) {
        String mountItemKey = "item.forthefishking." + lastTarget.getMountMaterial().itemId();
        Component title = Component.translatable(mountItemKey)
                .withStyle(ChatFormatting.GOLD);
        Component hint = Component.translatable("hud.forthefishking.inspect.empty_hint")
                .withStyle(ChatFormatting.GRAY);

        int width = Math.max(font.width(title), font.width(hint)) + 16;
        int height = 30;
        int x = (net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth() - width) / 2;
        int y = (net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2) + 14;

        int bgAlpha = (alpha * 210) / 255;
        GuiComponent.fill(graphics, x, y, x + width, y + height, (bgAlpha << 24) | 0x1D1611);
        LegacyGui.drawOutline(graphics, x, y, width, height, (alpha << 24) | 0x6B5139);

        GuiComponent.drawCenteredString(graphics, font, title, x + width / 2, y + 5, (alpha << 24) | 0xFFDDAA);
        GuiComponent.drawCenteredString(graphics, font, hint, x + width / 2, y + 17, (alpha << 24) | 0xBBBBBB);
    }

    private static void renderAquariumStatusCard(PoseStack graphics, Font font, AquariumBlockEntity aquarium, int alpha) {
        AquariumGeometry.Result geom = aquarium.getGeometry();
        boolean isLava = geom.valid() && geom.habitat() == FishHabitat.LAVA;

        Component title = Component.translatable("block.forthefishking.aquarium_controller")
                .withStyle(isLava ? ChatFormatting.GOLD : ChatFormatting.AQUA, ChatFormatting.BOLD);
        Component statusLine;
        if (geom.valid()) {
            statusLine = Component.translatable(
                    "hud.forthefishking.aquarium.status_valid",
                    geom.habitat().displayName(),
                    geom.sizeX(), geom.sizeY(), geom.sizeZ(),
                    aquarium.getFishCount(), aquarium.getMaxFishCapacity(),
                    geom.decorScore()
            ).withStyle(ChatFormatting.GRAY);
        } else {
            statusLine = Component.translatable(geom.failure().translationKey()).withStyle(ChatFormatting.RED);
        }
        Component hintLine = Component.translatable("hud.forthefishking.aquarium.controller_controls")
                .withStyle(ChatFormatting.DARK_GRAY);

        int contentW = Math.max(font.width(title), Math.max(font.width(statusLine), font.width(hintLine)));
        int width = Math.max(160, contentW + 18);
        int height = 44;
        int x = (net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth() - width) / 2;
        int y = (net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2) + 14;

        int bgAlpha = (alpha * 220) / 255;
        int bgRgb = isLava ? 0x1F1410 : 0x101B22;
        int borderRgb = isLava ? 0xB85A26 : 0x3E8FA8;
        int accentRgb = isLava ? 0xFF8833 : 0x53C9E8;

        GuiComponent.fill(graphics, x, y, x + width, y + height, (bgAlpha << 24) | bgRgb);
        GuiComponent.fill(graphics, x, y, x + width, y + 2, (alpha << 24) | accentRgb);
        LegacyGui.drawOutline(graphics, x, y, width, height, (alpha << 24) | borderRgb);

        int textX = x + 9;
        LegacyGui.drawString(graphics, font, title, textX, y + 6, (alpha << 24) | 0xFFFFFF, true);
        LegacyGui.drawString(graphics, font, statusLine, textX, y + 19, (alpha << 24) | 0xDDDDDD, false);
        LegacyGui.drawString(graphics, font, hintLine, textX, y + 31, (alpha << 24) | 0x888888, false);
    }

    private static void renderSpecimenCard(
            PoseStack graphics,
            Font font,
            SpecimenData data,
            int alpha,
            boolean isLiveAquariumFish,
            FishHabitat habitat
    ) {
        FishTier tier = data.tier();
        Component fishName = FishSpecimenItem.resolveFishDisplayName(data.sourceItem());

        Component titleLine = (tier.isFishKing() ? Component.literal("★ ") : Component.empty())
                .append(Component.literal("["))
                .append(tier.displayName())
                .append(Component.literal("] "))
                .append(data.variant().isVariant()
                        ? data.variant().displayName().append(Component.literal(" "))
                        : Component.empty())
                .append(fishName.copy().withStyle(ChatFormatting.WHITE));
        if (data.isPersonalRecord()) {
            titleLine = titleLine.copy()
                    .append(Component.literal(" "))
                    .append(Component.translatable("hud.forthefishking.inspect.record_star")
                            .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        }

        Component measureLine = Component.translatable(
                "hud.forthefishking.inspect.measurements",
                Component.literal(data.formattedLength()).withStyle(ChatFormatting.WHITE),
                Component.literal(data.formattedWeight()).withStyle(ChatFormatting.WHITE)
        ).withStyle(ChatFormatting.GRAY);

        Component biomeName = Component.translatable("biome." + data.biomeId().getNamespace() + "." + data.biomeId().getPath());
        String catcherDisplay = data.catcherName().isEmpty() ? "?" : data.catcherName();
        Component metaLine = Component.translatable(
                "hud.forthefishking.inspect.meta",
                Component.literal(catcherDisplay).withStyle(ChatFormatting.AQUA),
                biomeName.copy().withStyle(ChatFormatting.GREEN),
                Component.literal(String.valueOf(data.caughtGameDay())).withStyle(ChatFormatting.YELLOW)
        ).withStyle(ChatFormatting.GRAY);

        Component controlsLine = Component.translatable(
                isLiveAquariumFish
                        ? "hud.forthefishking.inspect.aquarium_controls"
                        : "hud.forthefishking.inspect.controls"
        ).withStyle(ChatFormatting.DARK_GRAY);

        int contentW = Math.max(
                Math.max(font.width(titleLine), font.width(measureLine)),
                Math.max(font.width(metaLine), font.width(controlsLine))
        );
        int width = Math.max(150, contentW + 18);
        int height = 56;

        int x = (net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledWidth() - width) / 2;
        int y = (net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight() / 2) + 14;

        int bgAlpha = (alpha * 220) / 255;
        int accentColor = (alpha << 24) | (tier.colorRgb() & 0xFFFFFF);
        int bgRgb = isLiveAquariumFish
                ? (habitat == FishHabitat.LAVA ? 0x1E130F : 0x101B22)
                : 0x1A1410;
        int borderRgb = isLiveAquariumFish
                ? (habitat == FishHabitat.LAVA ? 0xA85424 : 0x3A8299)
                : 0x6D523A;

        GuiComponent.fill(graphics, x, y, x + width, y + height, (bgAlpha << 24) | bgRgb);
        GuiComponent.fill(graphics, x, y, x + width, y + 2, accentColor);
        LegacyGui.drawOutline(graphics, x, y, width, height, (alpha << 24) | borderRgb);

        int textX = x + 9;
        LegacyGui.drawString(graphics, font, titleLine, textX, y + 6, (alpha << 24) | 0xFFFFFF, true);
        LegacyGui.drawString(graphics, font, measureLine, textX, y + 19, (alpha << 24) | 0xDDDDDD, false);
        LegacyGui.drawString(graphics, font, metaLine, textX, y + 31, (alpha << 24) | 0xCCCCCC, false);
        LegacyGui.drawString(graphics, font, controlsLine, textX, y + 43, (alpha << 24) | 0x888888, false);
    }
}
