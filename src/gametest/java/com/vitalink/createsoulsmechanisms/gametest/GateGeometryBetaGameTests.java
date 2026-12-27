package com.vitalink.createsoulsmechanisms.gametest;

import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.MechanismActivationContext;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GateGeometryBetaGameTests {
    private static SoulGateBlockEntity place(GameTestHelper h,GateVariant variant,GateSize size,GateOrientation orientation) {
        BlockPos pos=h.absolutePos(new BlockPos(6,2,5));
        h.assertTrue(SoulGatePlacement.place(h.getLevel(),pos,orientation,variant,size,null),"Common geometry fixture places");
        return (SoulGateBlockEntity)h.getLevel().getBlockEntity(pos);
    }

    @GameTest(template="empty")
    public static void profileBanksRoundTripAndOldMissingBankRetainsEveryLegacyId(GameTestHelper h) {
        var block=com.vitalink.createsoulsmechanisms.registry.CSMBlocks.SOUL_GATE_PART.get();
        var base=block.defaultBlockState();
        h.assertTrue(block.getStateDefinition().getPossibleStates().size()==3336,"Bank encoding bounds actual block state count");
        var lookup=h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK);
        for(int id=0;id<=GateShapeProfiles.MAX_PROFILE;id++) {
            var encoded=SoulGatePartBlock.withProfile(base,id);
            h.assertTrue(SoulGatePartBlock.profile(encoded)==id,"All stable logical IDs survive split state encoding");
            var saved=net.minecraft.nbt.NbtUtils.writeBlockState(encoded);
            if(id<=416) saved.getCompound("Properties").remove("profile_bank");
            var decoded=net.minecraft.nbt.NbtUtils.readBlockState(lookup,saved);
            h.assertTrue(SoulGatePartBlock.profile(decoded)==id,"Block-state NBT round trip retains ID, including absent bank in every old profile");
            h.assertTrue(!decoded.getValue(SoulGatePartBlock.OPEN),"Encoding never changes collision phase");
        }
        h.assertTrue(SoulGatePartBlock.profile(base.setValue(SoulGatePartBlock.PROFILE_BANK,3))==0,"Empty slots retain fallback semantics regardless of bank");
        h.assertTrue(SoulGatePartBlock.profile(base.setValue(SoulGatePartBlock.PROFILE_BANK,3).setValue(SoulGatePartBlock.PROFILE,416))==0,"Unused bank tail does not claim unrelated geometry");
        var master=com.vitalink.createsoulsmechanisms.registry.CSMBlocks.SOUL_GATE_MASTER.get();
        h.assertTrue(master.getStateDefinition().getPossibleStates().size()<200,"Master states contain only actual origin slots");
        for(int id=0;id<=GateShapeProfiles.MAX_PROFILE;id++) {
            if(id!=0&&!GateShapeProfiles.address(id).offset().equals(BlockPos.ZERO)) continue;
            var encoded=SoulGatePartBlock.withProfile(master.defaultBlockState(),id);
            var saved=net.minecraft.nbt.NbtUtils.writeBlockState(encoded);
            if(id<=416) saved.getCompound("Properties").remove("profile_bank");
            h.assertTrue(SoulGatePartBlock.profile(net.minecraft.nbt.NbtUtils.readBlockState(lookup,saved))==id,"Every legitimate old/new Master profile survives sparse schema and missing bank");
        }
        h.succeed();
    }

    @GameTest(template="empty",timeoutTicks=200)
    public static void fourGateTypesShareCenteredLayoutPreciseProfilesAndWholeSelection(GameTestHelper h) {
        for(var variant:GateVariant.values()) for(var size:GateSize.values()) for(var orientation:GateOrientation.values()) {
            var gate=place(h,variant,size,orientation);
            h.assertTrue(gate.layout()==GateLayout.CENTERED,"New placements use the centered layout");
            h.assertTrue(gate.occupied().equals(GateLayout.CENTERED.occupied(gate.getBlockPos(),size,orientation)),"All variants share the declared centered footprint");
            for(var pos:gate.occupied()) {
                var state=h.getLevel().getBlockState(pos);
                int expected=GateShapeProfiles.index(variant,GateLayout.CENTERED,size,orientation,pos.subtract(gate.getBlockPos()));
                h.assertTrue(expected>0&&SoulGatePartBlock.profile(state)==expected,"Placed cells use the correct variant and layout profile");
                h.assertTrue(state.getCollisionShape(h.getLevel(),pos)==GateShapeProfiles.shapes(expected).closed(),"Collision reads the precomputed immutable shape");
            }
            var identity=gate.mechanismId();var occupied=gate.occupied();
            for(int sign:new int[]{-1,1}) for(int elapsed:new int[]{0,15,30,45,60}) {
                var tag=gate.saveWithFullMetadata(h.getLevel().registryAccess());
                tag.putInt("GateState",GateState.OPENING.ordinal());tag.putInt("OpeningSign",sign);
                tag.putLong("StartedAt",h.getLevel().getGameTime()-elapsed);
                gate.loadWithComponents(tag,h.getLevel().registryAccess());
                float t=elapsed/60f,progress=t*t*(3-2*t);
                var expected=GateSelectionBounds.bounds(variant,GateLayout.CENTERED,size,orientation,sign,progress,gate.getBlockPos());
                var actual=GateSelectionGeometry.selectionBounds(gate,0);
                h.assertTrue(actual.getCenter().distanceTo(expected.getCenter())<1e-8
                    &&Math.abs(actual.getXsize()-expected.getXsize())<1e-8
                    &&Math.abs(actual.getYsize()-expected.getYsize())<1e-8
                    &&Math.abs(actual.getZsize()-expected.getZsize())<1e-8,"Both gate types share the actual full pose envelope");
                Vec3 center=actual.getCenter();
                var hit=GateSelectionGeometry.intersect(gate,center,center.add(20,0,0));
                h.assertTrue(hit.isPresent()&&Math.abs(hit.get().x-actual.maxX)<1e-8,"Inside rays select the forward exterior face");
                h.assertTrue(GateSelectionGeometry.contains(gate,new Vec3(actual.maxX,center.y,center.z)),"Maximum boundary face remains selectable");
            }
            h.assertTrue(gate.mechanismId().equals(identity)&&gate.occupied().equals(occupied),"Pose reload preserves structure identity");
            gate.destroyWhole(false);
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void woodFineCollisionPassesUnusedDepthAndBlocksRealPanels(GameTestHelper h) {
        for(var size:GateSize.values()) for(var orientation:GateOrientation.values()) {
            var gate=place(h,GateVariant.CHURCH_WOOD,size,orientation);double scale=size.modelScale();
            // Main source panel is solid at (+/-1,1,0); no source part reaches local z=.4.
            for(int side:new int[]{-1,1}) {
                Vec3 panel=GateSelectionGeometry.fromFrame(gate,new Vec3(side,1,0).scale(scale));
                Vec3 gap=GateSelectionGeometry.fromFrame(gate,new Vec3(side,1,.4).scale(scale));
                h.assertTrue(h.getLevel().getBlockCollisions(null,new AABB(panel,panel).inflate(.002)).iterator().hasNext(),"Real wood panel remains solid");
                h.assertTrue(!h.getLevel().getBlockCollisions(null,new AABB(gap,gap).inflate(.002)).iterator().hasNext(),"Old full-cell depth outside wood geometry is passable");
                Vec3 normal=GateSelectionGeometry.fromFrame(gate,new Vec3(0,0,1)).subtract(GateSelectionGeometry.fromFrame(gate,Vec3.ZERO));
                // A diagonal world's whole AABB is wider than one local-depth block.
                // Start outside it; a segment entirely inside correctly has no forward exit.
                Vec3 ray=normal.scale(size.width()+1);
                h.assertTrue(GateSelectionGeometry.intersect(gate,panel.subtract(ray),panel.add(ray)).isPresent(),"Actual wood panel remains within shared interaction box");
            }
            gate.destroyWhole(false);
        }
        h.succeed();
    }

    @GameTest(template="empty")
    public static void woodCollisionReleasesAt54WithoutStationaryInventedFrame(GameTestHelper h) {
        for(var size:GateSize.values()) for(var orientation:GateOrientation.values()) {
            var gate=place(h,GateVariant.CHURCH_WOOD,size,orientation);
            gate.activate(new MechanismActivationContext(h.getLevel(),null,UUID.randomUUID(),true));
            var tag=gate.saveWithFullMetadata(h.getLevel().registryAccess());
            tag.putLong("StartedAt",h.getLevel().getGameTime()-53);gate.loadWithComponents(tag,h.getLevel().registryAccess());gate.tick();
            h.assertTrue(gate.occupied().stream().allMatch(pos->!h.getLevel().getBlockState(pos).getValue(SoulGatePartBlock.OPEN)),"Wood keeps existing 53-tick closed collision timing");
            tag.putLong("StartedAt",h.getLevel().getGameTime()-54);gate.loadWithComponents(tag,h.getLevel().registryAccess());gate.tick();
            for(var pos:gate.occupied()) {
                var state=h.getLevel().getBlockState(pos);
                h.assertTrue(state.getValue(SoulGatePartBlock.OPEN)&&state.getCollisionShape(h.getLevel(),pos).isEmpty(),"Wood leaves release at tick 54; the source has no fixed frame");
            }
            h.assertTrue(Double.isFinite(GateSelectionGeometry.selectionBounds(gate,0).getSize()),"Visible moving leaves retain a valid interaction envelope");
            gate.destroyWhole(false);
        }
        h.succeed();
    }
}
