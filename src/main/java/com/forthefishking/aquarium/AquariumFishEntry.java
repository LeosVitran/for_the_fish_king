package com.forthefishking.aquarium;

import com.forthefishking.core.LiveFishData;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.UUID;

/**
 * Single ornamental live fish entry stored inside {@link AquariumBlockEntity}.
 * Never spawns a server-side {@code WaterAnimal} entity.
 */
public record AquariumFishEntry(
        UUID entryId,
        LiveFishData liveFish,
        long addedGameTime,
        int swimSeed
) {
    public static final Codec<AquariumFishEntry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.STRING_CODEC.fieldOf("entry_id").forGetter(AquariumFishEntry::entryId),
            LiveFishData.CODEC.fieldOf("live_fish").forGetter(AquariumFishEntry::liveFish),
            Codec.LONG.optionalFieldOf("added_game_time", 0L).forGetter(AquariumFishEntry::addedGameTime),
            Codec.INT.optionalFieldOf("swim_seed", 0).forGetter(AquariumFishEntry::swimSeed)
    ).apply(instance, AquariumFishEntry::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, AquariumFishEntry> STREAM_CODEC = StreamCodec.of(
            (buf, entry) -> {
                buf.writeUUID(entry.entryId);
                LiveFishData.STREAM_CODEC.encode(buf, entry.liveFish);
                buf.writeVarLong(entry.addedGameTime);
                buf.writeInt(entry.swimSeed);
            },
            buf -> new AquariumFishEntry(
                    buf.readUUID(),
                    LiveFishData.STREAM_CODEC.decode(buf),
                    buf.readVarLong(),
                    buf.readInt()
            )
    );

    public AquariumFishEntry {
        if (entryId == null) {
            entryId = UUID.randomUUID();
        }
        if (liveFish == null) {
            throw new IllegalArgumentException("AquariumFishEntry requires non-null LiveFishData");
        }
    }

    public int phaseSlot() {
        return swimSeed & 3;
    }

    public static AquariumFishEntry create(LiveFishData liveFish, long gameTime, int existingCount) {
        UUID id = UUID.randomUUID();
        int mixed = (int) (id.getLeastSignificantBits() ^ (id.getMostSignificantBits() >>> 32));
        // Spread initial phaseSlot (low 2 bits) evenly across 0..3 as fish are added
        int seed = (mixed & ~3) | (existingCount & 3);
        return new AquariumFishEntry(id, liveFish, gameTime, seed);
    }
}
