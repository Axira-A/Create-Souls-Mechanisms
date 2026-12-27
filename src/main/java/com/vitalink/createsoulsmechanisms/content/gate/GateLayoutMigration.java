package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Cold, all-or-nothing layout upgrade. Shape queries never enter this path. */
public final class GateLayoutMigration {
    public enum Status {
        READY, OPEN, CHUNKS, OWNERSHIP, BLOCKS, ENTITIES, WRITE;
        public String translationKey() { return "create_souls_mechanisms.gate.layout_wait_" + name().toLowerCase(java.util.Locale.ROOT); }
    }
    private static final int FLAGS=Block.UPDATE_CLIENTS|Block.UPDATE_KNOWN_SHAPE;

    public static Status tryMigrate(SoulGateBlockEntity gate) {
        if(gate.layout()==GateLayout.CENTERED) return Status.READY;
        if(!(gate.getLevel() instanceof ServerLevel level) || gate.isRemoved() || gate.isRemoving()) return Status.OWNERSHIP;
        if(gate.state()!=GateState.CLOSED) return Status.OPEN;
        var origin=gate.getBlockPos();
        var old=gate.occupied();
        var oldSet=new HashSet<>(old);
        if(old.isEmpty() || oldSet.size()!=old.size()
            || !oldSet.equals(new HashSet<>(GateLayout.LEGACY.occupied(origin,gate.size(),gate.orientation())))) return Status.OWNERSHIP;
        var next=GateLayout.CENTERED.occupied(origin,gate.size(),gate.orientation());
        var touched=new java.util.LinkedHashSet<>(old);
        touched.addAll(next);
        var before=new LinkedHashMap<BlockPos,BlockState>();
        // Use FULL chunks only. Neither hasChunkAt nor getBlockState is used until this succeeds.
        for(var pos:touched) {
            var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            if(chunk==null) return Status.CHUNKS;
            if(level.isOutsideBuildHeight(pos)||!level.getWorldBorder().isWithinBounds(pos)) return Status.BLOCKS;
            before.put(pos,chunk.getBlockState(pos));
        }
        var claims=gate.otherLoadedClaims();
        for(var pos:old) if(!gate.ownsCurrent(pos,before.get(pos),claims)) return Status.OWNERSHIP;
        for(var pos:next) {
            if(!oldSet.contains(pos) && (!before.get(pos).isAir() || claims.contains(pos))) return Status.BLOCKS;
            int profile=gate.profileAt(pos,GateLayout.CENTERED);
            if(profile==0) return Status.OWNERSHIP;
            var boxes=GateShapeProfiles.shapes(profile).closed().toAabbs();
            if(boxes.isEmpty()) continue;
            for(var entity:level.getEntities((Entity)null,new AABB(pos),e->e.isAlive()&&!e.isSpectator()))
                for(var box:boxes) if(box.move(pos).intersects(entity.getBoundingBox())) return Status.ENTITIES;
        }
        var desired=new LinkedHashMap<BlockPos,BlockState>();
        for(var pos:next) desired.put(pos,SoulGatePartBlock.withProfile(gate.expectedBlock(pos).defaultBlockState()
            .setValue(SoulGatePartBlock.OPEN,false),gate.profileAt(pos,GateLayout.CENTERED)));
        for(var pos:old) if(!desired.containsKey(pos)) desired.put(pos,Blocks.AIR.defaultBlockState());
        gate.relocating(true);
        try {
            if(!writeAtomically(before,desired,pos->level.getBlockState(pos),(pos,value)->level.setBlock(pos,value,FLAGS))) return Status.WRITE;
            gate.commitLayout(GateLayout.CENTERED,next);
        } catch(RuntimeException failure) {
            CreateSoulsMechanisms.LOGGER.warn("Gate layout transaction or commit notification failed at {}; current layout={}, rollback failures are attached",origin,gate.layout(),failure);
            return Status.WRITE;
        } finally {
            gate.relocating(false);
        }
        for(var pos:touched) level.updateNeighborsAt(pos,level.getBlockState(pos).getBlock());
        return Status.READY;
    }
    /** Journal the attempted writes too, since a rejected hook can have changed its cell. */
    static <P,S> boolean writeAtomically(java.util.Map<P,S> before,java.util.Map<P,S> desired,
            java.util.function.Function<P,S> read,java.util.function.BiFunction<P,S,Boolean> write) {
        return writeAtomically(before,desired,read,write,()->true);
    }
    static <P,S> boolean writeAtomically(java.util.Map<P,S> before,java.util.Map<P,S> desired,
            java.util.function.Function<P,S> read,java.util.function.BiFunction<P,S,Boolean> write,
            java.util.function.BooleanSupplier readyToCommit) {
        if(!before.keySet().containsAll(desired.keySet()))
            throw new IllegalArgumentException("Gate transaction is missing original states");
        var written=new java.util.ArrayList<P>(); boolean committed=false;
        Throwable forwardFailure=null;
        try {
            for(var entry:desired.entrySet()) {
                var pos=entry.getKey();var value=entry.getValue();
                if(java.util.Objects.equals(read.apply(pos),value)) continue;
                written.add(pos);
                if(!write.apply(pos,value)||!java.util.Objects.equals(read.apply(pos),value)) return false;
            }
            committed=readyToCommit.getAsBoolean();return committed;
        } catch(RuntimeException|Error failure) {
            forwardFailure=failure;throw failure;
        } finally {
            IllegalStateException rollbackFailure=null;
            if(!committed) for(var pos:written.reversed()) {
                var original=before.get(pos);
                // A hook may throw after mutating a cell. Always check that cell, then
                // continue restoring every earlier cell even if this one cannot recover.
                try { write.apply(pos,original); }
                catch(RuntimeException|Error failure) {
                    if(rollbackFailure==null) rollbackFailure=new IllegalStateException("Gate rollback encountered failures");
                    rollbackFailure.addSuppressed(failure);
                }
                try {
                    if(!java.util.Objects.equals(read.apply(pos),original))
                        throw new IllegalStateException("Gate rollback could not restore " + pos);
                } catch(RuntimeException|Error failure) {
                    if(rollbackFailure==null) rollbackFailure=new IllegalStateException("Gate rollback encountered failures");
                    rollbackFailure.addSuppressed(failure);
                }
            }
            if(rollbackFailure!=null) {
                if(forwardFailure!=null) forwardFailure.addSuppressed(rollbackFailure);
                else throw rollbackFailure;
            }
        }
    }
    private GateLayoutMigration() { throw new AssertionError(); }
}
