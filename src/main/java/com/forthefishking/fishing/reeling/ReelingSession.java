package com.forthefishking.fishing.reeling;

import com.forthefishking.core.SpecimenData;
import com.forthefishking.registry.ModSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * Runtime server-authoritative reeling session bound to a single player and {@link FishingHook}.
 */
public final class ReelingSession {
    private final UUID playerId;
    private final int hookEntityId;
    private final InteractionHand rodHand;
    private final boolean customHookSubclass;
    @Nullable
    private final List<ItemStack> preRolledDrops;
    @Nullable
    private final SpecimenData preBuiltSpecimen;
    private final ReelingProfile profile;
    private final ReelingPhysics.State state;
    private final Random random = new Random();

    private boolean reelingHeld;
    private float latestPlayerYaw;
    private float latestPlayerPitch;
    private boolean abortRequested;
    private int syncTicker;
    private int audioTicker;
    private int idleNoInputTicks;

    public ReelingSession(
            UUID playerId,
            int hookEntityId,
            InteractionHand rodHand,
            boolean customHookSubclass,
            @Nullable List<ItemStack> preRolledDrops,
            @Nullable SpecimenData preBuiltSpecimen,
            ReelingProfile profile,
            float initialHookAngleRad,
            float initialPlayerYaw,
            float initialPlayerPitch
    ) {
        this.playerId = playerId;
        this.hookEntityId = hookEntityId;
        this.rodHand = rodHand;
        this.customHookSubclass = customHookSubclass;
        this.preRolledDrops = preRolledDrops;
        this.preBuiltSpecimen = preBuiltSpecimen;
        this.profile = profile;
        this.state = ReelingPhysics.State.initial(profile, initialHookAngleRad, random);
        this.reelingHeld = true; // The player just pressed right-click to set the hook
        this.latestPlayerYaw = initialPlayerYaw;
        this.latestPlayerPitch = initialPlayerPitch;
    }

    public UUID playerId() {
        return playerId;
    }

    public int hookEntityId() {
        return hookEntityId;
    }

    public InteractionHand rodHand() {
        return rodHand;
    }

    public boolean isCustomHookSubclass() {
        return customHookSubclass;
    }

    @Nullable
    public List<ItemStack> preRolledDrops() {
        return preRolledDrops;
    }

    @Nullable
    public SpecimenData preBuiltSpecimen() {
        return preBuiltSpecimen;
    }

    public ReelingProfile profile() {
        return profile;
    }

    public ReelingPhysics.State state() {
        return state;
    }

    public void updateInput(boolean reelingHeld, float yaw, float pitch, boolean abort) {
        this.reelingHeld = reelingHeld;
        this.latestPlayerYaw = yaw;
        this.latestPlayerPitch = pitch;
        if (abort) {
            this.abortRequested = true;
        }
        this.idleNoInputTicks = 0;
    }

    public boolean isAbortRequested() {
        return abortRequested;
    }

    public ReelingPhysics.StepResult tick(ServerLevel level, ServerPlayer player, FishingHook hook) {
        // Fallback safety if client stops sending input packets (keep using live player yaw)
        idleNoInputTicks++;
        if (idleNoInputTicks > 10) {
            latestPlayerYaw = player.getYRot();
            latestPlayerPitch = player.getXRot();
        }

        double hookDx = hook.getX() - player.getX();
        double hookDz = hook.getZ() - player.getZ();

        ReelingPhysics.Input input = new ReelingPhysics.Input(
                reelingHeld,
                latestPlayerYaw,
                hookDx,
                hookDz
        );

        ReelingPhysics.StepResult result = ReelingPhysics.step(state, input, profile, random);

        // Animate bobber physically inside valid water/lava bounds without clipping into terrain
        animateBobberInWater(level, player, hook);
        emitFightParticlesAndSounds(level, player, hook);

        return result;
    }

    public boolean shouldSyncToClientNow() {
        syncTicker++;
        return syncTicker == 1 || (syncTicker % 2 == 0);
    }

    public float overstressRatio() {
        if (profile.maxOverstressTicks() <= 0) {
            return 0.0f;
        }
        return Math.max(0.0f, Math.min(1.0f, (float) state.overstressTicks / (float) profile.maxOverstressTicks()));
    }

    public float staminaRatio() {
        if (profile.maxStamina() <= 0.0f) {
            return 0.0f;
        }
        return Math.max(0.0f, Math.min(1.0f, state.stamina / profile.maxStamina()));
    }

    public void damageRodOnSnap(ServerPlayer player) {
        ItemStack rod = player.getItemInHand(rodHand);
        if (rod.isEmpty() || !rod.isDamageableItem()) {
            return;
        }
        // 2-3 durability damage on line snap; never consumes rare TrophyBaitItem
        int damage = 2 + random.nextInt(2);
        EquipmentSlot slot = rodHand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND;
        rod.hurtAndBreak(damage, player, slot);
    }

