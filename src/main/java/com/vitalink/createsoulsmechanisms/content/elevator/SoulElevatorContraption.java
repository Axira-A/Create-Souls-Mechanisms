package com.vitalink.createsoulsmechanisms.content.elevator;

import com.simibubi.create.api.contraption.ContraptionType;
import com.simibubi.create.content.contraptions.*;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.content.kinetics.base.BlockBreakingMovementBehaviour;
import com.simibubi.create.content.kinetics.deployer.DeployerMovementBehaviour;
import com.simibubi.create.content.contraptions.actors.harvester.HarvesterMovementBehaviour;
import com.simibubi.create.content.contraptions.behaviour.dispenser.DispenserMovementBehaviour;
import com.vitalink.createsoulsmechanisms.registry.CSMContraptionTypes;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;

public final class SoulElevatorContraption extends TranslatingContraption {
    public BlockPos plateLocalPos = BlockPos.ZERO;
    @Override public boolean assemble(Level world, BlockPos pos) throws AssemblyException {
        if (!searchMovedStructure(world, pos, null) || blocks.isEmpty()) return false;
        var plates = blocks.values().stream().filter(info -> info.state().getBlock() instanceof SoulElevatorPlateBlock).toList();
        if (plates.size() != 1) throw failure("one_plate_required");
        plateLocalPos = plates.getFirst().pos();
        boolean connected = false;
        for (var info : blocks.values()) {
            BlockPos global = info.pos().offset(anchor);
            for (Direction face : Direction.values()) {
                if (!SuperGlueEntity.isGlued(world, global, face, null)) continue;
                BlockPos neighbour = global.relative(face);
                if (!world.getBlockState(neighbour).isAir() && !blocks.containsKey(toLocalPos(neighbour)))
                    throw failure("immovable_glued_block");
                if (info.pos().equals(plateLocalPos) && blocks.containsKey(info.pos().relative(face))) connected = true;
            }
        }
        if (!connected) throw failure("glue_required");
        return true;
    }
    public void beginMoving(Level world) { startMoving(world); }
    public static AssemblyException failure(String key) { return new AssemblyException(Component.translatable("create_souls_mechanisms.elevator." + key)); }
    @Override protected boolean isAnchoringBlockAt(BlockPos pos) { return false; }
    @Override public boolean canBeStabilized(Direction facing, BlockPos localPos) { return false; }
    @Override protected boolean movementAllowed(net.minecraft.world.level.block.state.BlockState state, Level world, BlockPos pos) {
        var actor = MovementBehaviour.REGISTRY.get(state);
        // These actors can destroy/place terrain before collideBlocks gets a chance to stall.
        // Deployer USE also places blocks; mounted dispensers wrap bucket/TNT behaviours.
        return !(actor instanceof BlockBreakingMovementBehaviour) && !(actor instanceof HarvesterMovementBehaviour)
            && !(actor instanceof DeployerMovementBehaviour) && !(actor instanceof DispenserMovementBehaviour)
            && super.movementAllowed(state, world, pos);
    }
    @Override public ContraptionType getType() { return CSMContraptionTypes.SOUL_ELEVATOR.value(); }
    public void clearCollisionCaches() { cachedColliders = null; cachedColliderDirection = null; invalidateColliders(); }
    @Override public CompoundTag writeNBT(HolderLookup.Provider registries, boolean spawnPacket) {
        CompoundTag tag = super.writeNBT(registries, spawnPacket);
        tag.putLong("PlateLocalPos", plateLocalPos.asLong()); return tag;
    }
    @Override public void readNBT(Level world, CompoundTag tag, boolean spawnData) {
        super.readNBT(world, tag, spawnData); plateLocalPos = BlockPos.of(tag.getLong("PlateLocalPos"));
    }
    public void updatePlateSnapshot(StructureBlockInfo info) {
        blocks.put(plateLocalPos, info);
        // Create serializes this separate cache as UpdateTag on disk and as Data
        // in spawn packets. Keep only the plate's client snapshot in step with
        // its authoritative data; other blocks and mounted storage stay untouched.
        if (info.nbt() != null) updateTags.put(plateLocalPos, info.nbt().copy());
        var actor = getActorAt(plateLocalPos);
        if (actor != null) {
            actor.setLeft(info);
            if (actor.right != null) { actor.right.state = info.state(); actor.right.blockEntityData = info.nbt(); }
        }
    }
}
