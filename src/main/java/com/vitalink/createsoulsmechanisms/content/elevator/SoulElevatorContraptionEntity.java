package com.vitalink.createsoulsmechanisms.content.elevator;

import java.util.List;
import java.util.UUID;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.logging.LogUtils;
import com.simibubi.create.content.contraptions.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.BindingService;
import com.vitalink.createsoulsmechanisms.registry.CSMEntityTypes;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.*;
import net.neoforged.api.distmarker.*;

public final class SoulElevatorContraptionEntity extends AbstractContraptionEntity implements SoulMechanismTarget {
    private static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(SoulElevatorContraptionEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> STARTED = SynchedEntityData.defineId(SoulElevatorContraptionEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Float> SYNC_Y = SynchedEntityData.defineId(SoulElevatorContraptionEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> VELOCITY = SynchedEntityData.defineId(SoulElevatorContraptionEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> TARGET = SynchedEntityData.defineId(SoulElevatorContraptionEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DEPTH = SynchedEntityData.defineId(SoulElevatorContraptionEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> BRAKE_LIMIT = SynchedEntityData.defineId(SoulElevatorContraptionEntity.class, EntityDataSerializers.FLOAT);
    private double brakeDeceleration = .01, brakeLimitY;
    private UUID mechanismId = UUID.randomUUID();
    private UUID lastActivation;
    private SoulElevatorState state = SoulElevatorState.IDLE_ORIGIN;
    private final SoulElevatorPressController press = new SoulElevatorPressController();
    private long stateStarted;
    private double originY, targetY, velocityY;
    private int travelOffset = -8;
    private double speed = 1, acceleration = .01;
    private double clientOffset;
    private int pressDepth, safetyDelay;
    private boolean resumeMotionPending;
    private String stalledReason = "";
    public SoulElevatorContraptionEntity(EntityType<?> type, Level level) { super(type, level); }
    public static SoulElevatorContraptionEntity create(ServerLevel level, SoulElevatorContraption contraption, SoulElevatorPlateBlockEntity be) {
        var entity = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), level);
        entity.mechanismId = be.mechanismId(); entity.originY = be.originY(); entity.travelOffset = be.config().travelOffset();
        entity.lastActivation = be.lastActivationId();
        entity.speed = be.config().speed(); entity.targetY = be.getBlockPos().getY();
        entity.setContraption(contraption);
        entity.setPos(be.getBlockPos().getX(), be.getBlockPos().getY(), be.getBlockPos().getZ());
        entity.changeState(entity.idleState()); entity.syncMotion(); return entity;
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STATE, 0); builder.define(STARTED, 0L); builder.define(SYNC_Y, 0f);
        builder.define(VELOCITY, 0f); builder.define(TARGET, 0f); builder.define(DEPTH, 0); builder.define(BRAKE_LIMIT, 0f);
    }
    public UUID mechanismId() { return mechanismId; }
    public SoulElevatorState state() { return state; }
    public SoulElevatorConfig config() { return new SoulElevatorConfig(travelOffset, speed); }
    public double originY() { return originY; }
    public double endpointY() { return originY - travelOffset; }
    public double targetY() { return targetY; }
    public double velocityY() { return velocityY; }
    /** Velocity published to client prediction, including a zero during recovery. */
    public double synchronizedVelocity() { return entityData.get(VELOCITY); }
    public int pressDepth() { return pressDepth; }
    public BlockPos plateLocalPos() { return ((SoulElevatorContraption)contraption).plateLocalPos; }
    public float pressProgress(float partialTick) {
        float age = (float)(level().getGameTime() - stateStarted) + partialTick;
        return switch (state) {
            case PRESSING -> SoulElevatorPressController.smooth(age / 6);
            case RELEASING -> 1 - SoulElevatorPressController.smooth(age / 8);
            case PRE_MOVE_DELAY, MOVING_UP, MOVING_DOWN, BRAKING, ARRIVAL_HOLD, STALLED -> 1;
            default -> 0;
        };
    }
    @Override protected void tickContraption() {
        if (!(contraption instanceof SoulElevatorContraption)) return;
        tickActors();
        if (level().isClientSide) { tickClientMotion(); return; }
        if (tickCount % 20 == 0) BindingService.registerDynamic((ServerLevel)level(), this, this);
        if (safetyDelay > 0) {
            resumeMotionPending = true;
            safetyDelay--;
            stateStarted++;
            entityData.set(STARTED, stateStarted);
            setContraptionMotion(Vec3.ZERO);
            if (safetyDelay == 0 || tickCount % 3 == 0) syncMotion();
            // This tick is still physically frozen even when the countdown just reached zero.
            entityData.set(VELOCITY, 0f);
            return;
        }
        List<Player> standing = standingPlayers();
        boolean edge = press.observe(!standing.isEmpty());
        if (edge && state.idle()) trigger();
        long elapsed = level().getGameTime() - stateStarted;
        switch (state) {
            case PRESSING -> {
                changeDepth(Math.clamp((int)Math.floor(pressProgress(0) * 3 + .001), 0, 3), standing);
                if (elapsed >= 6) { changeDepth(3, standing); changeState(SoulElevatorState.PRE_MOVE_DELAY); }
            }
            case PRE_MOVE_DELAY -> { if (elapsed >= 4) changeState(targetY > getY() ? SoulElevatorState.MOVING_UP : SoulElevatorState.MOVING_DOWN); }
            case MOVING_UP, MOVING_DOWN -> moveTowardTarget();
            case BRAKING -> brakeForReversal();
            case ARRIVAL_HOLD -> { if (elapsed >= 5) changeState(SoulElevatorState.RELEASING); }
            case RELEASING -> {
                int depth = Math.clamp((int)Math.ceil(pressProgress(0) * 3 - .001), 0, 3);
                if (!changeDepth(depth, standing)) { stateStarted++; entityData.set(STARTED, stateStarted); }
                else if (elapsed >= 8) { changeDepth(0, standing); changeState(SoulElevatorState.WAIT_FOR_CLEAR); }
            }
            case WAIT_FOR_CLEAR -> { if (standing.isEmpty()) changeState(idleState()); }
            case STALLED -> { if (tickCount % 20 == 0) moveTowardTarget(); }
            default -> setContraptionMotion(Vec3.ZERO);
        }
        if (resumeMotionPending || state == SoulElevatorState.BRAKING || state.moving() && tickCount % 3 == 0) syncMotion();
        resumeMotionPending = false;
    }
    private SoulElevatorState idleState() {
        if (Math.abs(getY() - originY) < 1.0 / 128) return SoulElevatorState.IDLE_ORIGIN;
        if (Math.abs(getY() - endpointY()) < 1.0 / 128)
            return endpointY() > originY ? SoulElevatorState.IDLE_UPPER : SoulElevatorState.IDLE_LOWER;
        return SoulElevatorState.IDLE_ORIGIN;
    }
    private void trigger() {
        if (travelOffset == 0) return;
        triggerTo(Math.abs(getY() - endpointY()) < 1.0 / 128 ? originY : endpointY());
    }
    private void triggerTo(double destination) {
        targetY = destination;
        press.lock(); changeState(SoulElevatorState.PRESSING);
    }
    @Override public MechanismActivationResult activate(MechanismActivationContext context) {
        if (level().isClientSide || isRemoved() || travelOffset == 0) return MechanismActivationResult.INVALID;
        if (context.activationId().equals(lastActivation)) return MechanismActivationResult.ALREADY_ACTIVE;
        // A restored trip can accept its latest destination while physical motion remains frozen.
        if (safetyDelay > 0 && (!context.command().directional() || !(state.moving() || state == SoulElevatorState.STALLED)))
            return context.command().directional() ? MechanismActivationResult.QUEUED : MechanismActivationResult.BUSY;
        if (!context.command().directional()) {
            if (!state.idle() || press.locked()) return MechanismActivationResult.BUSY;
            rememberActivation(context); trigger(); return MechanismActivationResult.ACTIVATED;
        }
        double destination = context.command().destination(originY, endpointY());
        if ((state.idle() || state == SoulElevatorState.WAIT_FOR_CLEAR) && pressDepth == 0 && velocityY == 0) {
            rememberActivation(context);
            if (Math.abs(getY() - destination) < 1.0 / 128) return MechanismActivationResult.ALREADY_AT_TARGET;
            // WAIT_FOR_CLEAR is a sensor latch, not an actuator safety lock.
            // The normal downpress, clearance and collision flow still runs.
            triggerTo(destination); return MechanismActivationResult.ACTIVATED;
        }
        if ((state == SoulElevatorState.PRESSING || state == SoulElevatorState.PRE_MOVE_DELAY
            || state.moving() || state == SoulElevatorState.STALLED) && Math.abs(targetY - destination) < 1.0 / 128) {
            rememberActivation(context); return MechanismActivationResult.MERGED;
        }
        if (state.moving() || state == SoulElevatorState.STALLED) {
            if (state != SoulElevatorState.BRAKING) {
                brakeLimitY = targetY;
                brakeDeceleration = SoulElevatorMotionController.brakingDeceleration(velocityY, acceleration);
            }
            targetY = destination;
            rememberActivation(context);
            if (state != SoulElevatorState.BRAKING) changeState(SoulElevatorState.BRAKING);
            else syncMotion();
            return MechanismActivationResult.ACTIVATED;
        }
        return MechanismActivationResult.BUSY;
    }
    private void rememberActivation(MechanismActivationContext context) {
        lastActivation = context.activationId(); updateCapturedConfiguration();
    }
    public List<Player> standingPlayers() {
        BlockPos local = plateLocalPos();
        double top = 6.5 / 16 - pressDepth / 16d;
        Vec3 center = toGlobalVector(Vec3.atLowerCornerOf(local).add(.5, top, .5), 1);
        AABB detection = new AABB(center.x - .6, center.y - .12, center.z - .6, center.x + .6, center.y + .32, center.z + .6);
        return level().getEntitiesOfClass(Player.class, detection, player -> {
            if (!player.isAlive() || player.isSpectator() || player.noPhysics || player.getAbilities().flying) return false;
            Vec3 foot = toLocalVector(player.position(), 1).subtract(Vec3.atLowerCornerOf(local));
            double dx = foot.x - .5, dz = foot.z - .5;
            return dx * dx + dz * dz <= .47 * .47 && Math.abs(foot.y - top) <= .13;
        });
    }
    private boolean changeDepth(int depth, List<Player> standing) {
        if (depth == pressDepth) return true;
        double delta = (pressDepth - depth) / 16d;
        if (delta > 0 && standing.stream().anyMatch(p -> !level().noCollision(p, p.getBoundingBox().move(0, delta, 0)))) return false;
        var c = (SoulElevatorContraption)contraption;
        StructureBlockInfo old = c.getBlocks().get(plateLocalPos());
        var info = new StructureBlockInfo(old.pos(), old.state().setValue(SoulElevatorPlateBlock.PRESS_DEPTH, depth), old.nbt());
        c.updatePlateSnapshot(info); setBlock(plateLocalPos(), info); c.clearCollisionCaches();
        pressDepth = depth; entityData.set(DEPTH, depth);
        for (Player player : standing) {
            player.move(MoverType.SELF, new Vec3(0, delta, 0));
            player.fallDistance = 0;
        }
        return true;
    }
    private void brakeForReversal() {
        if (velocityY == 0) {
            // Keep a complete stationary tick between the final braking step and acceleration.
            setContraptionMotion(Vec3.ZERO);
            changeState(targetY > getY() ? SoulElevatorState.MOVING_UP : SoulElevatorState.MOVING_DOWN);
            return;
        }
        var step = SoulElevatorMotionController.brake(velocityY, brakeDeceleration, brakeLimitY - getY());
        setContraptionMotion(new Vec3(0, step.movement(), 0));
        if (ContraptionCollider.collideBlocks(this) || isStalled()) {
            // A blocked braking step stops here. The reverse step must pass the same collision checks.
            velocityY = 0;
            setContraptionMotion(Vec3.ZERO);
            syncMotion();
            return;
        }
        move(0, step.movement(), 0);
        velocityY = step.velocity();
        syncMotion();
    }
    private void moveTowardTarget() {
        double remaining = targetY - getY();
        boolean arriving = Math.abs(remaining) < 1.0 / 128;
        // Even the last sub-pixel correction must respect terrain and actor safety.
        velocityY = arriving ? remaining : SoulElevatorMotionController.nextVelocity(remaining, velocityY, speed, acceleration);
        setContraptionMotion(new Vec3(0, velocityY, 0));
        if (ContraptionCollider.collideBlocks(this) || isStalled()) {
            velocityY = 0; setContraptionMotion(Vec3.ZERO);
            if (state != SoulElevatorState.STALLED) {
                stalledReason = "terrain_or_actor";
                LogUtils.getLogger().warn("Soul elevator {} stalled at {}", mechanismId, blockPosition());
                for (Player player : level().getEntitiesOfClass(Player.class, getBoundingBox().inflate(8)))
                    player.displayClientMessage(Component.translatable("create_souls_mechanisms.elevator.stalled"), true);
                changeState(SoulElevatorState.STALLED);
            }
            return;
        }
        if (arriving) {
            move(0, remaining, 0); velocityY = 0; setContraptionMotion(Vec3.ZERO); press.lock();
            stalledReason = "";
            changeState(SoulElevatorState.ARRIVAL_HOLD); return;
        }
        if (state == SoulElevatorState.STALLED) {
            stalledReason = ""; changeState(remaining > 0 ? SoulElevatorState.MOVING_UP : SoulElevatorState.MOVING_DOWN);
        }
        move(0, velocityY, 0);
    }
    private void changeState(SoulElevatorState next) {
        state = next; stateStarted = level().getGameTime();
        entityData.set(STATE, state.ordinal()); entityData.set(STARTED, stateStarted); syncMotion();
    }
    private void syncMotion() {
        entityData.set(SYNC_Y, (float)getY(), true);
        entityData.set(VELOCITY, safetyDelay > 0 ? 0f : (float)velocityY);
        entityData.set(TARGET, (float)targetY);
        entityData.set(BRAKE_LIMIT, (float)brakeLimitY);
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!level().isClientSide) return;
        if (key.equals(SYNC_Y)) clientOffset = entityData.get(SYNC_Y) - getY();
        if (key.equals(STATE)) state = SoulElevatorState.values()[Math.clamp(entityData.get(STATE), 0, SoulElevatorState.values().length - 1)];
        if (key.equals(STARTED)) stateStarted = entityData.get(STARTED);
        if (key.equals(DEPTH)) pressDepth = entityData.get(DEPTH);
    }
    private void tickClientMotion() {
        velocityY = synchronizedVelocity(); targetY = entityData.get(TARGET);
        double movement = (state.moving() ? velocityY : 0) + clientOffset / 2;
        double limitY = state == SoulElevatorState.BRAKING ? entityData.get(BRAKE_LIMIT) : targetY;
        if (state.moving() && Math.signum(limitY - getY()) == Math.signum(movement))
            movement = Math.copySign(Math.min(Math.abs(movement), Math.abs(limitY - getY())), movement);
        if (state == SoulElevatorState.BRAKING && velocityY != 0
            && Math.signum(limitY - getY()) != Math.signum(velocityY)) movement = clientOffset / 2;
        clientOffset *= .5; setContraptionMotion(new Vec3(0, movement, 0)); move(0, movement, 0);
    }
    public boolean safelyDisassemble() {
        if (level().isClientSide || !state.idle() || velocityY != 0 || pressDepth != 0 || Math.abs(getY() - Math.rint(getY())) > 1e-6) return false;
        StructureTransform transform = makeStructureTransform();
        for (StructureBlockInfo info : contraption.getBlocks().values()) {
            BlockPos pos = transform.apply(info.pos());
            if (!level().isLoaded(pos) || level().isOutsideBuildHeight(pos) || !level().getBlockState(pos).canBeReplaced()) return false;
        }
        BlockPos plate = transform.apply(plateLocalPos());
        super.disassemble();
        if (level().getBlockEntity(plate) instanceof SoulElevatorPlateBlockEntity be)
            BindingService.registerStatic((ServerLevel)level(), be, plate);
        return true;
    }
    @Override public void disassemble() { safelyDisassemble(); }
    @Override public void remove(RemovalReason reason) {
        if (reason.shouldDestroy() && !isRemoved() && level() instanceof ServerLevel server
            && (contraption == null || !contraption.disassembled))
            BindingService.invalidate(server, mechanismId);
        super.remove(reason);
    }
    @Override protected void writeAdditional(CompoundTag tag, HolderLookup.Provider registries, boolean spawnPacket) {
        super.writeAdditional(tag, registries, spawnPacket);
        tag.putUUID("MechanismId", mechanismId); tag.putString("SoulState", state.name()); tag.putLong("StateStarted", stateStarted);
        if (lastActivation != null) tag.putUUID("LastActivation", lastActivation);
        tag.putLong("StateElapsed", Math.max(0, level().getGameTime() - stateStarted));
        tag.putDouble("OriginY", originY); SoulElevatorData.writeConfig(tag, config());
        tag.putDouble("TargetY", targetY);
        // Disk retains the resume velocity; clients joining during recovery see zero.
        tag.putDouble("VelocityY", spawnPacket && safetyDelay > 0 ? 0 : velocityY);
        tag.putDouble("Acceleration", acceleration);
        tag.putDouble("BrakeDeceleration", brakeDeceleration); tag.putDouble("BrakeLimitY", brakeLimitY);
        tag.putLong("PlateLocalPos", plateLocalPos().asLong()); tag.putBoolean("RearmLock", press.locked()); tag.putInt("PressDepth", pressDepth);
        tag.putString("StalledReason", stalledReason);
    }
    @Override protected void readAdditional(CompoundTag tag, boolean spawnData) {
        super.readAdditional(tag, spawnData);
        if (tag.hasUUID("MechanismId")) mechanismId = tag.getUUID("MechanismId");
        lastActivation = tag.hasUUID("LastActivation") ? tag.getUUID("LastActivation") : null;
        try { state = SoulElevatorState.valueOf(tag.getString("SoulState")); } catch (IllegalArgumentException ex) { state = SoulElevatorState.STALLED; }
        stateStarted = spawnData ? tag.getLong("StateStarted") : level().getGameTime() - tag.getLong("StateElapsed");
        originY = tag.contains("OriginY") && Double.isFinite(tag.getDouble("OriginY")) ? tag.getDouble("OriginY") : getY();
        SoulElevatorConfig restoredConfig = SoulElevatorData.readDynamic(tag, originY, state);
        travelOffset = restoredConfig.travelOffset(); speed = restoredConfig.speed();
        // Keep a legacy in-flight target even when its current position is outside
        // the newly selected pair. Only the next activation adopts the new pair.
        targetY = tag.getDouble("TargetY"); velocityY = tag.getDouble("VelocityY");
        if (!Double.isFinite(targetY) || !Double.isFinite(velocityY)) {
            targetY = getY(); velocityY = 0; state = SoulElevatorState.STALLED;
        }
        acceleration = tag.getDouble("Acceleration");
        acceleration = Double.isFinite(acceleration) ? Math.clamp(acceleration, .001, .05) : .01;
        brakeDeceleration = tag.getDouble("BrakeDeceleration");
        if (!Double.isFinite(brakeDeceleration) || brakeDeceleration < .001)
            brakeDeceleration = SoulElevatorMotionController.brakingDeceleration(velocityY, acceleration);
        brakeLimitY = tag.contains("BrakeLimitY") ? tag.getDouble("BrakeLimitY") : getY();
        if (!Double.isFinite(brakeLimitY)) brakeLimitY = getY();
        press.restoreLock(tag.getBoolean("RearmLock"));
        pressDepth = Math.clamp(tag.getInt("PressDepth"), 0, 3); stalledReason = tag.getString("StalledReason");
        updateCapturedConfiguration();
        if (!spawnData) safetyDelay = 10;
        entityData.set(STATE, state.ordinal()); entityData.set(STARTED, stateStarted); entityData.set(DEPTH, pressDepth); syncMotion();
    }
    private void updateCapturedConfiguration() {
        if (!(contraption instanceof SoulElevatorContraption elevator)) return;
        StructureBlockInfo info = elevator.getBlocks().get(elevator.plateLocalPos);
        if (info == null) return;
        CompoundTag plateData = info.nbt() == null ? new CompoundTag() : info.nbt().copy();
        plateData.putUUID("MechanismId", mechanismId);
        if (lastActivation != null) plateData.putUUID("LastActivation", lastActivation);
        plateData.putInt("OriginY", (int)Math.rint(originY));
        SoulElevatorData.writeConfig(plateData, config());
        // Other blocks, mounted storage and captured glue remain Create-owned.
        elevator.updatePlateSnapshot(new StructureBlockInfo(info.pos(), info.state(), plateData));
    }
    @Override public Vec3 applyRotation(Vec3 vector, float partialTicks) { return vector; }
    @Override public Vec3 reverseRotation(Vec3 vector, float partialTicks) { return vector; }
    @Override protected StructureTransform makeStructureTransform() { return new StructureTransform(BlockPos.containing(getAnchorVec().add(.5, .5, .5)), 0, 0, 0); }
    @Override protected float getStalledAngle() { return getYawOffset(); }
    @Override protected void handleStallInformation(double x, double y, double z, float angle) { clientOffset = y - getY(); }
    @Override public ContraptionRotationState getRotationState() { return ContraptionRotationState.NONE; }
    @Override @OnlyIn(Dist.CLIENT) public void applyLocalTransforms(PoseStack pose, float partialTicks) { pose.mulPose(Axis.YP.rotationDegrees(getYawOffset())); }
    @Override @OnlyIn(Dist.CLIENT) public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) { clientOffset = y - getY(); }
    @Override @OnlyIn(Dist.CLIENT) protected void handleBlockChange(BlockPos pos, BlockState newState) {
        super.handleBlockChange(pos, newState);
        if (contraption instanceof SoulElevatorContraption c && pos.equals(c.plateLocalPos)) {
            c.updatePlateSnapshot(c.getBlocks().get(pos)); c.clearCollisionCaches();
        }
    }
}
