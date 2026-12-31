package com.forthefishking.entity;

import com.forthefishking.core.FishVariant;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.core.VariantParticleHelper;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.LiveFishBagItem;
import com.forthefishking.registry.ModEntities;
import com.forthefishking.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Wall-mounted 3D trophy display entity.
 * Dynamically expands its wall-parallel AABB to match the mounted fish's real scaled length
 * while keeping perpendicular depth thin (0.15..0.25 blocks) and expanding its culling AABB.
 */
public class SpecimenMountEntity extends HangingEntity {
    private static final EntityDataAccessor<ItemStack> DATA_SPECIMEN =
            SynchedEntityData.defineId(SpecimenMountEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<String> DATA_MATERIAL =
            SynchedEntityData.defineId(SpecimenMountEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Boolean> DATA_FLIPPED =
            SynchedEntityData.defineId(SpecimenMountEntity.class, EntityDataSerializers.BOOLEAN);

    private static final String TAG_FACING = "Facing";
    private static final String TAG_MATERIAL = "Material";
    private static final String TAG_FLIPPED = "Flipped";
    private static final String TAG_SPECIMEN = "Specimen";

    // Cached decoded data & metric scale to avoid per-tick DataComponent & FishSpec lookups on 50+ mount walls
    private Optional<SpecimenData> cachedSpecimenData;
    private float cachedFishRenderScale = Float.NaN;

    public SpecimenMountEntity(EntityType<? extends SpecimenMountEntity> entityType, Level level) {
        super(entityType, level);
    }

    public SpecimenMountEntity(Level level, BlockPos pos, Direction facing, MountMaterial material) {
        super(ModEntities.SPECIMEN_MOUNT.get(), level, pos);
        this.entityData.set(DATA_MATERIAL, material.getSerializedName());
        this.setDirection(facing.getAxis().isHorizontal() ? facing : Direction.NORTH);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SPECIMEN, ItemStack.EMPTY);
        builder.define(DATA_MATERIAL, MountMaterial.OAK.getSerializedName());
        builder.define(DATA_FLIPPED, false);
    }

    public ItemStack getSpecimenStack() {
        return this.entityData.get(DATA_SPECIMEN);
    }

    public Optional<SpecimenData> getSpecimenData() {
        if (cachedSpecimenData == null) {
            cachedSpecimenData = FishSpecimenItem.getSpecimenData(getSpecimenStack());
        }
        return cachedSpecimenData;
    }

    public boolean hasSpecimen() {
        return !getSpecimenStack().isEmpty();
    }

    public void setSpecimenStack(ItemStack stack) {
        ItemStack copy = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        this.entityData.set(DATA_SPECIMEN, copy);
        invalidateSpecimenCache();
        this.recalculateBoundingBox();
    }

    private void invalidateSpecimenCache() {
        this.cachedSpecimenData = null;
        this.cachedFishRenderScale = Float.NaN;
    }

    public MountMaterial getMountMaterial() {
        return MountMaterial.byName(this.entityData.get(DATA_MATERIAL));
    }

    public void setMountMaterial(MountMaterial material) {
        this.entityData.set(DATA_MATERIAL, material.getSerializedName());
    }

    public boolean isFlipped() {
        return this.entityData.get(DATA_FLIPPED);
    }

    public void setFlipped(boolean flipped) {
        this.entityData.set(DATA_FLIPPED, flipped);
    }

    /**
     * Returns the wall display scale factor for the mounted fish, or {@code 0} when empty.
     */
    public float getFishRenderScale() {
        if (!Float.isNaN(cachedFishRenderScale)) {
            return cachedFishRenderScale;
        }
        Optional<SpecimenData> dataOpt = getSpecimenData();
        if (dataOpt.isEmpty()) {
            cachedFishRenderScale = 0.0f;
            return 0.0f;
        }
        SpecimenData data = dataOpt.get();
        FishSpec spec = FishSpecManager.INSTANCE.resolve(data.sourceItem());
        cachedFishRenderScale = spec.computeWallScale(data.lengthCm());
        return cachedFishRenderScale;
    }

    @Override
    protected AABB calculateBoundingBox(BlockPos pos, Direction facing) {
        float scale = this.entityData != null ? getFishRenderScale() : 0.0f;
        return SpecimenMountBounds.computeWallBox(pos, facing, scale);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        return SpecimenMountBounds.computeCullingBox(this.getBoundingBox());
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double distanceSqr) {
        double maxDist = 64.0 * getViewScale();
        return distanceSqr < maxDist * maxDist;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_SPECIMEN.equals(key)) {
            invalidateSpecimenCache();
            this.recalculateBoundingBox();
        }
    }

