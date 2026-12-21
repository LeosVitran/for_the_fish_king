package com.forthefishking.core;

import com.mojang.serialization.Codec;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.ByIdMap;
import net.minecraft.util.StringRepresentable;

import java.util.function.IntFunction;

/**
 * Material tiers for 3D wall specimen mounts.
 * Phase 1 ships OAK; additional wood, stone, copper, and gilded tiers expand cleanly here in Phase 3.
 */
public enum MountMaterial implements StringRepresentable {
    OAK("oak", "forthefishking:specimen/oak_mount");

    public static final Codec<MountMaterial> CODEC = StringRepresentable.fromEnum(MountMaterial::values);
    private static final IntFunction<MountMaterial> BY_ID =
            ByIdMap.continuous(MountMaterial::ordinal, values(), ByIdMap.OutOfBoundsStrategy.CLAMP);
    public static final StreamCodec<ByteBuf, MountMaterial> STREAM_CODEC =
            ByteBufCodecs.idMapper(BY_ID, MountMaterial::ordinal);

    private final String serializedName;
    private final String modelPath;

    MountMaterial(String serializedName, String modelPath) {
        this.serializedName = serializedName;
        this.modelPath = modelPath;
    }

    @Override
    public String getSerializedName() {
        return serializedName;
    }

    public String modelPath() {
        return modelPath;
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
