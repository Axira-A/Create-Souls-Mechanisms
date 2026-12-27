package com.vitalink.createsoulsmechanisms.gametest;

import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import java.util.UUID;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IronGateCollisionGameTests {
    private static SoulGateBlockEntity place(GameTestHelper h,GateSize size,GateOrientation orientation) {
        BlockPos origin=h.absolutePos(new BlockPos(6,2,5));
        h.assertTrue(SoulGatePlacement.place(h.getLevel(),origin,orientation,GateVariant.PARK_IRON,size,null),"Iron gate fits retained footprint");
        return (SoulGateBlockEntity)h.getLevel().getBlockEntity(origin);
    }
    @GameTest(template="empty") public static void alphaHolesStayPassableButWholeGateEnvelopeIsSelectable(GameTestHelper h) {
        for(var size:GateSize.values())for(var orientation:GateOrientation.values()) {
            var gate=place(h,size,orientation);double scale=size.modelScale();
            for(int side:new int[]{-1,1}) {
                // Independent PNG alpha landmarks, not locations selected from generated solids.
                var opaque=new Vec3(side*1.4245774647887322*scale,4.642034640274077*scale,.11619718309859155*scale);
                var transparent=new Vec3(opaque.x,5.145650932622764*scale,opaque.z);
                var a=GateSelectionGeometry.fromFrame(gate,opaque.add(0,0,-2));
                var b=GateSelectionGeometry.fromFrame(gate,opaque.add(0,0,2));
                h.assertTrue(GateSelectionGeometry.intersect(gate,a,b).isPresent(),"Opaque arch pixel remains selectable");
                a=GateSelectionGeometry.fromFrame(gate,transparent.add(0,0,-2));b=GateSelectionGeometry.fromFrame(gate,transparent.add(0,0,2));
                h.assertTrue(GateSelectionGeometry.intersect(gate,a,b).isPresent(),"Transparent region within the whole model envelope is now selectable");
                var point=GateSelectionGeometry.fromFrame(gate,transparent);
                h.assertTrue(!h.getLevel().getBlockCollisions(null,new AABB(point,point).inflate(.002)).iterator().hasNext(),"Transparent alpha landmark has no physical air wall");
            }
            var top=GateSelectionGeometry.fromFrame(gate,new Vec3(0,size.height()-.25,0));
            h.assertTrue(!h.getLevel().getBlockCollisions(null,new AABB(top,top).inflate(.05)).iterator().hasNext(),"Reserved top space has no collision");
            h.assertTrue(gate.occupied().equals(gate.layout().occupied(gate.getBlockPos(),size,orientation)),"Current layout owns its exact declared footprint");
            gate.destroyWhole(false);
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void openingReleasesOnlyLeavesAtTick54AndKeepsPillars(GameTestHelper h) {
        for(var size:GateSize.values())for(var orientation:GateOrientation.values()) {
            var gate=place(h,size,orientation);
            gate.activate(new MechanismActivationContext(h.getLevel(),null,UUID.randomUUID(),true));
            var tag=gate.saveWithFullMetadata(h.getLevel().registryAccess());
            tag.putLong("StartedAt",h.getLevel().getGameTime()-53);gate.loadWithComponents(tag,h.getLevel().registryAccess());gate.tick();
            for(var pos:gate.occupied())h.assertTrue(!h.getLevel().getBlockState(pos).getValue(SoulGatePartBlock.OPEN),"Leaf barrier stays until54");
            tag.putLong("StartedAt",h.getLevel().getGameTime()-54);gate.loadWithComponents(tag,h.getLevel().registryAccess());gate.tick();
            int fixedCells=0,emptyCells=0;
            for(var pos:gate.occupied()) {
                var state=h.getLevel().getBlockState(pos);var data=GateShapeProfiles.shapes(SoulGatePartBlock.profile(state));
                h.assertTrue(state.getValue(SoulGatePartBlock.OPEN),"At54 every owned part changes to open phase");
                h.assertTrue(state.getCollisionShape(h.getLevel(),pos)==data.frame(),"Open collision is the immutable fixed frame only");
                if(data.frame().isEmpty())emptyCells++;else fixedCells++;
            }
            h.assertTrue(fixedCells>0&&emptyCells>0,"Pillars remain solid while doorway clears");gate.destroyWhole(false);
        }
        h.succeed();
    }
    @GameTest(template="empty") public static void legacyProfilesMigrateWithoutChangingNbtOrReplacingUnknownBlocks(GameTestHelper h) {
        var gate=place(h,GateSize.LARGE,GateOrientation.EAST_WEST);
        var identity=gate.mechanismId();var occupied=gate.occupied();var saved=gate.saveWithFullMetadata(h.getLevel().registryAccess());
        for(var pos:occupied)h.getLevel().setBlock(pos,SoulGatePartBlock.withProfile(h.getLevel().getBlockState(pos),0),2);
        gate.initialize();
        for(var pos:occupied)h.assertTrue(SoulGatePartBlock.profile(h.getLevel().getBlockState(pos))==GateShapeProfiles.index(gate.variant(),gate.layout(),gate.size(),gate.orientation(),pos.subtract(gate.getBlockPos())),"Legacy cells receive stable exact profiles");
        h.assertTrue(gate.mechanismId().equals(identity)&&gate.occupied().equals(occupied)&&gate.saveWithFullMetadata(h.getLevel().registryAccess()).equals(saved),"Profile migration changes no master NBT or UUID");
        var foreign=occupied.getLast();
        // moving=true avoids intentional whole-door removal: simulate an external replacement transaction.
        h.getLevel().setBlock(foreign,CSMBlocks.SOUL_GATE_SMALL_PART.get().defaultBlockState(),2|64);
        gate.refreshShapeProfiles();
        h.assertTrue(h.getLevel().getBlockState(foreign).is(CSMBlocks.SOUL_GATE_SMALL_PART.get())&&SoulGatePartBlock.profile(h.getLevel().getBlockState(foreign))==0,"Different registered part size is not claimed");
        h.assertTrue(gate.destroyWhole(false),"Owned structure still tears down");
        h.assertTrue(h.getLevel().getBlockState(foreign).is(CSMBlocks.SOUL_GATE_SMALL_PART.get()),"Replacement part is not deleted");
        h.getLevel().setBlock(foreign,Blocks.AIR.defaultBlockState(),2|64);h.succeed();
    }
    @GameTest(template="empty") public static void closingUsesActualLeafVolumeAndPillarRemovalDropsOnce(GameTestHelper h) {
        var gate=place(h,GateSize.LARGE,GateOrientation.EAST_WEST);
        var player=FakePlayerFactory.get(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"iron_geometry_config"));
        player.setGameMode(GameType.CREATIVE);player.setPos(Vec3.atCenterOf(gate.getBlockPos()).add(0,0,2));
        gate.activate(new MechanismActivationContext(h.getLevel(),null,UUID.randomUUID(),true));
        var tag=gate.saveWithFullMetadata(h.getLevel().registryAccess());tag.putLong("StartedAt",h.getLevel().getGameTime()-60);
        gate.loadWithComponents(tag,h.getLevel().registryAccess());gate.tick();
        Vec3 top=GateSelectionGeometry.fromFrame(gate,new Vec3(0,7,0));
        var item=new ItemEntity(h.getLevel(),top.x,top.y,top.z,new ItemStack(Items.STONE));item.setNoGravity(true);h.getLevel().addFreshEntity(item);
        gate.configure(GateAllowedSide.A,false,player);
        h.assertTrue(gate.state()==GateState.CLOSED,"Entity in empty reserved top must not prevent closing");item.discard();
        gate.activate(new MechanismActivationContext(h.getLevel(),null,UUID.randomUUID(),true));
        tag=gate.saveWithFullMetadata(h.getLevel().registryAccess());tag.putLong("StartedAt",h.getLevel().getGameTime()-60);gate.loadWithComponents(tag,h.getLevel().registryAccess());gate.tick();
        Vec3 rail=GateSelectionGeometry.fromFrame(gate,new Vec3(1.4245774647887322,4.642034640274077,.11619718309859155));
        item=new ItemEntity(h.getLevel(),rail.x,rail.y,rail.z,new ItemStack(Items.STONE));item.setNoGravity(true);h.getLevel().addFreshEntity(item);
        gate.configure(GateAllowedSide.A,false,player);h.assertTrue(gate.state()==GateState.OPEN,"Entity intersecting restored leaf blocks close");item.discard();
        var occupied=gate.occupied();var drop=gate.gateItem().getItem();
        var pillar=occupied.stream().filter(p->!p.equals(gate.getBlockPos())&&!GateShapeProfiles.shapes(SoulGatePartBlock.profile(h.getLevel().getBlockState(p))).frame().isEmpty()).findFirst().orElseThrow();
        h.getLevel().setBlockAndUpdate(pillar,Blocks.AIR.defaultBlockState());
        for(var pos:occupied)h.assertTrue(h.getLevel().getBlockState(pos).isAir(),"Removing pillar removes every reserved cell including empty shapes");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(gate.getBlockPos()).inflate(10)).stream().filter(e->e.getItem().is(drop)).mapToInt(e->e.getItem().getCount()).sum()==1,"Exactly one gate item drops");
        h.assertTrue(!gate.destroyWhole(true),"Repeated destroy cannot duplicate drop");h.succeed();
    }
    @GameTest(template="empty") public static void realEntityMovementPassesTopAirButNotFixedPillarsBeforeOrAfterOpening(GameTestHelper h) {
        var player=FakePlayerFactory.get(h.getLevel(),new com.mojang.authlib.GameProfile(UUID.randomUUID(),"iron_gate_movement"));
        player.setGameMode(GameType.SURVIVAL);player.setNoGravity(true);player.noPhysics=false;
        h.assertTrue(Math.abs(player.getBbWidth()-.6)<1e-6&&Math.abs(player.getBbHeight()-1.8)<1e-6,"Fixture uses ordinary standing player dimensions");
        for(var size:GateSize.values())for(var orientation:GateOrientation.values()) {
            var gate=place(h,size,orientation);double scale=size.modelScale();
            var normal=GateSelectionGeometry.fromFrame(gate,new Vec3(0,0,1)).subtract(GateSelectionGeometry.fromFrame(gate,Vec3.ZERO));
            // Independent source shaft UUID 0958ec73..., from=(30.75,1.75,-1.75),
            // to=(34.25,59.625,1.75), with no cube or parent rotation.
            var pillar=GateSelectionGeometry.fromFrame(gate,new Vec3(32.5*6/71d,20*6/71d,0).scale(scale));
            // Vanilla resolves diagonal motion one axis at a time, allowing legitimate
            // sliding around a narrow column. A single-axis path crosses its true center.
            var pillarApproach=Math.abs(orientation.dx())>=Math.abs(orientation.dz())?new Vec3(0,0,1):new Vec3(1,0,0);
            var top=GateSelectionGeometry.fromFrame(gate,new Vec3(0,72.375*6/71d*scale+.1,0));
            for(boolean opened:new boolean[]{false,true}) {
                if(opened) {
                    gate.activate(new MechanismActivationContext(h.getLevel(),null,UUID.randomUUID(),true));
                    var tag=gate.saveWithFullMetadata(h.getLevel().registryAccess());
                    tag.putLong("StartedAt",h.getLevel().getGameTime()-60);gate.loadWithComponents(tag,h.getLevel().registryAccess());gate.tick();
                }
                for(boolean fullPlayer:new boolean[]{true,false}) {
                    var item=new ItemEntity(h.getLevel(),0,0,0,new ItemStack(Items.STONE));item.setNoGravity(true);
                    net.minecraft.world.entity.Entity mover=fullPlayer?player:item;
                    mover.setPos(top.subtract(normal));Vec3 before=mover.position();
                    mover.move(net.minecraft.world.entity.MoverType.SELF,normal.scale(2));
                    h.assertTrue(mover.position().subtract(before).distanceTo(normal.scale(2))<1e-6,
                        "Entity.move crosses former upper air wall: "+size+"/"+orientation+"/open="+opened+"/player="+fullPlayer);
                    mover.setPos(pillar.subtract(pillarApproach));before=mover.position();
                    mover.move(net.minecraft.world.entity.MoverType.SELF,pillarApproach.scale(2));
                    h.assertTrue(mover.position().subtract(before).dot(pillarApproach)<1.5,
                        "Entity.move is blocked by real fixed pillar, including open phase: "+size+"/"+orientation+"/open="+opened+"/player="+fullPlayer);
                    item.discard();
                }
            }
            gate.destroyWhole(false);
        }
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=800) public static void actualPartChunkLoadedAfterMasterReceivesLegacyProfilesWithoutForcedNeighbors(GameTestHelper h) {
        var level=h.getLevel();var source=level.getChunkSource();
        int chunkX=(h.absolutePos(BlockPos.ZERO).getX()>>4)+1024,chunkZ=(h.absolutePos(BlockPos.ZERO).getZ()>>4)+1024;
        BlockPos origin=new BlockPos(chunkX*16+15,80,chunkZ*16+8);
        // FULL is a one-tick UNKNOWN ticket, unlike player/forceload tickets that
        // also keep neighboring chunks FULL. This is a real disk unload/load test.
        source.getChunk(chunkX,chunkZ,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,true);
        source.getChunk(chunkX+1,chunkZ,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,true);
        h.assertTrue(SoulGatePlacement.place(level,origin,GateOrientation.EAST_WEST,GateVariant.PARK_IRON,GateSize.LARGE,null),"Remote cross-chunk fixture can be placed without persistent tickets");
        var gate=(SoulGateBlockEntity)level.getBlockEntity(origin);var id=gate.mechanismId();var occupied=gate.occupied();
        for(var pos:occupied)level.setBlock(pos,SoulGatePartBlock.withProfile(level.getBlockState(pos),0),2);
        source.save(true);
        h.startSequence().thenWaitUntil(()->{
            h.assertTrue(source.getChunkNow(chunkX,chunkZ)==null&&source.getChunkNow(chunkX+1,chunkZ)==null,
                "Both fixture chunks truly unload before partial reload");
        }).thenExecute(()->{
            source.getChunk(chunkX,chunkZ,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,true);
            var restored=(SoulGateBlockEntity)source.getChunkNow(chunkX,chunkZ).getBlockEntity(origin);
            h.assertTrue(restored!=null&&restored!=gate&&restored.mechanismId().equals(id),"Master is a new disk-loaded instance with the original UUID");
            h.assertTrue(source.getChunkNow(chunkX+1,chunkZ)==null,"Master load and migration did not force the neighboring part chunk FULL");
            source.getChunk(chunkX+1,chunkZ,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,true);
            for(var pos:occupied)h.assertTrue(SoulGatePartBlock.profile(level.getBlockState(pos))
                ==GateShapeProfiles.index(GateVariant.PARK_IRON,restored.layout(),GateSize.LARGE,GateOrientation.EAST_WEST,pos.subtract(origin)),
                "Actual later ChunkEvent.Load migrates only the original retained cells: "+pos);
            h.assertTrue(restored.occupied().equals(occupied)&&restored.variant()==GateVariant.PARK_IRON&&restored.size()==GateSize.LARGE
                &&restored.orientation()==GateOrientation.EAST_WEST&&restored.state()==GateState.CLOSED,"Cross-chunk lifecycle preserves gate metadata");
            h.assertTrue(restored.destroyWhole(false),"Remove remote fixture after real reload");
        }).thenSucceed();
    }
}
