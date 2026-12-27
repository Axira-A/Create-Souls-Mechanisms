package com.vitalink.createsoulsmechanisms.content.gate;

import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockItem;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.vitalink.createsoulsmechanisms.mechanism.config.WrenchInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public class SoulGatePartBlock extends Block implements IWrenchable {
    public static final BooleanProperty OPEN = BooleanProperty.create("open");
    // Keep the old serialized slot domain intact. A single 0..1600 property makes
    // Minecraft build quadratic state-neighbour tables during block registration.
    public static final int PROFILE_SLOTS = 416;
    public static final IntegerProperty PROFILE = IntegerProperty.create("profile",0,PROFILE_SLOTS);
    public static final IntegerProperty PROFILE_BANK = IntegerProperty.create("profile_bank",0,(GateShapeProfiles.MAX_PROFILE-1)/PROFILE_SLOTS);
    public SoulGatePartBlock(Properties properties) {
        super(properties);
        GateShapeProfiles.prewarm();
        registerDefaultState(withProfile(defaultBlockState().setValue(OPEN,false),0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(OPEN,PROFILE,PROFILE_BANK); }
    public static int profile(BlockState state) {
        int slot=state.getValue(profileProperty(state));
        if(slot==0) return 0;
        int profile=state.getValue(PROFILE_BANK)*PROFILE_SLOTS+slot;
        if(profile>GateShapeProfiles.MAX_PROFILE) return 0;
        return state.getBlock() instanceof SoulGateMasterBlock&&!GateShapeProfiles.address(profile).offset().equals(BlockPos.ZERO)?0:profile;
    }
    public static BlockState withProfile(BlockState state,int profile) {
        if(profile<0||profile>GateShapeProfiles.MAX_PROFILE) throw new IllegalArgumentException("Invalid gate profile: "+profile);
        var property=profileProperty(state);
        if(profile==0) return state.setValue(property,0).setValue(PROFILE_BANK,0);
        if(state.getBlock() instanceof SoulGateMasterBlock&&!GateShapeProfiles.address(profile).offset().equals(BlockPos.ZERO))
            throw new IllegalArgumentException("A gate Master must own the origin profile");
        return state.setValue(property,(profile-1)%PROFILE_SLOTS+1).setValue(PROFILE_BANK,(profile-1)/PROFILE_SLOTS);
    }
    public static net.minecraft.world.level.block.state.properties.Property<Integer> profileProperty(BlockState state) {
        return state.getBlock() instanceof SoulGateMasterBlock?SoulGateMasterBlock.MASTER_PROFILE:PROFILE;
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.INVISIBLE; }
    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        int profile=profile(state);
        if(profile==0) return state.getValue(OPEN) ? Shapes.empty() : Shapes.block();
        var shapes=GateShapeProfiles.shapes(profile);
        return state.getValue(OPEN) ? shapes.frame() : shapes.closed();
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if(profile(state)==0) return Shapes.block();
        return getCollisionShape(state,level,pos,context);
    }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof SoulLeverBlockItem) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return WrenchInteractions.tryUse(stack, level, pos, player, hand);
    }
    @Override public InteractionResult onWrenched(BlockState state, UseOnContext context) { return WrenchInteractions.onWrenched(context); }
    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) { return WrenchInteractions.onSneakWrenched(context); }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (WrenchInteractions.hasWrench(player)) return InteractionResult.sidedSuccess(level.isClientSide);
        var gate = SoulGateLocator.find(level, pos);
        if (gate != null && player instanceof ServerPlayer serverPlayer) gate.interact(serverPlayer);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest,
        net.minecraft.world.level.material.FluidState fluid) {
        var gate = SoulGateLocator.find(level, pos);
        if (gate != null && !level.isClientSide) return gate.destroyWhole(!player.isCreative());
        return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && !moving && !level.isClientSide) {
            var gate = SoulGateLocator.findRemoved(level, pos, state);
            if (gate != null && !gate.isRemoving()) gate.destroyWhole(true);
        }
        super.onRemove(state, level, pos, next, moving);
    }
}
