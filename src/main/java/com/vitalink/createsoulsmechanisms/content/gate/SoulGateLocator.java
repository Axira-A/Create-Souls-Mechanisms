package com.vitalink.createsoulsmechanisms.content.gate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class SoulGateLocator {
    public static @Nullable SoulGateBlockEntity find(BlockGetter world, BlockPos part) {
        var direct=loadedGate(world,part);
        if(direct!=null) return direct;
        BlockState state;
        if(world instanceof ServerLevel server) {
            var chunk=server.getChunkSource().getChunkNow(part.getX()>>4,part.getZ()>>4);
            if(chunk==null) return null;
            state=chunk.getBlockState(part);
        } else {
            if(world instanceof Level level && !level.hasChunkAt(part)) return null;
            state=world.getBlockState(part);
        }
        if (!(state.getBlock() instanceof SoulGatePartBlock)) return null;
        var profile=GateShapeProfiles.address(SoulGatePartBlock.profile(state));
        if(profile!=null) return profiledOwner(world,part,profile);
        return findNearby(world, part);
    }
    public static @Nullable SoulGateBlockEntity findRemoved(BlockGetter world,BlockPos part,BlockState previous) {
        var profile=GateShapeProfiles.address(SoulGatePartBlock.profile(previous));
        return profile==null ? findNearby(world,part) : profiledOwner(world,part,profile);
    }
    private static @Nullable SoulGateBlockEntity profiledOwner(BlockGetter world,BlockPos part,GateShapeProfiles.Address profile) {
        BlockPos master=part.subtract(profile.offset());
        var gate=loadedGate(world,master);
        return gate!=null && gate.variant()==profile.variant() && gate.layout()==profile.layout()
            && gate.size()==profile.size() && gate.orientation()==profile.orientation() && gate.occupies(part) ? gate : null;
    }
    public static @Nullable SoulGateBlockEntity findNearby(BlockGetter world, BlockPos part) {
        for (BlockPos candidate : BlockPos.betweenClosed(part.offset(-5, -7, -5), part.offset(5, 0, 5))) {
            var gate=loadedGate(world,candidate);
            if (gate!=null && gate.occupies(part)) return gate;
        }
        return null;
    }
    private static @Nullable SoulGateBlockEntity loadedGate(BlockGetter world,BlockPos pos) {
        if(world instanceof ServerLevel server) {
            var chunk=server.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            return chunk!=null && chunk.getBlockEntity(pos) instanceof SoulGateBlockEntity gate ? gate : null;
        }
        if(world instanceof Level level && !level.hasChunkAt(pos)) return null;
        return world.getBlockEntity(pos) instanceof SoulGateBlockEntity gate ? gate : null;
    }
    private SoulGateLocator() { throw new AssertionError(); }
}
