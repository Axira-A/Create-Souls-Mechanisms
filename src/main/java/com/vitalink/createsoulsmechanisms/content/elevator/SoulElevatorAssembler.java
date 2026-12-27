package com.vitalink.createsoulsmechanisms.content.elevator;

import com.simibubi.create.content.contraptions.AssemblyException;
import com.vitalink.createsoulsmechanisms.mechanism.binding.BindingService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jetbrains.annotations.Nullable;

public final class SoulElevatorAssembler {
    private SoulElevatorAssembler() { }
    public static boolean assemble(SoulElevatorPlateBlockEntity be, @Nullable Player player) { return create(be, player) != null; }
    @Nullable public static SoulElevatorContraptionEntity create(SoulElevatorPlateBlockEntity be, @Nullable Player player) {
        if (!(be.getLevel() instanceof ServerLevel level) || be.isAssemblyBusy() || be.isRemoved()
            || level.captureBlockSnapshots) return null;
        be.assembling = true;
        try {
            be.originY();
            SoulElevatorContraption contraption = new SoulElevatorContraption();
            if (!contraption.assemble(level, be.getBlockPos())) throw SoulElevatorContraption.failure("assembly_failed");
            if (be.config().travelOffset() == 0) throw SoulElevatorContraption.failure("zero_travel");
            // A migrated legacy plate can still stand at the discarded third endpoint.
            int minimumY = Math.min(be.getBlockPos().getY(), be.lowerY());
            int maximumY = Math.max(be.getBlockPos().getY(), be.upperY());
            if (minimumY < level.getMinBuildHeight() || maximumY >= level.getMaxBuildHeight())
                throw SoulElevatorContraption.failure("invalid_path");
            for (StructureBlockInfo info : contraption.getBlocks().values()) {
                for (int y = minimumY; y <= maximumY; y++) {
                    BlockPos destination = info.pos().offset(be.getBlockPos().getX(), y, be.getBlockPos().getZ());
                    if (level.isOutsideBuildHeight(destination) || !level.isLoaded(destination) || !level.getWorldBorder().isWithinBounds(destination))
                        throw SoulElevatorContraption.failure("invalid_path");
                    BlockPos originalLocal = destination.subtract(be.getBlockPos());
                    if (!contraption.getBlocks().containsKey(originalLocal) && !level.getBlockState(destination).getCollisionShape(level, destination).isEmpty())
                        throw SoulElevatorContraption.failure("invalid_path");
                }
            }
            contraption.beginMoving(level);
            SoulElevatorContraptionEntity entity = SoulElevatorContraptionEntity.create(level, contraption, be);
            if (!level.addFreshEntity(entity)) throw SoulElevatorContraption.failure("assembly_failed");
            contraption.removeBlocksFromWorld(level, BlockPos.ZERO);
            BindingService.registerDynamic(level, entity, entity);
            com.simibubi.create.AllSoundEvents.CONTRAPTION_ASSEMBLE.playOnServer(level, be.getBlockPos());
            return entity;
        } catch (AssemblyException failure) {
            if (player != null) player.displayClientMessage(Component.translatable("create_souls_mechanisms.elevator.assembly_failed"), true);
            return null;
        } finally { be.assembling = false; }
    }
}
