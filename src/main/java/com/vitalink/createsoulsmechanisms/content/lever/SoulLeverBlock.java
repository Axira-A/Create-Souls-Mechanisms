package com.vitalink.createsoulsmechanisms.content.lever;

import com.simibubi.create.foundation.block.IBE;
import com.vitalink.createsoulsmechanisms.registry.CSMBlockEntities;
import com.vitalink.createsoulsmechanisms.registry.CSMDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.vitalink.createsoulsmechanisms.mechanism.config.WrenchInteractions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class SoulLeverBlock extends Block implements IBE<SoulLeverBlockEntity>, IWrenchable {
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private final LeverVariant variant;
    public SoulLeverBlock(Properties properties) {
        this(properties,LeverVariant.CLASSIC);
    }
    public SoulLeverBlock(Properties properties, LeverVariant variant) {
        super(properties); this.variant=variant;
        registerDefaultState(defaultBlockState().setValue(POWERED, false).setValue(FACING, Direction.NORTH));
    }
    public LeverVariant variant() { return variant; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(POWERED, FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (WrenchInteractions.hasWrench(player)) return InteractionResult.sidedSuccess(level.isClientSide);
        if (player instanceof ServerPlayer serverPlayer) withBlockEntityDo(level, pos, be -> be.activate(serverPlayer));
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        return WrenchInteractions.tryUse(stack, level, pos, player, hand);
    }
    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) { return WrenchInteractions.onWrenched(context); }
    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) { return WrenchInteractions.onSneakWrenched(context); }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity player, ItemStack stack) {
        super.setPlacedBy(level, pos, state, player, stack);
        if (!level.isClientSide) {
            withBlockEntityDo(level, pos, be -> {
                be.setBindings(stack.getOrDefault(CSMDataComponents.LEVER_BINDINGS.get(), be.bindings()));
                be.onPlacedFromItem();
            });
            SoulLeverBlockItem.clearBindings(stack);
        }
    }
    @Override protected boolean isSignalSource(BlockState state) { return true; }
    @Override protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) { return state.getValue(POWERED) ? 15 : 0; }
    @Override protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction side) { return getSignal(state, level, pos, side); }
    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean moving) {
        if (!level.isClientSide) withBlockEntityDo(level, pos, SoulLeverBlockEntity::requestRedstoneCheck);
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return variant.model().interactionShape(state.getValue(FACING));
    }
    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        float progress=level.getBlockEntity(pos) instanceof SoulLeverBlockEntity lever ? lever.getOpenProgress(0) : 0;
        return variant.model().shape(state.getValue(FACING),progress);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock())) level.updateNeighborsAt(pos, this);
        IBE.onRemove(state, level, pos, next);
    }
    @Override public Class<SoulLeverBlockEntity> getBlockEntityClass() { return SoulLeverBlockEntity.class; }
    @Override public BlockEntityType<? extends SoulLeverBlockEntity> getBlockEntityType() { return CSMBlockEntities.LEVER.get(); }
}
