package com.forthefishking.aquarium;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.config.ModServerConfig;
import com.forthefishking.core.FishHabitat;
import com.forthefishking.core.FishMeasurementMath;
import com.forthefishking.core.FishVariant;
import com.forthefishking.core.LiveFishData;
import com.forthefishking.core.SpecimenData;
import com.forthefishking.data.FishSpec;
import com.forthefishking.data.FishSpecManager;
import com.forthefishking.data.ModTags;
import com.forthefishking.item.EmptyLiveFishBagItem;
import com.forthefishking.item.FishSpecimenItem;
import com.forthefishking.item.LiveFishBagItem;
import com.forthefishking.menu.AquariumMenu;
import com.forthefishking.network.ModNetworking;
import com.forthefishking.network.S2CAquariumFeedPayload;
import com.forthefishking.registry.ModBlockEntities;
import com.forthefishking.registry.ModItems;
import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MobBucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;

/**
 * Data-driven ornamental aquarium core.
 * Stores all fish purely as lightweight {@link AquariumFishEntry} records — NEVER spawns server-side
 * {@code WaterAnimal} entities, avoiding all AI conflicts and TPS overhead.
 */
public class AquariumBlockEntity extends BlockEntity {
    private static final String TAG_FISH_LIST = "FishList";
    private static final String TAG_VALID = "Valid";
    private static final String TAG_FAILURE = "Failure";
    private static final String TAG_HABITAT = "Habitat";
    private static final String TAG_MIN_INTERIOR = "MinInterior";
    private static final String TAG_MAX_INTERIOR = "MaxInterior";
    private static final String TAG_MIN_SHELL = "MinShell";
    private static final String TAG_MAX_SHELL = "MaxShell";
    private static final String TAG_VOLUME = "Volume";
    private static final String TAG_DECOR = "DecorScore";
    private static final String TAG_PROBLEM_POS = "ProblemPos";
    private static final String TAG_LAST_FEED_TIME = "LastFeedTime";
    private static final String TAG_LAST_FEED_X = "LastFeedX";
    private static final String TAG_LAST_FEED_Y = "LastFeedY";
    private static final String TAG_LAST_FEED_Z = "LastFeedZ";

    private static final Codec<List<AquariumFishEntry>> FISH_LIST_CODEC = AquariumFishEntry.CODEC.listOf();
    private static final Random RANDOM = new Random();
    private static final int REVALIDATE_INTERVAL_TICKS = 40;
    private static final int FEED_COOLDOWN_TICKS = 20;

    private final List<AquariumFishEntry> fishList = new ArrayList<>();
    private AquariumGeometry.Result geometry;
    private long lastFeedGameTime = -1000L;
    private Vec3 lastFeedPos = Vec3.ZERO;
    private long lastScan = Long.MIN_VALUE;
    private boolean geometryDirty = true;
    private final List<AquariumFishEntry> roster = Collections.unmodifiableList(fishList);
    private List<AquariumFishEntry> swimming = List.of();
    private boolean residentsDirty = true;
    private int previousCapacity = -1;
    private Map<ResourceLocation, FishSpec> previousSpecs;

