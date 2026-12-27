package com.vitalink.createsoulsmechanisms.gametest;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.UUID;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GateLayoutMigrationGameTests {
    private static SoulGateBlockEntity legacy(ServerLevel level,BlockPos origin,GateVariant variant,GateSize size,GateOrientation orientation) {
        var occupied=orientation.occupied(origin,size);
        for(var pos:occupied) {
            var block=pos.equals(origin) ? size==GateSize.LARGE ? CSMBlocks.SOUL_GATE_MASTER.get()
                : variant==GateVariant.CHURCH_WOOD ? CSMBlocks.CHURCH_WOOD_GATE_SMALL.get() : CSMBlocks.PARK_IRON_GATE_SMALL.get()
                : size==GateSize.LARGE ? CSMBlocks.SOUL_GATE_PART.get() : CSMBlocks.SOUL_GATE_SMALL_PART.get();
            level.setBlock(pos,block.defaultBlockState(),2|16);
        }
        var gate=(SoulGateBlockEntity)level.getBlockEntity(origin);
        gate.setup(variant,size,orientation,occupied);
        var tag=gate.saveWithFullMetadata(level.registryAccess()); tag.remove("LayoutVersion");
        gate.loadWithComponents(tag,level.registryAccess());
        return gate;
    }
    private static LinkedHashMap<BlockPos,BlockState> states(SoulGateBlockEntity gate) {
        var result=new LinkedHashMap<BlockPos,BlockState>();
        for(var pos:gate.occupied()) result.put(pos,gate.getLevel().getBlockState(pos));
        return result;
    }
    @GameTest(template="empty") public static void newDiagonalGatesReallyReleaseLargeExteriorColumnsAndPreserveSmallSideCells(GameTestHelper h) {
        var origin=h.absolutePos(new BlockPos(6,2,5));
        for(var variant:GateVariant.values()) for(var size:GateSize.values())
            for(var orientation:new GateOrientation[]{GateOrientation.NORTHWEST_SOUTHEAST,GateOrientation.NORTHEAST_SOUTHWEST}) {
                h.assertTrue(SoulGatePlacement.place(h.getLevel(),origin,orientation,variant,size,null),"Centered new gate places");
                var gate=(SoulGateBlockEntity)h.getLevel().getBlockEntity(origin);
                h.assertTrue(gate.layout()==GateLayout.CENTERED,"New placement persists current layout");
                h.assertTrue(gate.occupied().size()==size.height()*(size==GateSize.LARGE?13:7),"Actual occupied footprint has required columns");
                var released=new HashSet<>(orientation.occupied(origin,size)); released.removeAll(gate.occupied());
                h.assertTrue(released.size()==(size==GateSize.LARGE?16:0),"Only two large columns are released");
                for(var pos:released) {
                    h.assertTrue(h.getLevel().getBlockState(pos).isAir(),"Released cells contain no hidden part");
                    h.assertTrue(h.getLevel().setBlock(pos,Blocks.STONE.defaultBlockState(),3),"Ordinary building can occupy released cell");
                }
                gate.destroyWhole(false);
                for(var pos:released) {
                    h.assertTrue(h.getLevel().getBlockState(pos).is(Blocks.STONE),"Gate teardown preserves adjacent buildings");
                    h.getLevel().setBlock(pos,Blocks.AIR.defaultBlockState(),3);
                }
            }
        h.succeed();
    }
    @GameTest(template="empty") public static void oldLayoutsKeepIdentityStateAndBindingsWhileAtomicallyCentering(GameTestHelper h) {
        var origin=h.absolutePos(new BlockPos(6,2,5));
        for(var variant:GateVariant.values()) for(var size:GateSize.values()) for(var orientation:GateOrientation.values()) {
            var gate=legacy(h.getLevel(),origin,variant,size,orientation);
            var id=gate.mechanismId(); var old=gate.occupied(); var before=gate.saveWithFullMetadata(h.getLevel().registryAccess());
            h.assertTrue(gate.layout()==GateLayout.LEGACY,"Missing field reads old position");
            h.assertTrue(gate.tryMigrateLayout()==GateLayoutMigration.Status.READY,"Safe legacy gate upgrades");
            h.assertTrue(gate.layout()==GateLayout.CENTERED && gate.mechanismId().equals(id),"Identity survives layout commit");
            var after=gate.saveWithFullMetadata(h.getLevel().registryAccess());
            for(String field:new String[]{"MechanismId","Variant","Size","Orientation","AllowedSide","GateState","StartedAt","OpeningSign"})
                h.assertTrue(before.get(field).equals(after.get(field)),"Migration preserves "+field);
            for(var pos:gate.occupied()) {
                var state=h.getLevel().getBlockState(pos); var address=GateShapeProfiles.address(SoulGatePartBlock.profile(state));
                h.assertTrue(address!=null && address.layout()==GateLayout.CENTERED && address.variant()==variant,"Current profiles include full geometry identity");
                h.assertTrue(SoulGateLocator.find(h.getLevel(),pos)==gate,"Every retained part locates same master");
            }
            for(var pos:old) if(!gate.occupies(pos)) h.assertTrue(h.getLevel().getBlockState(pos).isAir(),"Obsolete owned cells alone removed");
            gate.loadWithComponents(after,h.getLevel().registryAccess());
            h.assertTrue(gate.layout()==GateLayout.CENTERED && gate.mechanismId().equals(id),"Current layout survives NBT load");
            h.assertTrue(gate.tryMigrateLayout()==GateLayoutMigration.Status.READY,"Repeated migration is a no-op");
            gate.destroyWhole(false);
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void openLegacyGatesGetFineOldPositionCollisionButDoNotMove(GameTestHelper h) {
        for(var variant:GateVariant.values()) {
            var gate=legacy(h.getLevel(),h.absolutePos(new BlockPos(6,2,5)),variant,GateSize.LARGE,GateOrientation.NORTHWEST_SOUTHEAST);
            var tag=gate.saveWithFullMetadata(h.getLevel().registryAccess());tag.putInt("GateState",GateState.OPEN.ordinal());
            gate.loadWithComponents(tag,h.getLevel().registryAccess());gate.refreshShapeProfiles();
            var bounds=GateSelectionGeometry.selectionBounds(gate,0);var occupied=gate.occupied();var before=states(gate);
            h.assertTrue(gate.tryMigrateLayout()==GateLayoutMigration.Status.OPEN,"An open legacy gate waits instead of forcing close");
            h.assertTrue(gate.layout()==GateLayout.LEGACY && gate.occupied().equals(occupied) && states(gate).equals(before),"Waiting changes no block or layout");
            h.assertTrue(GateSelectionGeometry.selectionBounds(gate,0).equals(bounds),"Waiting does not shift visible geometry");
            for(var pos:occupied) h.assertTrue(SoulGatePartBlock.profile(h.getLevel().getBlockState(pos))>0,"Both materials gain old-position precise profiles");
            gate.destroyWhole(false);
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void entityAndForeignOwnershipDeferWithoutPartialWritesOrDeletingBuilding(GameTestHelper h) {
        var origin=h.absolutePos(new BlockPos(6,2,5));
        for(var variant:GateVariant.values()) {
            var gate=legacy(h.getLevel(),origin,variant,GateSize.LARGE,GateOrientation.NORTHWEST_SOUTHEAST);
            var next=GateLayout.CENTERED.occupied(origin,gate.size(),gate.orientation());
            var occupied=next.stream().filter(p->!GateShapeProfiles.shapes(GateShapeProfiles.index(variant,GateLayout.CENTERED,gate.size(),gate.orientation(),p.subtract(origin))).closed().isEmpty()).findFirst().orElseThrow();
            var box=GateShapeProfiles.shapes(GateShapeProfiles.index(variant,GateLayout.CENTERED,gate.size(),gate.orientation(),occupied.subtract(origin))).closed().toAabbs().getFirst().move(occupied);
            var center=box.getCenter();var item=new ItemEntity(h.getLevel(),center.x,center.y,center.z,new ItemStack(Items.STONE));item.setNoGravity(true);h.getLevel().addFreshEntity(item);
            var before=states(gate);
            h.assertTrue(gate.tryMigrateLayout()==GateLayoutMigration.Status.ENTITIES,"Actual target solid cannot migrate through entity");
            h.assertTrue(states(gate).equals(before) && gate.layout()==GateLayout.LEGACY,"Entity preflight is mutation-free");item.discard();
            var foreign=gate.occupied().getLast();h.getLevel().setBlock(foreign,Blocks.GOLD_BLOCK.defaultBlockState(),2|64);
            before=states(gate);
            h.assertTrue(gate.tryMigrateLayout()==GateLayoutMigration.Status.OWNERSHIP,"Foreign block prevents claiming broken old structure");
            h.assertTrue(states(gate).equals(before),"Foreign ownership preflight is mutation-free");
            gate.destroyWhole(false);
            h.assertTrue(h.getLevel().getBlockState(foreign).is(Blocks.GOLD_BLOCK),"Cleanup never removes foreign building");h.getLevel().setBlock(foreign,Blocks.AIR.defaultBlockState(),3);
        }
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=800) public static void unloadedLegacyPartsDeferAndLaterUpgradeWithoutForcedChunks(GameTestHelper h) {
        var level=h.getLevel();var source=level.getChunkSource();
        int x=(h.absolutePos(BlockPos.ZERO).getX()>>4)+2048,z=(h.absolutePos(BlockPos.ZERO).getZ()>>4)+2048;
        var origin=new BlockPos(x*16+14,80,z*16+8);
        source.getChunk(x,z,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,true);
        source.getChunk(x+1,z,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,true);
        var gate=legacy(level,origin,GateVariant.CHURCH_WOOD,GateSize.LARGE,GateOrientation.NORTHWEST_SOUTHEAST);
        var waiting=gate.saveWithFullMetadata(level.registryAccess());waiting.putInt("GateState",GateState.OPEN.ordinal());
        gate.loadWithComponents(waiting,level.registryAccess());
        var id=gate.mechanismId();var forced=new HashSet<>(level.getForcedChunks());source.save(true);
        h.startSequence().thenWaitUntil(()->h.assertTrue(source.getChunkNow(x,z)==null&&source.getChunkNow(x+1,z)==null,"Fixture chunks truly unload"))
            .thenExecute(()->{
                source.getChunk(x,z,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,true);
                var restored=(SoulGateBlockEntity)source.getChunkNow(x,z).getBlockEntity(origin);
                h.assertTrue(restored!=null&&restored!=gate&&restored.mechanismId().equals(id),"Disk reload preserves legacy UUID");
                var closed=restored.saveWithFullMetadata(level.registryAccess());closed.putInt("GateState",GateState.CLOSED.ordinal());
                restored.loadWithComponents(closed,level.registryAccess());
                h.assertTrue(restored.tryMigrateLayout()==GateLayoutMigration.Status.CHUNKS,"Part chunk absence defers migration");
                h.assertTrue(source.getChunkNow(x+1,z)==null,"Migration never loads missing part chunk");
                source.getChunk(x+1,z,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,true);
                h.assertTrue(restored.tryMigrateLayout()==GateLayoutMigration.Status.READY&&restored.layout()==GateLayout.CENTERED,"Fully loaded safe structure upgrades");
                h.assertTrue(new HashSet<>(level.getForcedChunks()).equals(forced),"No force-load ticket added");
                var drop=restored.gateItem().getItem();var parts=restored.occupied();
                h.assertTrue(restored.destroyWhole(true)&&!restored.destroyWhole(true),"Migrated gate removes once");
                for(var pos:parts)h.assertTrue(level.getBlockState(pos).isAir(),"All migrated ownership cleared");
                h.assertTrue(level.getEntitiesOfClass(ItemEntity.class,new AABB(origin).inflate(10)).stream().filter(e->e.getItem().is(drop)).mapToInt(e->e.getItem().getCount()).sum()==1,"Migration preserves single-drop removal");
            }).thenSucceed();
    }
}
