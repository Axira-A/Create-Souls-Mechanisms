package com.vitalink.createsoulsmechanisms.content.lever;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.SignalGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

/** Read-only source probe. Dust is traced; active circuit outputs are external boundaries. */
public final class LeverRedstoneInput implements SignalGetter {
    private final ServerLevel level;
    private final BlockPos lever;
    private final Map<BlockPos, Integer> wirePower = new HashMap<>();

    private LeverRedstoneInput(ServerLevel level, BlockPos lever) { this.level = level; this.lever = lever; }
    public static boolean isPowered(ServerLevel level, BlockPos lever) {
        var probe = new LeverRedstoneInput(level, lever);
        for (var direction : Direction.values())
            if (probe.externalSignal(lever.relative(direction), direction, false) > 0) return true;
        return false;
    }
    private int externalSignal(BlockPos pos, Direction direction, boolean direct) {
        if (pos.equals(lever) || !level.hasChunkAt(pos)) return 0;
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.REDSTONE_WIRE)) {
            // Ask the real public signal API only for connectivity, not its cached power.
            BlockState connected = state.setValue(RedStoneWireBlock.POWER, 15);
            // Keep the real wire connection geometry: hiding the lever here would
            // change a T junction into a corner. Only the power trace masks sources.
            int emitted = direct ? connected.getDirectSignal(level, pos, direction) : connected.getSignal(level, pos, direction);
            return emitted == 0 ? 0 : wirePower.computeIfAbsent(pos.immutable(), this::traceWirePower);
        }
        int strength = direct ? state.getDirectSignal(this, pos, direction) : state.getSignal(this, pos, direction);
        if (!direct && state.shouldCheckWeakPower(this, pos, direction)) {
            for (var side : Direction.values()) strength = Math.max(strength, externalSignal(pos.relative(side), side, true));
        }
        return strength;
    }
    private record WireNode(BlockPos pos, int attenuation) {}
    private int traceWirePower(BlockPos start) {
        var queue = new ArrayDeque<WireNode>();
        var visited = new HashSet<BlockPos>();
        queue.add(new WireNode(start, 0)); visited.add(start);
        int result = 0;
        while (!queue.isEmpty()) {
            var node = queue.removeFirst();
            // The SignalGetter view hides every cached wire output and this lever.
            result = Math.max(result, getBestNeighborSignal(node.pos()) - node.attenuation());
            if (result == 15) return result;
            if (node.attenuation() >= 14) continue; // A fifteenth loss cannot carry a positive vanilla signal.
            BlockPos above = node.pos().above();
            boolean clearAbove = !getBlockState(above).isRedstoneConductor(this, above);
            for (var side : Direction.Plane.HORIZONTAL) {
                BlockPos adjacent = node.pos().relative(side);
                BlockState state = getBlockState(adjacent);
                enqueueWire(adjacent, node.attenuation() + 1, queue, visited);
                // Same dependency rules as MC 1.21.1 RedStoneWireBlock.calculateTargetStrength.
                if (state.isRedstoneConductor(this, adjacent) && clearAbove)
                    enqueueWire(adjacent.above(), node.attenuation() + 1, queue, visited);
                else if (!state.isRedstoneConductor(this, adjacent))
                    enqueueWire(adjacent.below(), node.attenuation() + 1, queue, visited);
            }
        }
        return result;
    }
    private void enqueueWire(BlockPos pos, int attenuation, ArrayDeque<WireNode> queue, HashSet<BlockPos> visited) {
        if (getBlockState(pos).is(Blocks.REDSTONE_WIRE) && visited.add(pos)) queue.addLast(new WireNode(pos.immutable(), attenuation));
    }
    @Override public BlockState getBlockState(BlockPos pos) {
        if (pos.equals(lever) || !level.hasChunkAt(pos)) return Blocks.AIR.defaultBlockState();
        BlockState state = level.getBlockState(pos);
        return state.is(Blocks.REDSTONE_WIRE) ? state.setValue(RedStoneWireBlock.POWER, 0) : state;
    }
    @Override public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
        return pos.equals(lever) || !level.hasChunkAt(pos) ? null : level.getBlockEntity(pos);
    }
    @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    @Override public int getHeight() { return level.getHeight(); }
    @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
}