    public AquariumBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AQUARIUM_CONTROLLER.get(), pos, state);
        this.geometry = AquariumGeometry.Result.invalid(AquariumGeometry.ValidationFailure.NO_FLUID_FOUND, pos, pos);
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox() {
        return geometry != null && geometry.valid() ? geometry.shellAabb().inflate(1.0)
                : new net.minecraft.world.phys.AABB(worldPosition).inflate(1.0);
    }

    public AquariumGeometry.Result getGeometry() {
        return geometry;
    }

    public List<AquariumFishEntry> getFishList() {
        return roster;
    }

    /** Incompatible residents remain in the roster, including after a tank rebuild. */
    public List<AquariumFishEntry> getSwimmingFish() {
        Map<ResourceLocation, FishSpec> specs = FishSpecManager.INSTANCE.getAllSpecs();
        int capacity = getMaxFishCapacity();
        if (residentsDirty || previousCapacity != capacity || previousSpecs != specs) {
            swimming = fishList.stream()
                    .filter(entry -> LiveFishBagItem.resolveHabitat(entry.liveFish()) == geometry.habitat())
                    .filter(entry -> geometry.canFitBlocks(LiveFishBagItem.displayLength(entry.liveFish())))
                    .limit(capacity).toList();
            previousCapacity = capacity;
            previousSpecs = specs;
            residentsDirty = false;
        }
        return swimming;
    }

    public int getFishCount() {
        return fishList.size();
    }

    public int getMaxFishCapacity() {
        int configCap = 24;
        try {
            configCap = ModServerConfig.MAX_FISH_PER_AQUARIUM.get();
        } catch (IllegalStateException ignored) {
            // Early client load fallback
        }
        return geometry.maxFishCapacity(configCap);
    }

    public long getLastFeedGameTime() {
        return lastFeedGameTime;
    }

    public Vec3 getLastFeedPos() {
        return lastFeedPos;
    }

    public void applyClientFeedEvent(Vec3 feedPos, long feedGameTime) {
        this.lastFeedPos = feedPos;
        this.lastFeedGameTime = feedGameTime;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, AquariumBlockEntity be) {
        if (be.geometryDirty || Math.floorMod(level.getGameTime() + pos.hashCode(), REVALIDATE_INTERVAL_TICKS) == 0) {
            be.revalidateGeometry();
        }
    }

    public void markGeometryDirty() {
        geometryDirty = true;
    }

    public void revalidateGeometry() {
        if (level == null || level.isClientSide() || lastScan == level.getGameTime()) return;
        lastScan = level.getGameTime();
        geometryDirty = false;
        int maxSide = ModServerConfig.MAX_AQUARIUM_SIDE.get();
        int maxVolume = ModServerConfig.MAX_AQUARIUM_VOLUME.get();
        AquariumGeometry.Result detected = AquariumGeometry.detect(this.level, this.worldPosition, maxSide, maxVolume);
        boolean changed = !detected.equals(this.geometry);
        if (changed) {
            this.geometry = detected;
            residentsDirty = true;
            syncSpatialRegistration();
            setChanged();
            syncToClients();
        }
    }

    private void syncSpatialRegistration() {
        if (this.level == null) {
            return;
        }
        if (this.geometry.valid()) {
            AquariumInteractionHandler.registerAquarium(this.level, this.worldPosition, this.geometry);
        } else {
            AquariumInteractionHandler.unregisterAquarium(this.level, this.worldPosition);
        }
    }

    public boolean handleServerInteraction(
            ServerPlayer player,
            InteractionHand hand,
            BlockPos clickedPos,
            @Nullable UUID aimedEntryId
    ) {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return false;
        }

        // Reuse the scan if another interaction already refreshed this tick.
        revalidateGeometry();
        if (!AquariumInteractionHandler.canAccess(player, this, clickedPos)) return false;

        ItemStack held = player.getItemInHand(hand);

        // 1. Sneak + empty hand -> Open Aquarium Management Screen
        if (player.isShiftKeyDown() && held.isEmpty()) {
            openManagementMenu(player, clickedPos);
            return true;
        }

        // 2. Live Fish Bag -> Release live fish into aquarium
        if (held.getItem() instanceof LiveFishBagItem) {
            Optional<LiveFishData> liveOpt = LiveFishBagItem.getLiveFishData(held);
            if (liveOpt.isEmpty()) {
                player.displayClientMessage(Component.translatable("aquarium.forthefishking.msg.empty_bag_data")
                        .withStyle(ChatFormatting.RED), true);
                return true;
            }
            if (tryInsertLiveFish(player, liveOpt.get())) {
                if (!player.getAbilities().instabuild) {
                    held.shrink(1);
                    ItemStack emptyBag = new ItemStack(ModItems.EMPTY_LIVE_FISH_BAG.get());
                    if (!player.getInventory().add(emptyBag)) {
                        player.drop(emptyBag, false);
                    }
                }
                playSplashSound(serverLevel, clickedPos, geometry.habitat());
            }
            return true;
        }

        // 3. Any Vanilla or Third-Party MobBucketItem -> Roll species stats & insert directly, refunding empty bucket
        if (held.getItem() instanceof MobBucketItem) {
            return tryInsertFromMobBucket(player, hand, held, clickedPos);
        }

        // 4. Empty Live Fish Bag -> Scoop the crosshair-aimed fish (or fallback to last fish)
        if (held.getItem() instanceof EmptyLiveFishBagItem) {
            return tryExtractFish(player, aimedEntryId);
        }

        // 5. Fish Food -> Ornamental feeding attraction (no stat mutation in v1.1)
        if (ModTags.isAquariumFishFood(held)) {
            return tryFeed(player, clickedPos, held);
        }

        // 6. Direct right-click on controller with empty hand -> show quick status or open screen
        if (clickedPos.equals(this.worldPosition) && held.isEmpty()) {
            openManagementMenu(player, clickedPos);
            return true;
        }

        return false;
    }

    public boolean tryInsertLiveFish(ServerPlayer player, LiveFishData liveData) {
        if (geometryDirty) return false;
        if (!geometry.valid()) {
            sendInvalidGeometryMessage(player);
            return false;
        }

        SpecimenData specimen = liveData.specimen();
        FishHabitat requiredHabitat = LiveFishBagItem.resolveHabitat(liveData);
        if (requiredHabitat != geometry.habitat()) {
            String key = requiredHabitat == FishHabitat.LAVA
                    ? "aquarium.forthefishking.msg.requires_lava"
                    : "aquarium.forthefishking.msg.requires_water";
            player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.RED), true);
            return false;
        }

        int maxCap = getMaxFishCapacity();
        if (fishList.size() >= maxCap) {
            player.displayClientMessage(Component.translatable("aquarium.forthefishking.msg.full",
                    fishList.size(), maxCap).withStyle(ChatFormatting.YELLOW), true);
            return false;
        }

        float fishBlocks = LiveFishBagItem.displayLength(liveData);
        if (!geometry.canFitBlocks(fishBlocks)) {
            int reqTurn = (int) Math.ceil(AquariumGeometry.requiredTurningSpan(fishBlocks));
            int reqHoriz = (int) Math.ceil(AquariumGeometry.requiredHorizontalSpan(fishBlocks));
            int reqHeight = (int) Math.ceil(AquariumGeometry.requiredHeight(fishBlocks));
            player.displayClientMessage(Component.translatable(
                    "aquarium.forthefishking.msg.too_small",
                    specimen.formattedLength(), reqHoriz, reqTurn, reqHeight
            ).withStyle(ChatFormatting.RED), true);
            return false;
        }

        long now = this.level != null ? this.level.getGameTime() : 0L;
        AquariumFishEntry entry = AquariumFishEntry.create(liveData, now, fishList.size());
        fishList.add(entry);
        residentsDirty = true;
        setChanged();
        syncToClients();

        Component fishName = FishSpecimenItem.resolveFishDisplayName(specimen.sourceItem());
        player.displayClientMessage(Component.translatable(
                "aquarium.forthefishking.msg.added",
                fishName, specimen.formattedLength(), fishList.size(), maxCap
        ).withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    private boolean tryInsertFromMobBucket(
            ServerPlayer player,
            InteractionHand hand,
            ItemStack bucketStack,
            BlockPos clickedPos
    ) {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return false;
        }
        Optional<ResourceLocation> fishIdOpt = MobBucketFishResolver.resolveFishItemId(bucketStack);
        if (fishIdOpt.isEmpty()) {
            player.displayClientMessage(Component.translatable("aquarium.forthefishking.msg.unsupported_bucket")
                    .withStyle(ChatFormatting.YELLOW), true);
            return true;
        }

        ResourceLocation fishItemId = fishIdOpt.get();
        // A bag stores a specimen, not arbitrary mob NBT. Require deliberate conversion for custom data.
        if (!player.isShiftKeyDown() && (bucketStack.hasTag()
                || !fishItemId.getNamespace().equals("minecraft"))) {
            player.displayClientMessage(Component.translatable("aquarium.forthefishking.msg.confirm_bucket")
                    .withStyle(ChatFormatting.YELLOW), true);
            return true;
        }
        FishSpec spec = FishSpecManager.INSTANCE.resolve(fishItemId);
        double luck = Math.max(0.0, player.getLuck());
        FishMeasurementMath.Measurement measurement = FishMeasurementMath.roll(spec, RANDOM, luck);
        FishVariant variant = FishVariant.roll(RANDOM, luck);
        float adjustedWeight = Math.max(0.1f, Math.round(measurement.weightGrams() * variant.weightMultiplier() * 10.0f) / 10.0f);
        long gameDay = Math.max(1L, (serverLevel.getDayTime() / 24000L) + 1L);
        ResourceLocation biomeId = resolveBiomeId(serverLevel, player.blockPosition());

        SpecimenData specimen = new SpecimenData(
                fishItemId,
                measurement.lengthCm(),
                adjustedWeight,
                measurement.tier(),
                player.getScoreboardName(),
                gameDay,
                biomeId,
                false,
                variant
        );

        if (tryInsertLiveFish(player, LiveFishData.wild(specimen))) {
            if (!player.getAbilities().instabuild) {
                if (bucketStack.getCount() == 1) {
                    player.setItemInHand(hand, new ItemStack(Items.BUCKET));
                } else {
                    bucketStack.shrink(1);
                    ItemStack emptyBucket = new ItemStack(Items.BUCKET);
                    if (!player.getInventory().add(emptyBucket)) {
                        player.drop(emptyBucket, false);
                    }
                }
            }
            playSplashSound(serverLevel, clickedPos, geometry.habitat());
        }
        return true;
    }

    static int extractionIndex(List<AquariumFishEntry> entries, @Nullable UUID target) {
        if (target == null) return entries.size() - 1;
        for (int i = 0; i < entries.size(); i++) {
            if (target.equals(entries.get(i).entryId())) return i;
        }
        return -1;
    }

    public boolean tryExtractFish(ServerPlayer player, @Nullable UUID preferredEntryId) {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (fishList.isEmpty()) {
            player.displayClientMessage(Component.translatable("aquarium.forthefishking.msg.empty")
                    .withStyle(ChatFormatting.GRAY), true);
            return true;
        }

        int targetIndex = extractionIndex(fishList, preferredEntryId);
        if (targetIndex < 0) {
            player.displayClientMessage(Component.translatable("aquarium.forthefishking.msg.stale"), true);
            syncToClients();
            return true;
        }

        if (!consumeEmptyLiveBag(player)) {
            player.displayClientMessage(Component.translatable("aquarium.forthefishking.msg.need_empty_bag")
                    .withStyle(ChatFormatting.YELLOW), true);
            return true;
        }

        AquariumFishEntry removed = fishList.remove(targetIndex);
        residentsDirty = true;
        setChanged();
        syncToClients();

        ItemStack bag = LiveFishBagItem.createStack(removed.liveFish());
        if (!player.getInventory().add(bag)) {
            player.drop(bag, false);
        }

        serverLevel.playSound(null, this.worldPosition, SoundEvents.BUCKET_FILL_FISH, SoundSource.BLOCKS, 0.85f, 1.05f);
        Component fishName = FishSpecimenItem.resolveFishDisplayName(removed.liveFish().specimen().sourceItem());
        player.displayClientMessage(Component.translatable(
                "aquarium.forthefishking.msg.extracted",
                fishName, removed.liveFish().specimen().formattedLength()
        ).withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    private boolean tryFeed(ServerPlayer player, BlockPos clickedPos, ItemStack foodStack) {
        if (!(this.level instanceof ServerLevel serverLevel)) {
            return false;
        }
        if (!geometry.valid()) {
            sendInvalidGeometryMessage(player);
            return true;
        }
        if (getSwimmingFish().isEmpty()) {
            player.displayClientMessage(Component.translatable("aquarium.forthefishking.msg.empty")
                    .withStyle(ChatFormatting.GRAY), true);
            return true;
        }

        long now = serverLevel.getGameTime();
        if (now - lastFeedGameTime < FEED_COOLDOWN_TICKS) {
            return true;
        }

        if (!player.getAbilities().instabuild) {
            foodStack.shrink(1);
        }

        BlockPos minI = geometry.minInterior();
        BlockPos maxI = geometry.maxInterior();
        double fx = Mth.clamp(clickedPos.getX() + 0.5, minI.getX() + 0.25, maxI.getX() + 0.75);
        double fz = Mth.clamp(clickedPos.getZ() + 0.5, minI.getZ() + 0.25, maxI.getZ() + 0.75);
        double fy = maxI.getY() + 0.78;

        this.lastFeedGameTime = now;
        this.lastFeedPos = new Vec3(fx, fy, fz);
        setChanged();

        boolean isLava = geometry.habitat() == FishHabitat.LAVA;
        serverLevel.playSound(null, fx, fy, fz,
                isLava ? SoundEvents.LAVA_POP : SoundEvents.FISH_SWIM,
                SoundSource.BLOCKS, 0.8f, 1.15f);

        ModNetworking.CHANNEL.send(net.minecraftforge.network.PacketDistributor.TRACKING_CHUNK.with(
                        () -> serverLevel.getChunkAt(worldPosition)),
                new S2CAquariumFeedPayload(this.worldPosition, fx, fy, fz, now, isLava)
        );

        player.displayClientMessage(Component.translatable("aquarium.forthefishking.msg.fed")
                .withStyle(ChatFormatting.AQUA), true);
        return true;
    }

    private void sendInvalidGeometryMessage(ServerPlayer player) {
        if (geometry.problemPos() != null && (geometry.failure() == AquariumGeometry.ValidationFailure.UNSEALED_WALL
                || geometry.failure() == AquariumGeometry.ValidationFailure.UNSEALED_FLOOR
                || geometry.failure() == AquariumGeometry.ValidationFailure.NOT_RECTANGULAR)) {
            BlockPos p = geometry.problemPos();
            player.displayClientMessage(Component.translatable(
                    geometry.failure().translationKey(),
                    p.getX(), p.getY(), p.getZ()
            ).withStyle(ChatFormatting.RED), true);
        } else {
            player.displayClientMessage(Component.translatable(geometry.failure().translationKey())
                    .withStyle(ChatFormatting.RED), true);
        }
    }

    private static boolean consumeEmptyLiveBag(ServerPlayer player) {
        if (player.getAbilities().instabuild) {
            return true;
        }
        ItemStack main = player.getMainHandItem();
        if (main.is(ModItems.EMPTY_LIVE_FISH_BAG.get())) {
            main.shrink(1);
            return true;
        }
        ItemStack off = player.getOffhandItem();
        if (off.is(ModItems.EMPTY_LIVE_FISH_BAG.get())) {
            off.shrink(1);
            return true;
        }
        Inventory inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && stack.is(ModItems.EMPTY_LIVE_FISH_BAG.get())) {
                stack.shrink(1);
                return true;
            }
        }
        return false;
    }

    private static void playSplashSound(ServerLevel level, BlockPos pos, FishHabitat habitat) {
        level.playSound(null, pos,
                habitat == FishHabitat.LAVA ? SoundEvents.BUCKET_EMPTY_LAVA : SoundEvents.BUCKET_EMPTY_FISH,
                SoundSource.BLOCKS, 0.85f, 1.05f);
    }

    private static ResourceLocation resolveBiomeId(ServerLevel level, BlockPos pos) {
        Biome biome = level.getBiome(pos).value();
        ResourceLocation key = level.registryAccess().registryOrThrow(Registries.BIOME).getKey(biome);
        return key != null ? key : new ResourceLocation("plains");
    }

    /**
     * Safely drops every stored fish as a {@link LiveFishBagItem} when the controller block is broken.
     */
    public void dropAllFishAsBags(Level level, BlockPos dropPos) {
        if (fishList.isEmpty()) {
            return;
        }
        List<AquariumFishEntry> copy = List.copyOf(fishList);
        fishList.clear();
        residentsDirty = true;
        setChanged();
        for (AquariumFishEntry entry : copy) {
            ItemStack bag = LiveFishBagItem.createStack(entry.liveFish());
            Containers.dropItemStack(level, dropPos.getX() + 0.5, dropPos.getY() + 0.5, dropPos.getZ() + 0.5, bag);
        }
    }

    private void syncToClients() {
        if (this.level != null && !this.level.isClientSide()) {
            BlockState state = getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);

        FISH_LIST_CODEC.encodeStart(NbtOps.INSTANCE, fishList)
                .resultOrPartial(err -> ForTheFishKing.LOGGER.error("Failed to save aquarium fish list at {}: {}", worldPosition, err))
                .ifPresent(encoded -> tag.put(TAG_FISH_LIST, encoded));

        tag.putBoolean(TAG_VALID, geometry.valid());
        tag.putString(TAG_FAILURE, geometry.failure().name());
        tag.putString(TAG_HABITAT, geometry.habitat().getSerializedName());
        tag.putLong(TAG_MIN_INTERIOR, geometry.minInterior().asLong());
        tag.putLong(TAG_MAX_INTERIOR, geometry.maxInterior().asLong());
        tag.putLong(TAG_MIN_SHELL, geometry.minShell().asLong());
        tag.putLong(TAG_MAX_SHELL, geometry.maxShell().asLong());
        tag.putInt(TAG_VOLUME, geometry.interiorVolume());
        tag.putInt(TAG_DECOR, geometry.decorScore());
        if (geometry.problemPos() != null) {
            tag.putLong(TAG_PROBLEM_POS, geometry.problemPos().asLong());
        }
        tag.putLong(TAG_LAST_FEED_TIME, lastFeedGameTime);
        tag.putDouble(TAG_LAST_FEED_X, lastFeedPos.x);
        tag.putDouble(TAG_LAST_FEED_Y, lastFeedPos.y);
        tag.putDouble(TAG_LAST_FEED_Z, lastFeedPos.z);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);

        fishList.clear();
        residentsDirty = true;
        if (tag.contains(TAG_FISH_LIST)) {
            FISH_LIST_CODEC.parse(NbtOps.INSTANCE, tag.get(TAG_FISH_LIST))
                    .resultOrPartial(err -> ForTheFishKing.LOGGER.error("Failed to load aquarium fish list at {}: {}", worldPosition, err))
                    .ifPresent(fishList::addAll);
        }

        boolean valid = tag.getBoolean(TAG_VALID);
        AquariumGeometry.ValidationFailure failure = AquariumGeometry.ValidationFailure.NO_FLUID_FOUND;
        if (tag.contains(TAG_FAILURE)) {
            try {
                failure = AquariumGeometry.ValidationFailure.valueOf(tag.getString(TAG_FAILURE));
            } catch (IllegalArgumentException ignored) {
                failure = AquariumGeometry.ValidationFailure.NO_FLUID_FOUND;
            }
        }
        FishHabitat habitat = FishHabitat.byName(tag.getString(TAG_HABITAT));
        BlockPos minInt = tag.contains(TAG_MIN_INTERIOR) ? BlockPos.of(tag.getLong(TAG_MIN_INTERIOR)) : this.worldPosition;
        BlockPos maxInt = tag.contains(TAG_MAX_INTERIOR) ? BlockPos.of(tag.getLong(TAG_MAX_INTERIOR)) : this.worldPosition;
        BlockPos minSh = tag.contains(TAG_MIN_SHELL) ? BlockPos.of(tag.getLong(TAG_MIN_SHELL)) : this.worldPosition;
        BlockPos maxSh = tag.contains(TAG_MAX_SHELL) ? BlockPos.of(tag.getLong(TAG_MAX_SHELL)) : this.worldPosition;
        int vol = tag.getInt(TAG_VOLUME);
        int decor = tag.getInt(TAG_DECOR);
        BlockPos prob = tag.contains(TAG_PROBLEM_POS) ? BlockPos.of(tag.getLong(TAG_PROBLEM_POS)) : null;

        this.geometry = new AquariumGeometry.Result(
                valid, failure, minInt, maxInt, minSh, maxSh, habitat, vol, decor, prob
        );

        this.lastFeedGameTime = tag.contains(TAG_LAST_FEED_TIME) ? tag.getLong(TAG_LAST_FEED_TIME) : -1000L;
        this.lastFeedPos = new Vec3(
                tag.getDouble(TAG_LAST_FEED_X),
                tag.getDouble(TAG_LAST_FEED_Y),
                tag.getDouble(TAG_LAST_FEED_Z)
        );

        syncSpatialRegistration();
    }

    @Override
    public CompoundTag getUpdateTag() {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag);
        return tag;
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        syncSpatialRegistration();
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (this.level != null) {
            AquariumInteractionHandler.unregisterAquarium(this.level, this.worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (this.level != null) {
            AquariumInteractionHandler.unregisterAquarium(this.level, this.worldPosition);
        }
    }

    private void openManagementMenu(ServerPlayer player, BlockPos anchor) {
        net.minecraftforge.network.NetworkHooks.openScreen(player, new SimpleMenuProvider(
                (id, inv, owner) -> new AquariumMenu(id, inv, worldPosition, anchor),
                Component.translatable("block.forthefishking.aquarium_controller")), buf -> {
            buf.writeBlockPos(worldPosition);
            buf.writeBlockPos(anchor);
        });
    }
}
