package com.forthefishking.client;

import com.forthefishking.ForTheFishKing;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;

@Mod(value = ForTheFishKing.MOD_ID, dist = Dist.CLIENT)
public class ForTheFishKingClient {

    public ForTheFishKingClient(IEventBus modEventBus, ModContainer modContainer) {
        ForTheFishKing.LOGGER.info("Initializing For the Fish King! client module");
    }
}
