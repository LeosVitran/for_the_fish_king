package com.forthefishking.network;

import com.forthefishking.ForTheFishKing;
import com.forthefishking.data.FishSpec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Syncs datapack-loaded {@link FishSpec} definitions from server to client on login and {@code /reload}.
 */
public record S2CSyncFishSpecsPayload(Map<ResourceLocation, FishSpec> specs) implements CustomPacketPayload {

    public static final Type<S2CSyncFishSpecsPayload> TYPE =
            new Type<>(ForTheFishKing.id("sync_fish_specs"));

    public static final StreamCodec<RegistryFriendlyByteBuf, S2CSyncFishSpecsPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.specs.size());
                for (Map.Entry<ResourceLocation, FishSpec> entry : payload.specs.entrySet()) {
                    buf.writeResourceLocation(entry.getKey());
                    FishSpec.STREAM_CODEC.encode(buf, entry.getValue());
                }
            },
            buf -> {
                int size = buf.readVarInt();
                Map<ResourceLocation, FishSpec> map = new HashMap<>(Math.max(size, 4));
                for (int i = 0; i < size; i++) {
                    ResourceLocation id = buf.readResourceLocation();
                    FishSpec spec = FishSpec.STREAM_CODEC.decode(buf);
                    map.put(id, spec);
                }
                return new S2CSyncFishSpecsPayload(Map.copyOf(map));
            }
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
