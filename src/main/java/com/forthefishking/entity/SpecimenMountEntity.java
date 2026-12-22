package com.forthefishking.entity;

import com.forthefishking.core.FishVariant;
import com.forthefishking.core.MountMaterial;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.registry.ModEntities;
import com.forthefishking.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import org.joml.Vector3f;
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
        return FishSpecimenItem.getSpecimenData(getSpecimenStack());
    }

    public boolean hasSpecimen() {
        return !getSpecimenStack().isEmpty();
    }

    public void setSpecimenStack(ItemStack stack) {
        ItemStack copy = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
        this.entityData.set(DATA_SPECIMEN, copy);
        this.recalculateBoundingBox();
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
        Optional<SpecimenData> dataOpt = getSpecimenData();
        if (dataOpt.isEmpty()) {
            return 0.0f;
        }
        SpecimenData data = dataOpt.get();
        FishSpec spec = FishSpecManager.INSTANCE.resolve(data.sourceItem());
        return spec.computeWallScale(data.lengthCm());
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

        // 1. Mount a fish specimen onto an empty plaque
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

    private static final DustParticleOptions ROYAL_GOLD_DUST =
            new DustParticleOptions(new Vector3f(1.0f, 0.84f, 0.22f), 1.15f);
    private static final DustParticleOptions STARLIGHT_DUST =
            new DustParticleOptions(new Vector3f(0.62f, 0.90f, 1.0f), 1.0f);
    private static final DustParticleOptions ABYSSAL_DUST =
            new DustParticleOptions(new Vector3f(0.58f, 0.24f, 0.95f), 1.05f);
    private static final DustParticleOptions CELESTIAL_DUST =
            new DustParticleOptions(new Vector3f(1.0f, 0.95f, 0.62f), 1.25f);
    private static final DustParticleOptions PEARL_DUST =
            new DustParticleOptions(new Vector3f(1.0f, 0.94f, 0.96f), 0.75f);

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
        if (this.tickCount % 3 == 0 && getMountMaterial().isPrestigious() && data.tier().isFishKing()) {
            spawnRoyalFishKingAura();
        }
        if (data.variant().hasAmbientParticles()) {
            spawnVariantAmbientAura(data.variant());
        }
    }

    private void spawnVariantAmbientAura(FishVariant variant) {
        int interval = variant.isFantasy() ? 4 : 14;
        if (this.tickCount % interval != 0) {
            return;
        }
        AABB box = this.getBoundingBox();
        Direction facing = this.getDirection();
        double nx = facing.getStepX();
        double nz = facing.getStepZ();
        double centerX = (box.minX + box.maxX) * 0.5;
        double centerZ = (box.minZ + box.maxZ) * 0.5;
        double frontOffset = 0.22 + this.random.nextDouble() * 0.18;
        double lateralSpan = facing.getAxis() == Direction.Axis.Z ? box.getXsize() : box.getZsize();
        double lateralJitter = (this.random.nextDouble() - 0.5) * Math.max(0.65, lateralSpan * 0.88);
        double px = centerX + nx * frontOffset + (facing.getAxis() == Direction.Axis.Z ? lateralJitter : 0.0);
        double pz = centerZ + nz * frontOffset + (facing.getAxis() == Direction.Axis.X ? lateralJitter : 0.0);
        double py = box.minY + this.random.nextDouble() * (box.getYsize() + 0.12);

        switch (variant) {
            case STARLIGHT -> {
                this.level().addParticle(STARLIGHT_DUST, px, py, pz, 0.0, 0.02, 0.0);
                if (this.tickCount % 8 == 0) {
                    this.level().addParticle(ParticleTypes.END_ROD, px, py, pz, 0.0, 0.015, 0.0);
                }
            }
            case ABYSSAL -> {
                this.level().addParticle(ABYSSAL_DUST, px, py, pz, 0.0, 0.014, 0.0);
                if (this.tickCount % 8 == 0) {
                    this.level().addParticle(ParticleTypes.REVERSE_PORTAL, px, py, pz, nx * 0.01, 0.01, nz * 0.01);
                }
            }
            case CELESTIAL -> {
                this.level().addParticle(CELESTIAL_DUST, px, py, pz, nx * 0.006, 0.024, nz * 0.006);
                this.level().addParticle(this.tickCount % 8 == 0 ? ParticleTypes.END_ROD : ParticleTypes.WAX_ON,
                        px, py, pz, 0.0, 0.02, 0.0);
            }
            case GOLDEN -> this.level().addParticle(ParticleTypes.WAX_ON, px, py, pz, 0.0, 0.012, 0.0);
            case ALBINO -> this.level().addParticle(PEARL_DUST, px, py, pz, 0.0, 0.01, 0.0);
            default -> {}
        }
    }

    private void spawnRoyalFishKingAura() {
        AABB box = this.getBoundingBox();
        Direction facing = this.getDirection();
        double nx = facing.getStepX();
        double nz = facing.getStepZ();
        double centerX = (box.minX + box.maxX) * 0.5;
        double centerZ = (box.minZ + box.maxZ) * 0.5;

        // Offset particles clearly in front of the mounted fish so they are never hidden inside the wall or fish body
        double frontOffset = 0.24 + this.random.nextDouble() * 0.20;
        double lateralSpan = facing.getAxis() == Direction.Axis.Z ? box.getXsize() : box.getZsize();
        double lateralJitter = (this.random.nextDouble() - 0.5) * Math.max(0.75, lateralSpan * 0.92);
        double px = centerX + nx * frontOffset + (facing.getAxis() == Direction.Axis.Z ? lateralJitter : 0.0);
        double pz = centerZ + nz * frontOffset + (facing.getAxis() == Direction.Axis.X ? lateralJitter : 0.0);
        double py = box.minY + this.random.nextDouble() * (box.getYsize() + 0.22);

        // 1. Continuous golden dust shimmer rising along the Fish King's silhouette
        this.level().addParticle(ROYAL_GOLD_DUST, px, py, pz, nx * 0.006, 0.022, nz * 0.006);

        // 2. Alternating radiant white-gold star glints around the elevated crown & warm gilded sparks on the flank
        if (this.tickCount % 6 == 0) {
            double crownX = centerX + nx * 0.28 + (facing.getAxis() == Direction.Axis.Z ? (this.random.nextDouble() - 0.5) * 0.45 : 0.0);
            double crownZ = centerZ + nz * 0.28 + (facing.getAxis() == Direction.Axis.X ? (this.random.nextDouble() - 0.5) * 0.45 : 0.0);
            double crownY = box.maxY + 0.08 + this.random.nextDouble() * 0.28;
            this.level().addParticle(ParticleTypes.END_ROD, crownX, crownY, crownZ, 0.0, 0.018, 0.0);
        } else {
            this.level().addParticle(ParticleTypes.WAX_ON, px, py, pz, nx * 0.005, 0.014, nz * 0.005);
        }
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
