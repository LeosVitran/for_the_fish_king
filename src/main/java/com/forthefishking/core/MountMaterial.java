package com.forthefishking.core;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

import java.util.function.IntFunction;

/**
 * 8-tier material ladder for 3D wall specimen mounts:
 * 5 woods (Oak, Spruce, Dark Oak, Cherry, Mangrove), 2 stone/metal (Polished Blackstone, Oxidized Copper),
 * and the prestige Gilded Fish King Throne plaque.
 */
public enum MountMaterial implements StringRepresentable {
    OAK("oak", "forthefishking:specimen/oak_mount", "oak_specimen_mount", false),
    SPRUCE("spruce", "forthefishking:specimen/spruce_mount", "spruce_specimen_mount", false),
    DARK_OAK("dark_oak", "forthefishking:specimen/dark_oak_mount", "dark_oak_specimen_mount", false),
    CHERRY("cherry", "forthefishking:specimen/cherry_mount", "cherry_specimen_mount", false),
    MANGROVE("mangrove", "forthefishking:specimen/mangrove_mount", "mangrove_specimen_mount", false),
    BLACKSTONE("blackstone", "forthefishking:specimen/blackstone_mount", "blackstone_specimen_mount", false),
    OXIDIZED_COPPER("oxidized_copper", "forthefishking:specimen/oxidized_copper_mount", "oxidized_copper_specimen_mount", false),
    GILDED_KING("gilded_king", "forthefishking:specimen/gilded_king_mount", "gilded_king_specimen_mount", true);

    public static final Codec<MountMaterial> CODEC = StringRepresentable.fromEnum(MountMaterial::values);
    private static final IntFunction<MountMaterial> BY_ID =
            ByIdMap.continuous(MountMaterial::ordinal, values(), ByIdMap.OutOfBoundsStrategy.CLAMP);
    public static final StreamCodec<ByteBuf, MountMaterial> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, MountMaterial::ordinal);

    private final String serializedName;
    private final String modelPath;
    private final ResourceLocation modelLocation;
    private final String itemId;
    private final boolean prestigious;

    MountMaterial(String serializedName, String modelPath, String itemId, boolean prestigious) {
        this.serializedName = serializedName;
        this.modelPath = modelPath;
        this.modelLocation = ResourceLocation.parse(modelPath);
        this.itemId = itemId;
        this.prestigious = prestigious;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public String modelPath() {
        return modelPath;
    }

    public ResourceLocation modelLocation() {
        return modelLocation;
    }

    public String itemId() {
        return itemId;
    }

    public boolean isPrestigious() {
        return prestigious;
    }

    public static MountMaterial byName(String name) {
        for (MountMaterial mat : values()) {
            if (mat.serializedName.equals(name)) {
                return mat;
            }
        }
        return OAK;
    }
}