    /**
     * Only requires the plaque's own anchor block behind {@code this.pos} to stay sturdy,
     * allowing giant mounted fish to overhang pillars or neighboring air spaces safely.
     */
    @Override
    public boolean survives() {
        Direction dir = this.direction != null ? this.direction : Direction.NORTH;
        BlockPos supportPos = this.pos.relative(dir.getOpposite());
        if (!this.level().getBlockState(supportPos).isFaceSturdy(this.level(), supportPos, dir)) {
            return false;
        }

        // Prevent two mounts from stacking on the exact same anchor block & wall direction
        AABB anchorCheck = SpecimenMountBounds.computeWallBox(this.pos, dir, 0.0f).deflate(0.05);
        List<SpecimenMountEntity> overlapping = this.level().getEntitiesOfClass(
                SpecimenMountEntity.class, anchorCheck,
                other -> other != this && other.pos.equals(this.pos) && other.getDirection() == dir
        );
        return overlapping.isEmpty();
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);

        // 1. Mount a fish specimen onto an empty plaque (or sneak+right-click with a live fish bag to preserve & mount)
        if (!hasSpecimen()) {
            if (held.getItem() instanceof FishSpecimenItem && FishSpecimenItem.getSpecimenData(held).isPresent()) {
                if (!this.level().isClientSide()) {
                    setSpecimenStack(held);
                    if (!player.getAbilities().instabuild) {
                        held.shrink(1);
                    }
                    this.playSound(SoundEvents.ITEM_FRAME_ADD_ITEM, 1.0f, 1.0f);
                    this.gameEvent(GameEvent.BLOCK_CHANGE, player);
                }
                return InteractionResult.sidedSuccess(this.level().isClientSide());
            }
            if (player.isShiftKeyDown()
                    && held.getItem() instanceof LiveFishBagItem
                    && LiveFishBagItem.getSpecimenData(held).isPresent()) {
                if (!this.level().isClientSide()) {
                    SpecimenData specimenData = LiveFishBagItem.getSpecimenData(held).get();
                    setSpecimenStack(FishSpecimenItem.createStack(specimenData));
                    if (!player.getAbilities().instabuild) {
                        held.shrink(1);
                        ItemStack emptyBag = new ItemStack(ModItems.EMPTY_LIVE_FISH_BAG.get());
                        if (!player.getInventory().add(emptyBag)) {
                            player.drop(emptyBag, false);
                        }
                    }
                    this.playSound(SoundEvents.ITEM_FRAME_ADD_ITEM, 1.0f, 1.0f);
                    this.gameEvent(GameEvent.BLOCK_CHANGE, player);
                }
                return InteractionResult.sidedSuccess(this.level().isClientSide());
            }
            return InteractionResult.PASS;
        }

