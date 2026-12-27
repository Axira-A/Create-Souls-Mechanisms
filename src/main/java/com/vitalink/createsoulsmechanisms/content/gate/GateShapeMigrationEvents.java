package com.vitalink.createsoulsmechanisms.content.gate;

import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Cold lifecycle reconciliation, including a part chunk loaded after its master. */
@EventBusSubscriber(modid=CreateSoulsMechanisms.MOD_ID)
public final class GateShapeMigrationEvents {
    @SubscribeEvent public static void loaded(ChunkEvent.Load event) {
        if(!(event.getLevel() instanceof ServerLevel level)) return;
        var position=event.getChunk().getPos();
        level.getServer().execute(() -> {
            for(int x=position.x-1;x<=position.x+1;x++) for(int z=position.z-1;z<=position.z+1;z++) {
                var chunk=level.getChunkSource().getChunkNow(x,z);
                if(chunk==null) continue;
                for(var be:java.util.List.copyOf(chunk.getBlockEntities().values()))
                    if(be instanceof SoulGateBlockEntity gate && !gate.isRemoved()) gate.refreshShapeProfiles();
            }
        });
    }
    private GateShapeMigrationEvents() { throw new AssertionError(); }
}