    private void animateBobberInWater(ServerLevel level, ServerPlayer player, FishingHook hook) {
        Vec3 pos = hook.position();
        double toPlayerX = player.getX() - pos.x;
        double toPlayerZ = player.getZ() - pos.z;
        double horizDist = Math.hypot(toPlayerX, toPlayerZ);

        double moveX = 0.0;
        double moveZ = 0.0;

        if (state.behavior == FishBehaviorState.PULLING || state.behavior == FishBehaviorState.THRASHING) {
            double speed = state.behavior == FishBehaviorState.THRASHING ? 0.24 : 0.13;
            moveX += Math.cos(state.swimAngleRad) * speed;
            moveZ += Math.sin(state.swimAngleRad) * speed;
        }

        // Gently pull bobber closer when reeling in, while keeping minimum clearance from the player's feet
        if (reelingHeld && horizDist > 2.4) {
            double pullSpeed = (state.behavior == FishBehaviorState.THRASHING) ? 0.04 : 0.14;
            moveX += (toPlayerX / horizDist) * pullSpeed;
            moveZ += (toPlayerZ / horizDist) * pullSpeed;
        }

        // Keep bobber within navigable liquid so tiny 3x3 ponds never jam or clip into dirt walls
        double nextX = pos.x + moveX;
        double nextZ = pos.z + moveZ;
        BlockPos candidatePos = BlockPos.containing(nextX, pos.y, nextZ);
        BlockPos belowPos = candidatePos.below();
        boolean nextInFluid = isNavigableFluid(level, candidatePos) || isNavigableFluid(level, belowPos);

        if (!nextInFluid) {
            // Try sliding tangentially along the shoreline, or reverse lateral direction
            state.lateralSign = -state.lateralSign;
            moveX *= -0.35;
            moveZ *= -0.35;
            BlockPos altPos = BlockPos.containing(pos.x + moveX, pos.y, pos.z + moveZ);
            if (!isNavigableFluid(level, altPos) && !isNavigableFluid(level, altPos.below())) {
                moveX = 0.0;
                moveZ = 0.0;
            }
        }

        // Gentle bobbing + dramatic dip during red-line thrashing
        double bobY = (state.behavior == FishBehaviorState.THRASHING)
                ? -0.055 + (random.nextDouble() - 0.5) * 0.05
                : (reelingHeld ? -0.015 : 0.01);

        hook.setDeltaMovement(moveX, bobY, moveZ);
        hook.hurtMarked = true;
    }

    private void emitFightParticlesAndSounds(ServerLevel level, ServerPlayer player, FishingHook hook) {
        double x = hook.getX();
        double y = hook.getY() + 0.12;
        double z = hook.getZ();

        // Splash trails & foamy white wakes scale dramatically with behavior state & fish tier
        if (state.behavior == FishBehaviorState.THRASHING) {
            level.sendParticles(ParticleTypes.SPLASH, x, y, z, 14, 0.42, 0.18, 0.42, 0.26);
            level.sendParticles(ParticleTypes.BUBBLE_POP, x, y, z, 6, 0.32, 0.08, 0.32, 0.07);
            level.sendParticles(ParticleTypes.CLOUD, x, y + 0.04, z, 2, 0.22, 0.02, 0.22, 0.02);
            if (profile.tier().isFishKing() || profile.variant().isFantasy()) {
                level.sendParticles(ParticleTypes.WAX_ON, x, y + 0.22, z, 3, 0.38, 0.22, 0.38, 0.04);
            }
        } else if (state.behavior == FishBehaviorState.PULLING) {
            level.sendParticles(ParticleTypes.SPLASH, x, y, z, 6, 0.28, 0.10, 0.28, 0.15);
            level.sendParticles(ParticleTypes.FISHING, x, y, z, 4, 0.24, 0.05, 0.24, 0.05);
            if (state.elapsedTicks % 3 == 0) {
                level.sendParticles(ParticleTypes.CLOUD, x, y + 0.02, z, 1, 0.14, 0.01, 0.14, 0.01);
            }
        } else if (reelingHeld && state.elapsedTicks % 2 == 0) {
            level.sendParticles(ParticleTypes.SPLASH, x, y, z, 3, 0.18, 0.06, 0.18, 0.09);
            level.sendParticles(ParticleTypes.FISHING, x, y, z, 3, 0.18, 0.04, 0.18, 0.04);
        }

        // Burst water-thrash roar on transition into THRASHING
        if (state.enteredThrashThisTick) {
            float pitch = profile.tier().isFishKing() ? 0.68f : 0.85f;
            level.playSound(null, x, y, z, ModSounds.FISH_THRASH.get(), SoundSource.NEUTRAL, 0.95f, pitch);
        }

        // Periodic reel click / line strain audio feedback
        audioTicker++;
        if (state.tension >= ReelingPhysics.RED_THRESHOLD) {
            if (audioTicker % 4 == 0) {
                float pitch = 1.25f + (state.tension - ReelingPhysics.RED_THRESHOLD) * 2.2f;
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.LINE_STRAIN.get(), SoundSource.PLAYERS, 0.65f, pitch);
            }
        } else if (state.tension >= ReelingPhysics.YELLOW_THRESHOLD && reelingHeld) {
            if (audioTicker % 6 == 0) {
                float pitch = 1.0f + (state.tension - ReelingPhysics.YELLOW_THRESHOLD) * 0.9f;
                level.playSound(null, player.getX(), player.getY(), player.getZ(),
                        ModSounds.LINE_STRAIN.get(), SoundSource.PLAYERS, 0.38f, pitch);
            }
        } else if (reelingHeld && audioTicker % 5 == 0) {
            float pitch = 0.90f + state.tension * 0.55f;
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.REEL_CLICK.get(), SoundSource.PLAYERS, 0.32f, pitch);
        }
    }

    private static boolean isNavigableFluid(ServerLevel level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        return fluid.is(FluidTags.WATER) || fluid.is(FluidTags.LAVA);
    }
}