        // 2. Sneak + right-click safely pops the mounted specimen back to the player
        if (player.isShiftKeyDown()) {
            if (!this.level().isClientSide()) {
                popSpecimenToPlayer(player);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }

        // 3. Regular right-click flips fish head direction (left <-> right) for symmetrical trophy walls
        if (!this.level().isClientSide()) {
            setFlipped(!isFlipped());
            this.playSound(SoundEvents.ITEM_FRAME_ROTATE_ITEM, 0.85f, 1.0f);
            this.gameEvent(GameEvent.BLOCK_CHANGE, player);
        }
        return InteractionResult.sidedSuccess(this.level().isClientSide());
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        if (this.isInvulnerableTo(source)) {
            return false;
        }
        if (hasSpecimen() && !source.isCreativePlayer()) {
            if (!this.level().isClientSide()) {
                Entity attacker = source.getEntity();
                if (attacker instanceof Player player) {
                    popSpecimenToPlayer(player);
                } else {
                    dropSpecimenOnly();
                }
            }
            return true;
        }
        return super.hurt(source, amount);
    }

    private void popSpecimenToPlayer(Player player) {
        ItemStack specimen = getSpecimenStack().copy();
        setSpecimenStack(ItemStack.EMPTY);
        this.playSound(SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.0f, 1.0f);
        this.gameEvent(GameEvent.BLOCK_CHANGE, player);
        if (!specimen.isEmpty() && !player.getInventory().add(specimen)) {
            this.spawnAtLocation(specimen, 0.1f);
        }
    }

    private void dropSpecimenOnly() {
        ItemStack specimen = getSpecimenStack().copy();
        setSpecimenStack(ItemStack.EMPTY);
        this.playSound(SoundEvents.ITEM_FRAME_REMOVE_ITEM, 1.0f, 1.0f);
        if (!specimen.isEmpty() && this.level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
            this.spawnAtLocation(specimen, 0.1f);
        }
    }

    @Override
    public void dropItem(@Nullable Entity breaker) {
        this.playSound(SoundEvents.ITEM_FRAME_BREAK, 1.0f, 1.0f);
        if (!this.level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
            return;
        }
        if (breaker instanceof Player player && player.getAbilities().instabuild) {
            return;
        }
        ItemStack specimen = getSpecimenStack().copy();
        if (!specimen.isEmpty()) {
            setSpecimenStack(ItemStack.EMPTY);
            this.spawnAtLocation(specimen, 0.1f);
        }
        this.spawnAtLocation(getMountItemStack(), 0.1f);
    }

