package com.vitalink.createsoulsmechanisms.content.lever;

import java.util.List;
import java.util.UUID;
import java.util.Map;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.LeverBindings;
import com.vitalink.createsoulsmechanisms.mechanism.binding.BoundMechanismTarget;
import com.vitalink.createsoulsmechanisms.mechanism.binding.BindingService;
import com.vitalink.createsoulsmechanisms.mechanism.config.ConfigResult;
import com.vitalink.createsoulsmechanisms.registry.CSMBlockEntities;
import com.vitalink.createsoulsmechanisms.registry.CSMDataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

public class SoulLeverBlockEntity extends SmartBlockEntity implements SoulMechanismController {
    private static final BehaviourType<CreativeScrollValueBehaviour> STATE_SETTING = new BehaviourType<>();
    private LeverBindings bindings = LeverBindings.EMPTY;
    private boolean activated;
    private LeverMode mode = LeverMode.SINGLE_USE;
    private boolean repeatRunning;
    private long repeatCycleStart;
    private boolean externallyPowered;
    private boolean redstoneDirty = true;
    private long animationStart;
    private float animationFrom;
    private UUID mechanismId = UUID.randomUUID();
    private CreativeScrollValueBehaviour setting;
    private LeverFeedbackConfig feedback = LeverFeedbackConfig.DEFAULT;
    private long configRevision;

