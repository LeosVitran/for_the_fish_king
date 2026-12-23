package com.forthefishking.network;

import com.forthefishking.data.FishSpec;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

public record S2CSyncFishSpecsPacket(Map<ResourceLocation, FishSpec> specs) {
    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(specs.size());
        for (Map.Entry<ResourceLocation, FishSpec> entry : specs.entrySet()) {
            buf.writeResourceLocation(entry.getKey());
            entry.getValue().toNetwork(buf);
        }
    }

    public static S2CSyncFishSpecsPacket decode(FriendlyByteBuf buf) {
        int size = buf.readVarInt();
        Map<ResourceLocation, FishSpec> map = new HashMap<>(Math.max(size, 4));
        for (int i = 0; i < size; i++) {
            ResourceLocation id = buf.readResourceLocation();
            FishSpec spec = FishSpec.fromNetwork(buf);
            map.put(id, spec);
        }
        return new S2CSyncFishSpecsPacket(map);
    }
}