    @Override
    public void playPlacementSound() {
        this.playSound(SoundEvents.ITEM_FRAME_PLACE, 1.0f, 1.0f);
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide()) {
            return;
        }
        Optional<SpecimenData> dataOpt = getSpecimenData();
        if (dataOpt.isEmpty()) {
            return;
        }
        SpecimenData data = dataOpt.get();
        if (this.tickCount % 18 == 0 && getMountMaterial().isPrestigious() && data.tier().isFishKing()) {
            spawnRoyalFishKingAura();
        }
        FishVariant variant = data.variant();
        if (variant.hasAmbientParticles()) {
            int interval = VariantParticleHelper.ambientIntervalTicks(variant);
            if ((this.tickCount + this.getId() * 5) % interval == 0) {
                spawnVariantAmbientAura(variant);
            }
        }
    }

    private void spawnVariantAmbientAura(FishVariant variant) {
        float chance = variant.isFantasy() ? 0.75f : (variant.isRealistic() ? 0.65f : 0.55f);
        if (this.random.nextFloat() > chance) {
            return;
        }
        AABB box = this.getBoundingBox();
        Direction facing = this.getDirection();
        double nx = facing.getStepX();
        double nz = facing.getStepZ();
        double centerX = (box.minX + box.maxX) * 0.5;
        double centerZ = (box.minZ + box.maxZ) * 0.5;
        double lateralSpan = facing.getAxis() == Direction.Axis.Z ? box.getXsize() : box.getZsize();
        // Keep subtle sparkles along the upper/outer rim so they never obscure small fish
        double edgeOffset = (this.random.nextBoolean() ? 1.0 : -1.0) * (0.24 + this.random.nextDouble() * Math.max(0.18, lateralSpan * 0.35));
        double px = centerX + nx * 0.22 + (facing.getAxis() == Direction.Axis.Z ? edgeOffset : 0.0);
        double pz = centerZ + nz * 0.22 + (facing.getAxis() == Direction.Axis.X ? edgeOffset : 0.0);
        double py = box.maxY + 0.04 + this.random.nextDouble() * 0.16;

        VariantParticleHelper.spawnSubtleVariantParticle(this.level(), variant, px, py, pz);
    }

    private void spawnRoyalFishKingAura() {
        if (this.random.nextFloat() > 0.65f) {
            return;
        }
        AABB box = this.getBoundingBox();
        Direction facing = this.getDirection();
        double nx = facing.getStepX();
        double nz = facing.getStepZ();
        double centerX = (box.minX + box.maxX) * 0.5;
        double centerZ = (box.minZ + box.maxZ) * 0.5;

        // Place a single subtle sparkle above the crown / upper rim so the fish stays 100% clear
        double crownSpread = (this.random.nextDouble() - 0.5) * 0.42;
        double crownX = centerX + nx * 0.24 + (facing.getAxis() == Direction.Axis.Z ? crownSpread : 0.0);
        double crownZ = centerZ + nz * 0.24 + (facing.getAxis() == Direction.Axis.X ? crownSpread : 0.0);
        double crownY = box.maxY + 0.14 + this.random.nextDouble() * 0.20;

        this.level().addParticle(
                this.random.nextBoolean() ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON,
                crownX, crownY, crownZ, 0.0, 0.012, 0.0
        );
    }

    @Override
    public ItemStack getPickResult() {
        return hasSpecimen() ? getSpecimenStack().copy() : getMountItemStack();
    }

    public ItemStack getMountItemStack() {
        return new ItemStack(ModItems.mountItem(getMountMaterial()).get());
    }

    @Override
    public void move(MoverType type, Vec3 pos) {
        if (!this.level().isClientSide() && this.isAlive() && pos.lengthSqr() > 0.0) {
            this.kill();
            this.dropItem(null);
        }
    }

    @Override
    public void push(double x, double y, double z) {
        // Wall mounts are immobile and never pushed by mobs/players
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putByte(TAG_FACING, (byte) this.direction.get3DDataValue());
        tag.putString(TAG_MATERIAL, getMountMaterial().getSerializedName());
        tag.putBoolean(TAG_FLIPPED, isFlipped());
        ItemStack specimen = getSpecimenStack();
        if (!specimen.isEmpty()) {
            tag.put(TAG_SPECIMEN, specimen.save(this.registryAccess()));
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        Direction loadedDir = Direction.from3DDataValue(tag.getByte(TAG_FACING));
        this.setDirection(loadedDir.getAxis().isHorizontal() ? loadedDir : Direction.NORTH);
        if (tag.contains(TAG_MATERIAL)) {
            setMountMaterial(MountMaterial.byName(tag.getString(TAG_MATERIAL)));
        }
        setFlipped(tag.getBoolean(TAG_FLIPPED));
        if (tag.contains(TAG_SPECIMEN)) {
            ItemStack loaded = ItemStack.parseOptional(this.registryAccess(), tag.getCompound(TAG_SPECIMEN));
            setSpecimenStack(loaded);
        } else {
            setSpecimenStack(ItemStack.EMPTY);
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        // Wall mounts stay permanently anchored to their supporting BlockPos and never interpolate across blocks.
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity serverEntity) {
        return new ClientboundAddEntityPacket(this, this.direction.get3DDataValue(), this.getPos());
    }

    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        super.recreateFromPacket(packet);
        this.pos = BlockPos.containing(packet.getX(), packet.getY(), packet.getZ());
        Direction dir = Direction.from3DDataValue(packet.getData());
        this.setDirection(dir.getAxis().isHorizontal() ? dir : Direction.NORTH);
        this.syncPacketPositionCodec(this.getX(), this.getY(), this.getZ());
    }
}
