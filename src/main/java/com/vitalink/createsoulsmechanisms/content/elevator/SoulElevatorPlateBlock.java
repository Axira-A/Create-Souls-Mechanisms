package com.vitalink.createsoulsmechanisms.content.elevator;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockItem;
import com.vitalink.createsoulsmechanisms.registry.CSMBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.*;

public final class SoulElevatorPlateBlock extends BaseEntityBlock implements IWrenchable {
    public static final MapCodec<SoulElevatorPlateBlock> CODEC = simpleCodec(SoulElevatorPlateBlock::new);
    public static final IntegerProperty PRESS_DEPTH = IntegerProperty.create("press_depth", 0, 3);
    public SoulElevatorPlateBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(PRESS_DEPTH, 0));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(PRESS_DEPTH); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new SoulElevatorPlateBlockEntity(pos, state); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.ENTITYBLOCK_ANIMATED; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        double top = 6.5 - state.getValue(PRESS_DEPTH);
        return Shapes.or(box(3, 0, 0, 13, top, 16), box(0, 0, 3, 16, top, 13), box(1, 0, 1, 15, top, 15));
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, CSMBlockEntities.ELEVATOR_PLATE.get(), (l, p, s, be) -> be.tick());
    }
    public static boolean canOpenConfiguration(Player player) {
        if (!player.isCreative() || !player.isAlive() || player.isSpectator()) return false;
        for (var held : player.getHandSlots())
            if (AllItems.WRENCH.isIn(held) || held.getItem() instanceof SoulLeverBlockItem) return false;
        return true;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!canOpenConfiguration(player) || player.distanceToSqr(Vec3.atCenterOf(pos)) > 64
            || !(level.getBlockEntity(pos) instanceof SoulElevatorPlateBlockEntity plate) || plate.isRemoved() || plate.isAssemblyBusy())
            return InteractionResult.PASS;
        // A client-only RightClickBlock listener opens the screen; common code
        // consumes the interaction without loading any Minecraft client class.
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (context.getPlayer() == null || !context.getPlayer().mayBuild()) return InteractionResult.FAIL;
        if (context.getLevel().getBlockEntity(context.getClickedPos()) instanceof SoulElevatorPlateBlockEntity be)
            return be.requestWrenchAssembly(context.getPlayer()) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        return InteractionResult.PASS;
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level instanceof net.minecraft.server.level.ServerLevel server
            && level.getBlockEntity(pos) instanceof SoulElevatorPlateBlockEntity be && !be.assembling)
            com.vitalink.createsoulsmechanisms.mechanism.binding.BindingService.invalidate(server, be.mechanismId());
        super.onRemove(state, level, pos, next, moved);
    }
}