    public SoulLeverBlockEntity(BlockPos pos, BlockState state) { super(CSMBlockEntities.LEVER.get(), pos, state); }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        setting = new CreativeScrollValueBehaviour(this, STATE_SETTING, "lever_state", 0, 1, .5,
            value -> { if (setting != null) setting.value = activated ? 1 : 0; });
        behaviours.add(setting);
    }
    public UUID mechanismId() { return mechanismId; }
    @Override public LeverBindings bindings() { return bindings; }
    public void setBindings(LeverBindings value) {
        if (bindings.equals(value)) return;
        bindings = value; configRevision++; setChanged(); sendData();
    }
    /** Only BlockItem placement calls this; world reload and Create unmount retain identity. */
    void onPlacedFromItem() {
        mechanismId = UUID.randomUUID();
        setChanged(); sendData();
    }
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        // Consuming this component keeps BlockEntity's opaque component map from retaining
        // the original item command. Missing components preserve legacy custom-NBT bindings.
        bindings = input.getOrDefault(CSMDataComponents.LEVER_BINDINGS.get(), bindings);
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        // Also overrides stale opaque components from old saved BEs, on either side.
        builder.set(CSMDataComponents.LEVER_BINDINGS.get(), bindings);
    }
    @Override public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        // Ctrl-pick/saveToItem carry bindings only in their editable item component.
        // Clearing that component must not resurrect a second copy from BLOCK_ENTITY_DATA.
        tag.remove("Bindings");
    }
    public LeverFeedbackConfig feedback() { return feedback; }
    public long configRevision() { return configRevision; }
    public boolean isActivated() { return activated; }
    public LeverMode mode() { return mode; }
    public boolean isExternallyPowered() { return externallyPowered; }
    public boolean isLocked() { return externallyPowered; }
    public boolean isBusy() {
        if (mode == LeverMode.REPEATABLE) return repeatRunning;
        return level != null && level.getGameTime() - animationStart < SoulLeverAnimation.DURATION
            && Math.abs(animationFrom - (activated ? 1 : 0)) > .0001f;
    }
    public void requestRedstoneCheck() { redstoneDirty = true; }
    private boolean refreshExternalPower() {
        if (!(level instanceof ServerLevel server)) return externallyPowered;
        boolean input = LeverRedstoneInput.isPowered(server, worldPosition);
        redstoneDirty = false;
        if (input != externallyPowered) {
            externallyPowered = input; setChanged(); sendData();
        }
        return input;
    }
    private boolean rejectManualChange(ServerPlayer player) {
        if (refreshExternalPower()) {
            player.displayClientMessage(Component.translatable("create_souls_mechanisms.lever.locked"), true); return true;
        }
        if (isBusy()) {
            player.displayClientMessage(Component.translatable("create_souls_mechanisms.lever.busy"), true); return true;
        }
        return false;
    }
    public boolean activate(ServerPlayer player) {
        if (!(level instanceof ServerLevel) || isRemoved() || rejectManualChange(player)) return false;
        if (activated) {
            player.displayClientMessage(Component.translatable("create_souls_mechanisms.already_activated"), true);
            return false;
        }
        setActivated(true, player); return true;
    }
    private boolean mayConfigure(ServerPlayer player) {
        return level instanceof ServerLevel && player.serverLevel() == level && !isRemoved()
            && level.hasChunkAt(worldPosition) && level.getBlockEntity(worldPosition) == this
            && player.isAlive() && player.isCreative() && !player.isSpectator() && !player.hasDisconnected()
            && getBlockState().getShape(level, worldPosition, net.minecraft.world.phys.shapes.CollisionContext.of(player))
                .toAabbs().stream().map(box -> box.move(worldPosition)).anyMatch(box -> {
                    var eye = player.getEyePosition();
                    var closest = new net.minecraft.world.phys.Vec3(Math.clamp(eye.x, box.minX, box.maxX),
                        Math.clamp(eye.y, box.minY, box.maxY), Math.clamp(eye.z, box.minZ, box.maxZ));
                    return eye.distanceToSqr(closest) <= player.blockInteractionRange() * player.blockInteractionRange();
                });
    }
    public ConfigResult saveConfiguration(LeverMode requestedMode, LeverFeedbackConfig requestedFeedback,
            Map<BoundMechanismTarget.Identity, MechanismCommand> commands, long expectedRevision, ServerPlayer player) {
        if (!mayConfigure(player)) return ConfigResult.FORBIDDEN;
        if (expectedRevision != configRevision) return ConfigResult.STALE;
        if (refreshExternalPower()) return ConfigResult.LOCKED;
        if (isBusy()) return ConfigResult.BUSY;
        if (requestedMode == null || requestedFeedback == null || commands == null) return ConfigResult.INVALID;
        if (mode != requestedMode && activated) return ConfigResult.RESET_REQUIRED;
        LeverBindings updated;
        try {
            updated = bindings.withCommands(commands);
            for (var target : bindings.targets()) {
                var requested = commands.get(target.identity());
                if (requested != null && requested != target.command()
                    && BindingService.describe((ServerLevel) level, target).kind() != BindingService.Kind.ELEVATOR)
                    return ConfigResult.INVALID;
            }
        } catch (IllegalArgumentException invalid) { return ConfigResult.INVALID; }
        if (!feedback.equals(requestedFeedback) || mode != requestedMode || !bindings.equals(updated)) {
            feedback = requestedFeedback; mode = requestedMode; bindings = updated;
            configRevision++; setChanged(); sendData();
        }
        return ConfigResult.SUCCESS;
    }
    public ConfigResult configureMode(LeverMode requestedMode, ServerPlayer player) {
        return saveConfiguration(requestedMode, feedback, Map.of(), configRevision, player);
    }
    public ConfigResult resetState(long expectedRevision, ServerPlayer player) {
        if (!mayConfigure(player)) return ConfigResult.FORBIDDEN;
        if (expectedRevision != configRevision) return ConfigResult.STALE;
        if (refreshExternalPower()) return ConfigResult.LOCKED;
        if (isBusy()) return ConfigResult.BUSY;
        if (mode != LeverMode.SINGLE_USE || !activated) return ConfigResult.NOT_RESETTABLE;
        // This changes only our own output/pose. The false branch never sends a binding command.
        setActivated(false, null); configRevision++; setChanged(); sendData();
        return ConfigResult.SUCCESS;
    }
    private void setActivated(boolean value, ServerPlayer player) {
        if (!(level instanceof ServerLevel server) || activated == value) return;
        animationFrom = getOpenProgress(0); animationStart = level.getGameTime();
        if (mode == LeverMode.REPEATABLE && value) {
            repeatRunning = true; repeatCycleStart = level.getGameTime();
        }
        setOutput(value);
        level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, value ? .6f : .5f);
        setChanged(); sendData();
        if (value) {
            var summary = activateTargetsSummary(new MechanismActivationContext(server, player, UUID.randomUUID(), true));
            feedback.showAfterPull(player, summary.gatesOpened());
            if (player != null && summary.invalid() > 0)
                player.displayClientMessage(Component.translatable("create_souls_mechanisms.binding.invalid"), true);
            else if (player != null && summary.busy() > 0)
                player.displayClientMessage(Component.translatable("create_souls_mechanisms.binding.busy"), true);
        }
    }
    private void setOutput(boolean value) {
        activated = value; setting.value = value ? 1 : 0;
        if (level == null || level.isClientSide || getBlockState().getValue(SoulLeverBlock.POWERED) == value) return;
        level.setBlock(worldPosition, getBlockState().setValue(SoulLeverBlock.POWERED, value), 3);
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
        for (Direction side : Direction.values()) level.updateNeighborsAt(worldPosition.relative(side), getBlockState().getBlock());
    }
    @Override public void initialize() {
        super.initialize();
        if (level instanceof ServerLevel) {
            advanceRepeatCycle();
            setOutput(activated);
            refreshExternalPower();
        }
    }
    @Override public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel)) return;
        advanceRepeatCycle();
        if (redstoneDirty || level.getGameTime() % 10 == 0) refreshExternalPower();
    }
    private void advanceRepeatCycle() {
        if (mode != LeverMode.REPEATABLE || !repeatRunning) return;
        long elapsed = level.getGameTime() - repeatCycleStart;
        if (elapsed >= SoulLeverAnimation.PULSE_TICKS && activated) {
            setOutput(false);
            level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, .5f);
            setChanged(); sendData();
        }
        if (elapsed >= SoulLeverAnimation.CYCLE_TICKS) {
            repeatRunning = false; animationFrom = 0;
            setChanged(); sendData();
        }
    }
    public float getOpenProgress(float partialTicks) {
        if (mode == LeverMode.REPEATABLE) {
            if (!repeatRunning) return 0;
            return level == null ? (activated ? 1 : 0)
                : SoulLeverAnimation.repeatProgress(level.getGameTime() - repeatCycleStart + partialTicks);
        }
        if (level == null) return activated ? 1 : 0;
        float t = SoulLeverAnimation.ease((level.getGameTime() - animationStart + partialTicks) / SoulLeverAnimation.DURATION);
        return animationFrom + ((activated ? 1 : 0) - animationFrom) * t;
    }
    @Override protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt("LeverSchema", 2); tag.putInt("Mode", mode.ordinal());
        tag.putLong("ConfigRevision", configRevision); tag.put("Feedback", feedback.save());
        tag.putBoolean("RepeatRunning", repeatRunning); tag.putLong("RepeatCycleStart", repeatCycleStart);
        tag.putBoolean("ExternalPower", externallyPowered);
        tag.putUUID("MechanismId", mechanismId); tag.putBoolean("Activated", activated);
        tag.putLong("AnimationStart", animationStart); tag.putFloat("AnimationFrom", animationFrom);
        tag.put("Bindings", LeverBindings.CODEC.encodeStart(NbtOps.INSTANCE, bindings).getOrThrow());
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        configRevision = Math.max(0, tag.getLong("ConfigRevision"));
        feedback = tag.contains("Feedback") ? LeverFeedbackConfig.load(tag.getCompound("Feedback")) : LeverFeedbackConfig.DEFAULT;
        mode = tag.getInt("Mode") == 1 ? LeverMode.REPEATABLE : LeverMode.SINGLE_USE;
        repeatRunning = mode == LeverMode.REPEATABLE && tag.getBoolean("RepeatRunning");
        repeatCycleStart = tag.getLong("RepeatCycleStart");
        externallyPowered = tag.getBoolean("ExternalPower"); redstoneDirty = true;
        if (tag.hasUUID("MechanismId")) mechanismId = tag.getUUID("MechanismId");
        activated = tag.getBoolean("Activated"); animationStart = tag.getLong("AnimationStart");
        animationFrom = tag.getFloat("AnimationFrom");
        if (mode == LeverMode.REPEATABLE && !repeatRunning) activated = false;
        bindings = tag.contains("Bindings") ? LeverBindings.CODEC.parse(NbtOps.INSTANCE, tag.get("Bindings"))
            .result().orElse(LeverBindings.EMPTY) : LeverBindings.EMPTY;
        setting.value = activated ? 1 : 0;
    }
    @Override protected AABB createRenderBoundingBox() { return new AABB(worldPosition).inflate(1, 2, 1); }
}
