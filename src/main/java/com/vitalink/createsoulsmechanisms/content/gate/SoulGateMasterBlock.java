package com.vitalink.createsoulsmechanisms.content.gate;

import com.simibubi.create.foundation.block.IBE;
import com.vitalink.createsoulsmechanisms.registry.CSMBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

public class SoulGateMasterBlock extends SoulGatePartBlock implements IBE<SoulGateBlockEntity> {
    public static final SparseProfileProperty MASTER_PROFILE = new SparseProfileProperty("profile",masterSlots());
    private static java.util.Collection<Integer> masterSlots() {
        var slots=new java.util.TreeSet<Integer>();slots.add(0);
        for(int id=1;id<=GateShapeProfiles.MAX_PROFILE;id++)
            if(GateShapeProfiles.address(id).offset().equals(BlockPos.ZERO)) slots.add((id-1)%PROFILE_SLOTS+1);
        return slots;
    }
    private final GateVariant defaultVariant;
    private final GateSize defaultSize;
    public SoulGateMasterBlock(Properties properties) { this(properties, GateVariant.CHURCH_WOOD, GateSize.LARGE); }
    public SoulGateMasterBlock(Properties properties, GateVariant defaultVariant, GateSize defaultSize) {
        super(properties); this.defaultVariant = defaultVariant; this.defaultSize = defaultSize;
    }
    public GateVariant defaultVariant() { return defaultVariant; }
    public GateSize defaultSize() { return defaultSize; }
    @Override protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block,BlockState> builder) {
        builder.add(OPEN,MASTER_PROFILE,PROFILE_BANK);
    }
    @Override public Class<SoulGateBlockEntity> getBlockEntityClass() { return SoulGateBlockEntity.class; }
    @Override public BlockEntityType<? extends SoulGateBlockEntity> getBlockEntityType() { return CSMBlockEntities.GATE.get(); }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        super.onRemove(state, level, pos, next, moving);
        IBE.onRemove(state, level, pos, next);
    }
}
