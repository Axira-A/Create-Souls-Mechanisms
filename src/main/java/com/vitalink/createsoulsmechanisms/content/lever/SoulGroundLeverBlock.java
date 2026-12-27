package com.vitalink.createsoulsmechanisms.content.lever;

import com.simibubi.create.foundation.block.IHaveBigOutline;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Create's public oversized-outline picker preserves vanilla mining for the base's 0.11-block overhang. */
public final class SoulGroundLeverBlock extends SoulLeverBlock implements IHaveBigOutline {
    public SoulGroundLeverBlock(Properties properties) { super(properties, LeverVariant.GROUND); }

    @Override public VoxelShape getInteractionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return variant().model().interactionShape(state.getValue(FACING));
    }
}
