package com.vitalink.createsoulsmechanisms.client.ponder;

import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.registry.*;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlock;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorConfig;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlockEntity;
import com.vitalink.createsoulsmechanisms.mechanism.api.MechanismCommand;
import com.vitalink.createsoulsmechanisms.mechanism.binding.BoundMechanismTarget;
import com.vitalink.createsoulsmechanisms.mechanism.binding.LeverBindings;
import net.minecraft.nbt.NbtOps;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.content.lever.*;
import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.element.ElementLink;
import net.createmod.ponder.api.element.WorldSectionElement;
import net.createmod.ponder.api.registration.*;
import net.createmod.ponder.api.scene.*;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.phys.Vec3;

public final class CSMPonderPlugin implements PonderPlugin {
    @Override public String getModId() { return CreateSoulsMechanisms.MOD_ID; }
    @Override public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        helper.forComponents(CSMItems.SOUL_LEVER.getId(), CSMItems.SOUL_LEVER_GROUND.getId())
            .addStoryBoard("lever", CSMPonderPlugin::lever)
            .addStoryBoard("lever_config", CSMPonderPlugin::leverConfiguration)
            .addStoryBoard("elevator_recall", CSMPonderPlugin::elevatorRecall);
        helper.forComponents(CSMItems.SOUL_LEVER_GROUND.getId()).addStoryBoard("ground_lever", CSMPonderPlugin::groundLever);
        helper.forComponents(CSMItems.CHURCH_WOOD_GATE.getId(), CSMItems.PARK_IRON_GATE.getId(),
            CSMItems.CHURCH_WOOD_GATE_SMALL.getId(), CSMItems.PARK_IRON_GATE_SMALL.getId())
            .addStoryBoard("gate", CSMPonderPlugin::gate).addStoryBoard("gate_config", CSMPonderPlugin::gateConfiguration);
        helper.forComponents(CSMItems.SOUL_ELEVATOR_PLATE.getId()).addStoryBoard("elevator", CSMPonderPlugin::elevator)
            .addStoryBoard("elevator_recall", CSMPonderPlugin::elevatorRecall);
    }
    private static CreateSceneBuilder start(SceneBuilder builder, SceneBuildingUtil util, String name, String title) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title(name, title); scene.configureBasePlate(0, 0, 7); scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(0, 1, 0, 6, 10, 6), Direction.DOWN);
        scene.idle(20); return scene;
    }
    private static void caption(CreateSceneBuilder scene, SceneBuildingUtil util, String text) {
        scene.overlay().showText(80).text(text).pointAt(util.vector().of(3.5,1.5,3.5)).placeNearTarget().attachKeyFrame(); scene.idle(85);
    }
    public static void lever(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = start(builder, util, "soul_lever", "Soul Levers: modes, binding and redstone");
        scene.scaleSceneView(1.25f);
        BlockPos lever = util.grid().at(3, 1, 3);
        BlockPos source = lever.west();
        Vec3 handle = util.vector().of(3.5, 1.5, 3.5);
        leverPose(scene, lever, LeverMode.SINGLE_USE, false, false, false, true);
        caption(scene, util, "Unpulled levers lean forward. Pulling moves the handle back to the Pulled position.");
        scene.overlay().showControls(handle, Pointing.RIGHT, 60).rightClick().withItem(new ItemStack(CSMItems.SOUL_LEVER.get()));
        caption(scene, util, "In Creative, hold a lever and use it on gates or elevator plates to bind their identities.");
        caption(scene, util, "Place the bound lever. Sneak and use it in the air to clear temporary item bindings.");
        scene.overlay().showControls(handle, Pointing.RIGHT, 60).rightClick().withItem(AllItems.WRENCH.asStack());
        caption(scene, util, "In Creative, wrench-right-click to configure either lever variant. Mode and bindings survive a world reload.");
        scene.overlay().showControls(handle, Pointing.RIGHT, 30).rightClick();
        leverPose(scene, lever, LeverMode.SINGLE_USE, true, false, false, true);
        scene.effects().indicateRedstone(lever);
        caption(scene, util, "Single-Use pulls once and stays Pulled, powering every side at strength 15 until a Creative reset.");

        leverPose(scene, lever, LeverMode.REPEATABLE, false, false, false, true);
        scene.idle(20);
        scene.overlay().showControls(handle, Pointing.RIGHT, 30).rightClick();
        elevatorCaption(scene, handle, "Repeatable pulls back with one 10-tick redstone pulse, then returns forward over 10 ticks.");
        repeatLever(scene, lever);
        scene.idle(65);
        scene.overlay().showControls(handle, Pointing.RIGHT, 30).rightClick();
        elevatorCaption(scene, handle, "After the return finishes, it can be pulled again. Each pull sends one activation to its bound mechanisms.");
        repeatLever(scene, lever);
        scene.idle(65);
        scene.world().setBlock(source, Blocks.REDSTONE_BLOCK.defaultBlockState(), false);
        leverPose(scene, lever, LeverMode.REPEATABLE, false, false, true, true);
        scene.effects().indicateRedstone(source);
        scene.overlay().showControls(handle, Pointing.RIGHT, 60).rightClick();
        caption(scene, util, "External redstone locks manual pulling and configuration. The handle stays still; its own output does not lock it.");
        scene.world().setBlock(source, Blocks.AIR.defaultBlockState(), false);
        leverPose(scene, lever, LeverMode.REPEATABLE, false, false, false, true);
        scene.overlay().showControls(handle, Pointing.RIGHT, 30).rightClick();
        elevatorCaption(scene, handle, "Remove the external power to unlock the lever. A new pull now produces another single pulse.");
        repeatLever(scene, lever);
        scene.idle(65);
    }
    public static void gate(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = start(builder, util, "soul_gate", "Gate sizes, entrance sides and opening direction");
        scene.scaleSceneView(.65f);
        BlockPos large = util.grid().at(0, 1, 3);
        Vec3 entrance = util.vector().of(3, 1.5, 5);
        gatePose(scene, large, GateAllowedSide.A, false, GateOpening.awayFrom(true));
        caption(scene, util, "Large gates are 6 by 8; small gates are 3 by 4. Placement requires every occupied cell to be clear.");
        caption(scene, util, "Your facing selects one of four gate planes, including both diagonal orientations.");
        scene.overlay().showLine(PonderPalette.GREEN, entrance, util.vector().of(3, 1.5, 3.5), 60);
        caption(scene, util, "Creative configuration selects entrance A, B or Mechanism only. The disallowed side cannot open the gate.");
        scene.overlay().showControls(entrance, Pointing.RIGHT, 60).rightClick();
        gatePose(scene, large, GateAllowedSide.A, true, GateOpening.awayFrom(true));
        caption(scene, util, "From the allowed entrance the leaves swing away from you around the outside hinges, then stay open.");
        gatePose(scene, large, GateAllowedSide.A, false, GateOpening.remote(GateAllowedSide.A));
        scene.idle(20);
        scene.overlay().showControls(entrance, Pointing.RIGHT, 60).rightClick().withItem(new ItemStack(CSMItems.SOUL_LEVER.get()));
        gatePose(scene, large, GateAllowedSide.A, true, GateOpening.remote(GateAllowedSide.A));
        caption(scene, util, "A bound lever bypasses the entrance restriction. Remote opening follows the configured side, not the distant player's position.");
        scene.world().setBlock(large, Blocks.AIR.defaultBlockState(), false);
        BlockPos small = util.grid().at(2, 1, 3);
        scene.world().setBlock(small, CSMBlocks.PARK_IRON_GATE_SMALL.get().defaultBlockState(), false);
        gatePose(scene, small, GateAllowedSide.A, false, GateOpening.awayFrom(true));
        caption(scene, util, "Church wood gates and Gothic iron gates both offer large and small sizes. This small Gothic iron gate uses the same entrance and opening rules.");
        scene.overlay().showControls(entrance, Pointing.RIGHT, 60).rightClick();
        gatePose(scene, small, GateAllowedSide.A, true, GateOpening.awayFrom(true));
        caption(scene, util, "Only Creative configuration closes a gate when its doorway is clear. Breaking a part removes the whole gate as one item.");
    }
    public static void elevator(SceneBuilder builder, SceneBuildingUtil util) {
        var scene = start(builder, util, "soul_elevator", "Configure, assemble and ride a Soul Elevator");
        scene.scaleSceneView(.85f);
        BlockPos plate = util.grid().at(3, 2, 3);
        Vec3 lowerTop = util.vector().of(3.5, 2 + 6.5 / 16, 3.5);
        Vec3 upperTop = lowerTop.add(0, 4, 0);
        Selection platform = util.select().fromTo(2, 1, 2, 4, 1, 4).add(util.select().position(plate));
        scene.overlay().showControls(lowerTop.add(-1, 0, 0), Pointing.RIGHT, 50).rightClick().withItem(AllItems.SUPER_GLUE.asStack());
        // Temporary face particles; no glue entity or bounding-box overlay.
        scene.effects().superGlue(plate.below(), Direction.UP, true);
        for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++) {
            if (x < 4) scene.effects().superGlue(util.grid().at(x, 1, z), Direction.EAST, true);
            if (z < 4) scene.effects().superGlue(util.grid().at(x, 1, z), Direction.SOUTH, true);
        }
        elevatorCaption(scene, lowerTop, "Glue a solid platform to exactly one plate. In Creative, directly right-click the unassembled plate to configure it.");
        scene.idle(85);
        elevatorCaption(scene, lowerTop, "Travel starts at zero in the center. Slide left to go down, right to go up; choose a nonzero distance and a speed.");
        scene.idle(85);
        scene.overlay().showControls(lowerTop.add(-1, 0, 0), Pointing.RIGHT, 60).rightClick().withItem(AllItems.WRENCH.asStack());
        elevatorCaption(scene, lowerTop, "Use a wrench to assemble the glued platform. Stepping on an unassembled plate never assembles it.");
        var section = scene.world().makeSectionIndependent(platform);
        scene.effects().indicateSuccess(plate);
        scene.idle(85);
        showStep(scene, lowerTop, true);
        elevatorCaption(scene, lowerTop, "Step onto the assembled plate. Its real collision surface presses down by 3/16 of a block before the platform moves.");
        scene.idle(30);
        animatePlate(scene, plate, true);
        scene.idle(4);
        travelPlatform(scene, section, 4);
        scene.idle(5);
        animatePlate(scene, plate, false);
        elevatorCaption(scene, upperTop, "At the endpoint the plate rises. The structure remains assembled; standing still does not trigger a return.");
        scene.idle(85);
        elevatorCaption(scene, upperTop, "Everyone must step off. Stepping back on triggers the return; obstacles pause movement without destroying blocks.");
        showStep(scene, upperTop, false);
        scene.idle(40);
        showStep(scene, upperTop, true);
        scene.idle(30);
        animatePlate(scene, plate, true);
        scene.idle(4);
        travelPlatform(scene, section, -4);
        scene.idle(5);
        animatePlate(scene, plate, false);
        scene.overlay().showControls(lowerTop.add(-1, 0, 0), Pointing.RIGHT, 60).rightClick().whileSneaking().withItem(AllItems.WRENCH.asStack());
        elevatorCaption(scene, lowerTop, "Sneak-use the wrench to disassemble only while idle, fully released, aligned and unobstructed.");
        scene.idle(85);
    }
    public static void groundLever(SceneBuilder builder, SceneBuildingUtil util) {
        var scene=start(builder,util,"ground_lever_installation","Ground Lever: installation and motion");
        scene.scaleSceneView(1.25f);
        BlockPos lever=util.grid().at(3,1,3);Vec3 target=Vec3.atCenterOf(lever);
        leverPose(scene,lever,LeverMode.SINGLE_USE,false,false,false,true);
        lesson(scene,target,"The Ground Lever is an additional variant. The original Soul Lever keeps its model, identity and saved state.");
        lesson(scene,target,"The broad bottom plate sits on the floor. The lower wheel and hanging housing are buried; do not raise the whole model to its lowest vertex.");
        for(var facing:Direction.Plane.HORIZONTAL) {
            scene.world().modifyBlock(lever,state->state.setValue(SoulLeverBlock.FACING,facing),false);scene.idle(25);
        }
        scene.world().modifyBlock(lever,state->state.setValue(SoulLeverBlock.FACING,Direction.NORTH),false);
        lesson(scene,target,"The stone base stays still in every facing. The source model already leans forward; no extra resting tilt is added.");
        scene.overlay().showControls(target,Pointing.RIGHT,30).rightClick();
        leverPose(scene,lever,LeverMode.SINGLE_USE,true,false,false,true);
        lesson(scene,target,"Single-Use rotates the handle and wheel around their real axle over 28 ticks, then holds with continuous strength 15.");
        resetLeverPose(scene,lever);scene.idle(SoulLeverAnimation.DURATION+2);
        leverPose(scene,lever,LeverMode.REPEATABLE,false,false,false,true);
        scene.overlay().showControls(target,Pointing.RIGHT,30).rightClick();repeatLever(scene,lever);
        lesson(scene,target,"Repeatable uses the same pivot: 10 ticks pulling and pulsing, then 10 ticks returning exactly to the original forward pose.");
        scene.world().setBlock(lever.west(),Blocks.REDSTONE_BLOCK.defaultBlockState(),false);
        leverPose(scene,lever,LeverMode.REPEATABLE,false,false,true,true);
        lesson(scene,target,"Both variants share the same redstone lock, bindings and configuration. External power locks manual pulling; own output does not self-lock.");
        scene.world().setBlock(lever.west(),Blocks.AIR.defaultBlockState(),false);
        leverPose(scene,lever,LeverMode.REPEATABLE,false,false,false,true);
    }
    public static void leverConfiguration(SceneBuilder builder, SceneBuildingUtil util) {
        var scene=start(builder,util,"lever_configuration","Wrench configuration, feedback and reset");
        scene.scaleSceneView(1.15f);
        BlockPos lever=util.grid().at(3,1,3);Vec3 target=Vec3.atCenterOf(lever);
        leverPose(scene,lever,LeverMode.SINGLE_USE,false,false,false,true);
        scene.overlay().showControls(target,Pointing.RIGHT,60).rightClick().withItem(AllItems.WRENCH.asStack());
        lesson(scene,target,"Creative players: right-click either lever with a wrench, without sneaking, to configure it. This opens the screen without pulling or rotating it.");
        lesson(scene,target,"Save and Close are at the top. Single-Use has one bottom Reset State button; Repeatable has no bottom state button or hidden keyboard focus.");
        feedbackPose(scene,lever,LeverFeedbackConfig.Kind.CUSTOM);
        lesson(scene,target,"Edit the interaction feedback and save. Saving only stores settings: the handle, lamp and bound mechanisms remain still. A server reply confirms success.");
        lesson(scene,target,"Custom feedback appears once to the player after a valid pull, even with many targets. It confirms the pull, not that an elevator has arrived.");
        scene.overlay().showControls(target,Pointing.RIGHT,30).rightClick();
        leverPose(scene,lever,LeverMode.SINGLE_USE,true,false,false,true);
        lesson(scene,target,"A pulled Single-Use lever cannot switch modes. Reset only after its animation ends, with no external lock and no unsaved edits.");
        resetLeverPose(scene,lever);scene.idle(SoulLeverAnimation.DURATION+2);
        lesson(scene,target,"Reset returns only this lever and stops its continuous output. It preserves text and bindings, and never closes gates or moves elevators.");
        feedbackPose(scene,lever,LeverFeedbackConfig.Kind.SILENT);
        leverPose(scene,lever,LeverMode.REPEATABLE,false,false,false,true);
        lesson(scene,target,"Clear the feedback and save to stay silent, including after reload. Default feedback remains localized and only reports a door when one actually opened.");
        scene.overlay().showControls(target,Pointing.RIGHT,30).rightClick();repeatLever(scene,lever);
        lesson(scene,target,"Silent mode suppresses successful-pull feedback, not lock or busy errors. Mode changes, saving, reset and automatic return never send a success message.");
        scene.world().setBlock(lever.west(),Blocks.REDSTONE_BLOCK.defaultBlockState(),false);
        leverPose(scene,lever,LeverMode.REPEATABLE,false,false,true,true);
        scene.overlay().showControls(target,Pointing.RIGHT,60).rightClick().withItem(AllItems.WRENCH.asStack());
        lesson(scene,target,"Locked or moving levers can be inspected read-only. Close offers Save, Discard or Cancel for drafts; rejected or stale settings are never shown as saved.");
        scene.world().setBlock(lever.west(),Blocks.AIR.defaultBlockState(),false);
        leverPose(scene,lever,LeverMode.REPEATABLE,false,false,false,true);
    }
    public static void elevatorRecall(SceneBuilder builder, SceneBuildingUtil util) {
        var scene=new CreateSceneBuilder(builder);
        scene.title("elevator_directional_recall","Independent upper and lower elevator calls");
        scene.configureBasePlate(0,0,9);scene.scaleSceneView(.85f);scene.showBasePlate();
        scene.world().showSection(util.select().fromTo(0,1,0,8,10,8),Direction.DOWN);scene.idle(20);
        BlockPos plate=util.grid().at(4,2,4),lowerLever=util.grid().at(1,2,4),upperLever=util.grid().at(7,6,4);
        Vec3 lowerTop=Vec3.atLowerCornerOf(plate).add(.5,6.5/16,.5),upperTop=lowerTop.add(0,4,0);
        scene.world().modifyBlockEntity(plate,SoulElevatorPlateBlockEntity.class,be->{
            var tag=be.saveWithoutMetadata(be.getLevel().registryAccess());
            tag.putInt("ElevatorSchema",1);tag.putInt("TravelOffset",-4);tag.putDouble("Speed",1);tag.putInt("OriginY",2);
            be.loadWithComponents(tag,be.getLevel().registryAccess());
        });
        Selection platform=util.select().fromTo(3,1,3,5,1,5).add(util.select().position(plate));
        var section=scene.world().makeSectionIndependent(platform);
        leverState(scene,lowerLever,LeverMode.REPEATABLE,false,false,false,true);
        leverState(scene,upperLever,LeverMode.REPEATABLE,false,false,false,true);
        sceneBinding(scene,lowerLever,plate,MechanismCommand.GO_LOWER);
        sceneBinding(scene,upperLever,plate,MechanismCommand.GO_UPPER);
        lesson(scene,lowerTop,"Bind both landing levers to this same elevator identity. Moving changes its position, not its identity; no remote chunk is force-loaded.");
        scene.overlay().showControls(Vec3.atCenterOf(lowerLever),Pointing.RIGHT,60).rightClick().withItem(AllItems.WRENCH.asStack());
        lesson(scene,Vec3.atCenterOf(lowerLever),"For each elevator row choose Up or Down. Here the lower landing lever stores Down and the upper landing lever stores Up; settings do not overwrite each other.");
        sceneBinding(scene,lowerLever,plate,MechanismCommand.LEGACY_TOGGLE);
        lesson(scene,lowerTop,"New elevator bindings default to Up. Old bindings show Legacy toggle: choose a direction, with neither direction selected until you explicitly choose.");
        scene.overlay().showControls(Vec3.atCenterOf(lowerLever),Pointing.RIGHT,40).rightClick().withItem(AllItems.WRENCH.asStack());
        sceneBinding(scene,lowerLever,plate,MechanismCommand.GO_LOWER);
        lesson(scene,lowerTop,"Up means the higher actual endpoint; Down means the lower. The origin may be either end, and the saved travel sign is unchanged.");
        lesson(scene,Vec3.atCenterOf(upperLever),"Saving direction drafts does not call the lift. Each row is independent, so one lever can call several elevators in different directions.");
        double originY=2;
        var route=new SoulElevatorConfig(-4,1);
        double upperY=Math.max(originY,route.endpointY(originY)),lowerY=Math.min(originY,route.endpointY(originY));
        scene.overlay().showControls(Vec3.atCenterOf(upperLever),Pointing.RIGHT,30).rightClick();
        recallTrip(scene,upperLever,plate,section,MechanismCommand.GO_UPPER,lowerY,lowerY,upperY);
        lesson(scene,upperTop,"Pull the upper landing lever: the plate presses, the platform travels to the higher endpoint, then the plate releases. It stays assembled.");
        scene.overlay().showControls(Vec3.atCenterOf(upperLever),Pointing.RIGHT,30).rightClick();
        recallTrip(scene,upperLever,plate,section,MechanismCommand.GO_UPPER,upperY,lowerY,upperY);
        lesson(scene,upperTop,"Calling Up again at the upper endpoint does nothing to the platform: no second press, movement or return. Same-direction running calls merge; reverse calls report Busy.");
        scene.overlay().showControls(Vec3.atCenterOf(lowerLever),Pointing.RIGHT,30).rightClick();
        recallTrip(scene,lowerLever,plate,section,MechanismCommand.GO_LOWER,upperY,lowerY,upperY);
        lesson(scene,lowerTop,"The lower landing lever recalls the platform downward. A standing rider does not permanently block a new remote call once the plate has fully released.");
        showStep(scene,lowerTop,true);animatePlate(scene,plate,true);scene.idle(4);
        travelPlatform(scene,section,upperY-lowerY);scene.idle(5);animatePlate(scene,plate,false);
        lesson(scene,upperTop,"Stepping on the plate still toggles between endpoints. Step off before another manual ride; directional lever calls never rewrite the elevator travel setting.");
        lesson(scene,upperTop,"Unloaded calls retain the direction and activation identity. They run after loading without duplicate pulses; already-at-target requests are consumed without movement.");
    }
    public static void gateConfiguration(SceneBuilder builder, SceneBuildingUtil util) {
        var scene=start(builder,util,"gate_wrench_configuration","Configure a gate from its visible parts");
        scene.scaleSceneView(.65f);
        BlockPos master=util.grid().at(0,1,3);Vec3 entrance=util.vector().of(3,1.5,5);
        gatePose(scene,master,GateAllowedSide.A,false,GateOpening.remote(GateAllowedSide.A));
        scene.overlay().showControls(util.vector().of(5.5,6.5,3.5),Pointing.RIGHT,60).rightClick().withItem(AllItems.WRENCH.asStack());
        lesson(scene,util.vector().of(3,5,3.5),"Creative players can wrench-right-click any valid gate part, including high parts. This opens one gate configuration without opening, rotating or dismantling it.");
        lesson(scene,entrance,"Choose the named entrance side A or B, or Mechanism only, and Open or Closed. The screen explains which world-facing side A and B refer to.");
        scene.overlay().showControls(entrance,Pointing.RIGHT,30).rightClick();
        gatePose(scene,master,GateAllowedSide.A,true,GateOpening.awayFrom(true));
        lesson(scene,entrance,"Normal empty-hand use from the allowed side still swings both leaves away from the player. Binding with a lever item keeps its original meaning.");
        scene.overlay().showControls(util.vector().of(-.3,3.5,1.9),Pointing.RIGHT,60).rightClick().withItem(AllItems.WRENCH.asStack());
        lesson(scene,util.vector().of(.5,3.5,3.5),"An open gate is configured by aiming at its visible leaf. You never need to guess an invisible master; distance is checked from the actual valid hit.");
        gatePose(scene,master,GateAllowedSide.A,false,GateOpening.remote(GateAllowedSide.A));
        lesson(scene,entrance,"Creative configuration may close a clear doorway. A removed or replaced target, lost permission or stale screen revision rejects later edits.");
        scene.world().setBlock(master,Blocks.AIR.defaultBlockState(),false);
        BlockPos small=util.grid().at(2,1,3);
        scene.world().setBlock(small,CSMBlocks.PARK_IRON_GATE_SMALL.get().defaultBlockState(),false);
        gatePose(scene,small,GateAllowedSide.A,false,GateOpening.remote(GateAllowedSide.A));
        scene.overlay().showControls(Vec3.atCenterOf(small),Pointing.RIGHT,60).rightClick().withItem(AllItems.WRENCH.asStack());
        lesson(scene,Vec3.atCenterOf(small),"The same wrench rule covers wood and iron, both sizes and all four orientations. Survival and Adventure cannot configure; rejected wrench use never opens a gate or pulls a lever.");
    }
    private static void lesson(CreateSceneBuilder scene,Vec3 target,String text) {
        scene.overlay().showText(120).text(text).pointAt(target).placeNearTarget().attachKeyFrame();scene.idle(125);
    }
    private static void feedbackPose(CreateSceneBuilder scene,BlockPos pos,LeverFeedbackConfig.Kind kind) {
        scene.world().modifyBlockEntity(pos,SoulLeverBlockEntity.class,be->{
            var tag=be.saveWithoutMetadata(be.getLevel().registryAccess());
            var feedback=kind==LeverFeedbackConfig.Kind.SILENT?LeverFeedbackConfig.SILENT:
                new LeverFeedbackConfig(kind,Component.translatable("create_souls_mechanisms.ponder.example_feedback").getString());
            tag.put("Feedback",feedback.save());tag.putLong("ConfigRevision",tag.getLong("ConfigRevision")+1);
            be.loadWithComponents(tag,be.getLevel().registryAccess());
        });
    }
    private static void sceneBinding(CreateSceneBuilder scene,BlockPos lever,BlockPos plate,MechanismCommand command) {
        scene.world().modifyBlockEntity(lever,SoulLeverBlockEntity.class,be->{
            if(be.getLevel().getBlockEntity(plate) instanceof SoulElevatorPlateBlockEntity target) {
                var binding=new BoundMechanismTarget(target.mechanismId(),be.getLevel().dimension().location().toString(),plate,command);
                var tag=be.saveWithoutMetadata(be.getLevel().registryAccess());
                tag.put("Bindings",LeverBindings.CODEC.encodeStart(NbtOps.INSTANCE,new LeverBindings(java.util.List.of(binding))).getOrThrow());
                be.loadWithComponents(tag,be.getLevel().registryAccess());
            }
        });
    }
    private static void resetLeverPose(CreateSceneBuilder scene,BlockPos pos) {
        leverPose(scene,pos,LeverMode.SINGLE_USE,false,false,false,true);
        scene.world().modifyBlockEntity(pos,SoulLeverBlockEntity.class,be->{
            var tag=be.saveWithoutMetadata(be.getLevel().registryAccess());tag.putFloat("AnimationFrom",1);
            be.loadWithComponents(tag,be.getLevel().registryAccess());
        });
    }
    private static void recallTrip(CreateSceneBuilder scene,BlockPos lever,BlockPos plate,ElementLink<WorldSectionElement> section,
                                   MechanismCommand command,double currentY,double lowerY,double upperY) {
        double targetY=command==MechanismCommand.GO_UPPER?upperY:lowerY;
        leverState(scene,lever,LeverMode.REPEATABLE,true,true,false,true);
        if(Math.abs(targetY-currentY)<1e-6) {
            scene.idle(SoulLeverAnimation.PULSE_TICKS);
            leverState(scene,lever,LeverMode.REPEATABLE,false,true,false,false);
            scene.idle(SoulLeverAnimation.RETURN_TICKS);
        } else {
            animatePlate(scene,plate,true);scene.idle(4);
            leverState(scene,lever,LeverMode.REPEATABLE,false,true,false,false);
            travelPlatform(scene,section,targetY-currentY);scene.idle(5);animatePlate(scene,plate,false);
        }
        leverState(scene,lever,LeverMode.REPEATABLE,false,false,false,true);
    }
    private static void elevatorCaption(CreateSceneBuilder scene, Vec3 target, String text) {
        scene.overlay().showText(80).text(text).pointAt(target).placeNearTarget().attachKeyFrame();
    }
    private static void showStep(CreateSceneBuilder scene, Vec3 top, boolean entering) {
        Vec3 landing = top.add(-2, -6.5 / 16, 0);
        scene.overlay().showLine(PonderPalette.GREEN, entering ? landing : top, entering ? top : landing, 20);
        scene.overlay().showControls(landing, Pointing.DOWN, 20).withItem(new ItemStack(Items.LEATHER_BOOTS));
    }
    private static void animatePlate(CreateSceneBuilder scene, BlockPos plate, boolean pressing) {
        for (int step = 1; step <= 3; step++) {
            int depth = pressing ? step : 3 - step;
            scene.world().modifyBlock(plate, state -> state.setValue(SoulElevatorPlateBlock.PRESS_DEPTH, depth), false);
            scene.idle(pressing ? 2 : step == 3 ? 2 : 3);
        }
    }
    private static void travelPlatform(CreateSceneBuilder scene, ElementLink<WorldSectionElement> section, double distance) {
        scene.world().moveSection(section, new Vec3(0, distance, 0), 80);
        scene.idle(80);
    }
    private static void leverPose(CreateSceneBuilder scene, BlockPos pos, LeverMode mode, boolean output,
                                  boolean repeating, boolean locked, boolean restartAnimation) {
        leverState(scene,pos,mode,output,repeating,locked,restartAnimation);
        // Keep the full forward/back sweep clear at Ponder's default 145-degree view.
        scene.world().setBlock(pos.east(), Blocks.REDSTONE_WIRE.defaultBlockState()
            .setValue(RedStoneWireBlock.EAST, RedstoneSide.SIDE).setValue(RedStoneWireBlock.WEST, RedstoneSide.SIDE)
            .setValue(RedStoneWireBlock.POWER, output ? 15 : 0), false);
        scene.world().setBlock(pos.east(2), Blocks.REDSTONE_LAMP.defaultBlockState().setValue(RedstoneLampBlock.LIT, output), false);
    }
    private static void leverState(CreateSceneBuilder scene, BlockPos pos, LeverMode mode, boolean output,
                                  boolean repeating, boolean locked, boolean restartAnimation) {
        scene.world().modifyBlock(pos, state -> state.setValue(SoulLeverBlock.POWERED, output), false);
        scene.world().modifyBlockEntity(pos, SoulLeverBlockEntity.class, be -> {
            var tag = be.saveWithoutMetadata(be.getLevel().registryAccess());
            tag.putInt("LeverSchema", 2); tag.putInt("Mode", mode.ordinal());
            tag.putBoolean("Activated", output); tag.putBoolean("RepeatRunning", repeating); tag.putBoolean("ExternalPower", locked);
            if (restartAnimation) {
                long now = be.getLevel().getGameTime();
                tag.putLong("AnimationStart", now); tag.putFloat("AnimationFrom", 0); tag.putLong("RepeatCycleStart", now);
            }
            be.loadWithComponents(tag, be.getLevel().registryAccess());
        });
    }
    private static void repeatLever(CreateSceneBuilder scene, BlockPos pos) {
        leverPose(scene, pos, LeverMode.REPEATABLE, true, true, false, true);
        scene.effects().indicateRedstone(pos);
        scene.idle(SoulLeverAnimation.PULSE_TICKS);
        leverPose(scene, pos, LeverMode.REPEATABLE, false, true, false, false);
        scene.idle(SoulLeverAnimation.RETURN_TICKS);
        leverPose(scene, pos, LeverMode.REPEATABLE, false, false, false, true);
    }
    private static void gatePose(CreateSceneBuilder scene, BlockPos pos, GateAllowedSide side, boolean open, int direction) {
        scene.world().modifyBlockEntity(pos, SoulGateBlockEntity.class, be -> {
            var tag = be.saveWithoutMetadata(be.getLevel().registryAccess());
            if (be.getBlockState().getBlock() instanceof SoulGateMasterBlock master) {
                tag.putInt("Variant", master.defaultVariant().ordinal()); tag.putInt("Size", master.defaultSize().ordinal());
            }
            tag.putInt("AllowedSide", side.ordinal()); tag.putInt("OpeningSign", direction);
            tag.putInt("GateState", (open ? GateState.OPENING : GateState.CLOSED).ordinal());
            tag.putLong("StartedAt", be.getLevel().getGameTime());
            be.loadWithComponents(tag, be.getLevel().registryAccess());
        });
    }
}
