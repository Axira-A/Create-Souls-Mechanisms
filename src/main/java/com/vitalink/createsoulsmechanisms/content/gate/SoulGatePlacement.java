package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.LinkedHashMap;
import java.util.List;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public final class SoulGatePlacement {
    public static boolean place(ServerLevel level, BlockPos origin, GateOrientation orientation, GateVariant variant, Player player) {
        return place(level, origin, orientation, variant, GateSize.LARGE, player);
    }
    public static boolean place(ServerLevel level, BlockPos origin, GateOrientation orientation, GateVariant variant, GateSize size, Player player) {
        List<BlockPos> occupied = GateLayout.CENTERED.occupied(origin,size,orientation);
        var previous = new LinkedHashMap<BlockPos, BlockState>();
        for (BlockPos pos : occupied) {
            var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            if (chunk==null || level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || (player != null && (!level.mayInteract(player, pos) || !player.mayBuild()))) return false;
            BlockState old = chunk.getBlockState(pos);
            if (!old.canBeReplaced() || old.hasBlockEntity() || !level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(pos), e -> e.isAlive() && !e.isSpectator()).isEmpty()) return false;
            previous.put(pos, old);
        }
        var desired = new LinkedHashMap<BlockPos,BlockState>();
        for (BlockPos pos : occupied) {
            var masterBlock = size == GateSize.LARGE ? CSMBlocks.SOUL_GATE_MASTER.get()
                : variant == GateVariant.CHURCH_WOOD ? CSMBlocks.CHURCH_WOOD_GATE_SMALL.get() : CSMBlocks.PARK_IRON_GATE_SMALL.get();
            var partBlock = size == GateSize.LARGE ? CSMBlocks.SOUL_GATE_PART.get() : CSMBlocks.SOUL_GATE_SMALL_PART.get();
            BlockState state = (pos.equals(origin) ? masterBlock : partBlock).defaultBlockState();
            state=SoulGatePartBlock.withProfile(state,
                GateShapeProfiles.index(variant,GateLayout.CENTERED,size,orientation,pos.subtract(origin)));
            desired.put(pos,state);
        }
        try {
            // Until every write and the master check succeed, occupancy stays empty;
            // reverting a partially installed master therefore cannot tear down a gate.
            if(!GateLayoutMigration.writeAtomically(previous,desired,
                    pos->loadedState(level,pos),
                    (pos,state)->level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)!=null
                        && level.setBlock(pos,state,2|16),
                    ()->{var chunk=level.getChunkSource().getChunkNow(origin.getX()>>4,origin.getZ()>>4);
                        return chunk!=null && chunk.getBlockEntity(origin) instanceof SoulGateBlockEntity;})) return false;
        } catch(RuntimeException failure) {
            CreateSoulsMechanisms.LOGGER.warn("Gate placement transaction failed at {}",origin,failure);
            return false;
        }
        var master=(SoulGateBlockEntity)level.getChunkSource().getChunkNow(origin.getX()>>4,origin.getZ()>>4).getBlockEntity(origin);
        master.setup(variant, size, orientation, occupied, GateLayout.CENTERED);
        for (BlockPos pos : occupied) level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
        return true;
    }
    private static BlockState loadedState(ServerLevel level,BlockPos pos) {
        var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        if(chunk==null) throw new IllegalStateException("Gate placement chunk unloaded at "+pos);
        return chunk.getBlockState(pos);
    }
    private SoulGatePlacement() { throw new AssertionError(); }
}
