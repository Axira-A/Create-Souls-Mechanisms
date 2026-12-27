package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.List;
import java.util.UUID;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.BindingService;
import com.vitalink.createsoulsmechanisms.registry.CSMBlockEntities;
import com.vitalink.createsoulsmechanisms.registry.CSMItems;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import com.vitalink.createsoulsmechanisms.mechanism.config.ConfigAddress;
import com.vitalink.createsoulsmechanisms.mechanism.config.MechanismConfigAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.Player;

public class SoulGateBlockEntity extends SmartBlockEntity implements SoulMechanismTarget {
    public static final int OPEN_TICKS = 60;
    private static final BehaviourType<CreativeScrollValueBehaviour> SIDE_SETTING = new BehaviourType<>();
    private static final BehaviourType<CreativeScrollValueBehaviour> STATE_SETTING = new BehaviourType<>();
    private UUID id = UUID.randomUUID();
    private UUID lastActivation;
    private GateVariant variant = GateVariant.CHURCH_WOOD;
    private GateSize size = GateSize.LARGE;
    private GateOrientation orientation = GateOrientation.EAST_WEST;
    private GateLayout layout = GateLayout.LEGACY;
    private GateLayoutMigration.Status layoutStatus = GateLayoutMigration.Status.READY;
    private boolean relocating;
    private GateAllowedSide allowedSide = GateAllowedSide.A;
    private GateState state = GateState.CLOSED;
    private long startedAt;
    private int openingSign = 1;
    private List<BlockPos> occupied = List.of();
    private boolean removing;
    private long configRevision;
    private AABB interactionBounds;
    private CreativeScrollValueBehaviour sideSetting;
    private CreativeScrollValueBehaviour stateSetting;

    public SoulGateBlockEntity(BlockPos pos, BlockState state) {
        super(CSMBlockEntities.GATE.get(), pos, state);
        if (state.getBlock() instanceof SoulGateMasterBlock master) {
            size = master.defaultSize(); variant = master.defaultVariant();
        }
    }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        sideSetting = new CreativeScrollValueBehaviour(this, SIDE_SETTING, "gate_side", 0, 2, .25, value -> {
            if (allowedSide != GateAllowedSide.values()[value]) configRevision++;
            allowedSide = GateAllowedSide.values()[value]; setChanged(); sendData();
        });
        stateSetting = new CreativeScrollValueBehaviour(this, STATE_SETTING, "gate_state", 1, 1, .75, value -> {
            if (value == 0) close(); else if (level instanceof ServerLevel server)
                activate(new MechanismActivationContext(server, null, UUID.randomUUID(), true));
        });
        behaviours.add(sideSetting); behaviours.add(stateSetting);
    }
    public void setup(GateVariant variant, GateOrientation orientation, List<BlockPos> occupied) {
        setup(variant, GateSize.LARGE, orientation, occupied);
    }
    public void setup(GateVariant variant, GateSize size, GateOrientation orientation, List<BlockPos> occupied) {
        setup(variant, size, orientation, occupied, GateLayout.LEGACY);
    }
    public void setup(GateVariant variant, GateSize size, GateOrientation orientation, List<BlockPos> occupied, GateLayout layout) {
        this.variant = variant; this.size = size; this.orientation = orientation; this.occupied = List.copyOf(occupied);
        this.layout = layout;
        interactionBounds = null;
        refreshShapeProfiles();
        invalidateRenderBoundingBox();
        if (level instanceof ServerLevel server) BindingService.registerStatic(server, this, worldPosition);
        setChanged(); sendData();
    }
    @Override public void initialize() {
        super.initialize();
        refreshShapeProfiles();
        if (level instanceof ServerLevel server && !occupied.isEmpty()) BindingService.registerStatic(server, this, worldPosition);
    }
    @Override public UUID mechanismId() { return id; }
    public GateVariant variant() { return variant; }
    public GateSize size() { return size; }
    public int openingSign() { return openingSign; }
    public GateOrientation orientation() { return orientation; }
    public GateLayout layout() { return layout; }
    public GateLayoutMigration.Status layoutStatus() { return layoutStatus; }
    public GateAllowedSide allowedSide() { return allowedSide; }
    public GateState state() { return state; }
    public List<BlockPos> occupied() { return occupied; }
    public boolean occupies(BlockPos pos) { return occupied.contains(pos); }
    public boolean isRemoving() { return removing || relocating; }
    public long configRevision() { return configRevision; }
    /** Legacy profile=0 is upgraded only for this master's existing, loaded structure. */
    public void refreshShapeProfiles() {
        if(!(level instanceof ServerLevel server) || isRemoving() || occupied.isEmpty()) return;
        var masterChunk=server.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4);
        if(masterChunk==null || masterChunk.getBlockEntity(worldPosition)!=this || !masterChunk.getBlockState(worldPosition).is(expectedBlock(worldPosition))) return;
        var otherClaims=otherLoadedClaims();
        for(BlockPos pos:occupied) {
            var chunk=server.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            if(chunk==null) continue;
            BlockState existing=chunk.getBlockState(pos);
            if(!ownsCurrent(pos,existing,otherClaims)) continue;
            int desired=profileAt(pos,layout);
            if(desired==0) continue;
            int previous=SoulGatePartBlock.profile(existing);
            if(previous!=0 && previous!=desired) continue; // Never claim a differently owned part.
            // The same block only receives its precomputed profile. During ChunkEvent.Load,
            // neighbor shape propagation can synchronously request an unfinished adjacent
            // chunk and deadlock its FULL conversion. Keep state sync, skip neighbor updates.
            if(previous!=desired) level.setBlock(pos,SoulGatePartBlock.withProfile(existing,desired),
                Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }
    Block expectedBlock(BlockPos pos) {
        if(!pos.equals(worldPosition)) return size==GateSize.LARGE ? CSMBlocks.SOUL_GATE_PART.get() : CSMBlocks.SOUL_GATE_SMALL_PART.get();
        return size==GateSize.LARGE ? CSMBlocks.SOUL_GATE_MASTER.get()
            : variant==GateVariant.CHURCH_WOOD ? CSMBlocks.CHURCH_WOOD_GATE_SMALL.get() : CSMBlocks.PARK_IRON_GATE_SMALL.get();
    }
    /** Mutations only: profile=0 has no stored owner, so reject competing loaded ownership. */
    java.util.Set<BlockPos> otherLoadedClaims() {
        var result=new java.util.HashSet<BlockPos>();int chunkX=worldPosition.getX()>>4,chunkZ=worldPosition.getZ()>>4;
        if(!(level instanceof ServerLevel server))return result;
        for(int x=chunkX-1;x<=chunkX+1;x++) for(int z=chunkZ-1;z<=chunkZ+1;z++) {
            var chunk=server.getChunkSource().getChunkNow(x,z);if(chunk==null)continue;
            for(var be:chunk.getBlockEntities().values()) if(be instanceof SoulGateBlockEntity gate && gate!=this && !gate.isRemoved()) result.addAll(gate.occupied());
        }
        return result;
    }
    boolean ownsCurrent(BlockPos pos,BlockState block,java.util.Set<BlockPos> otherClaims) {
        if(!block.is(expectedBlock(pos)) || otherClaims.contains(pos)) return false;
        if(pos.equals(worldPosition) && level.getBlockEntity(pos)!=this) return false;
        int profile=SoulGatePartBlock.profile(block);
        return profile==0 || profile==profileAt(pos,layout);
    }
    int profileAt(BlockPos pos, GateLayout requestedLayout) {
        return GateShapeProfiles.index(variant,requestedLayout,size,orientation,pos.subtract(worldPosition));
    }
    void relocating(boolean value) { relocating=value; }
    void commitLayout(GateLayout next, List<BlockPos> nextOccupied) {
        layout=next; occupied=List.copyOf(nextOccupied); configRevision++;
        interactionBounds=null; invalidateRenderBoundingBox(); setChanged(); sendData();
    }
    /** A cold server transaction. No chunk is loaded to make a migration possible. */
    public GateLayoutMigration.Status tryMigrateLayout() {
        var next=GateLayoutMigration.tryMigrate(this);
        if(layoutStatus!=next) { layoutStatus=next; setChanged(); sendData(); }
        return next;
    }
    public AABB footprintBounds() {
        AABB bounds = new AABB(worldPosition);
        // A command-created master may not have its multiblock list yet. Its
        // render bounds still follow the declared size without placing any parts.
        var footprint = occupied.isEmpty() ? layout.occupied(worldPosition,size,orientation) : occupied;
        for (BlockPos pos : footprint) bounds = bounds.minmax(new AABB(pos));
        return bounds;
    }
    /** Common-side conservative envelope of both hinged leaves and the fixed frame. */
    public AABB interactionBounds() {
        if (interactionBounds == null) {
            Vec3 center = GateSelectionGeometry.fromFrame(this, Vec3.ZERO);
            double radius = size.width();
            interactionBounds = new AABB(center.x - radius, worldPosition.getY() - .5, center.z - radius,
                center.x + radius, worldPosition.getY() + size.height() + .5, center.z + radius);
        }
        return interactionBounds;
    }
    public float getOpenProgress(float partialTicks) {
        if (state == GateState.CLOSED) return 0;
        if (state == GateState.OPEN || level == null) return 1;
        float t = Math.clamp((level.getGameTime() - startedAt + partialTicks) / OPEN_TICKS, 0f, 1f);
        return t * t * (3 - 2 * t);
    }
    public void interact(ServerPlayer player) {
        if (state != GateState.CLOSED) {
            player.displayClientMessage(Component.translatable("create_souls_mechanisms.already_activated"), true); return;
        }
        if (allowedSide == GateAllowedSide.NONE) {
            player.displayClientMessage(Component.translatable("create_souls_mechanisms.requires_mechanism"), true); return;
        }
        boolean sideA = orientation.sideA(worldPosition, player.getX(), player.getZ());
        if (sideA != (allowedSide == GateAllowedSide.A)) {
            player.displayClientMessage(Component.translatable("create_souls_mechanisms.wrong_side"), true); return;
        }
        activate(new MechanismActivationContext(player.serverLevel(), player, UUID.randomUUID(), false));
    }
    public void configure(GateAllowedSide side, boolean open, ServerPlayer player) {
        if (!player.isCreative() || !canPlayerUse(player)) return;
        applyConfiguration(side, open, player);
    }
    /** Config sessions retain the actual struck part/leaf, not the ground-level master distance. */
    public boolean configureAt(GateAllowedSide side, boolean open, ServerPlayer player, BlockPos interactionPos,
                               Vec3 hitLocation, long expectedRevision) {
        if (expectedRevision != configRevision || side == null || level == null) return false;
        var address = new ConfigAddress(level.dimension().location().toString(), worldPosition, id, interactionPos, hitLocation);
        if (MechanismConfigAccess.resolve(player, address) != this) return false;
        return applyConfiguration(side, open, player);
    }
    @Override public boolean canPlayerUse(Player player) {
        if (level == null || player.level() != level || isRemoved() || removing || !player.isAlive() || player.isSpectator()
            || level.getBlockEntity(worldPosition) != this) return false;
        // Compatibility entry for server code; configuration payloads use configureAt.
        return occupied.stream().anyMatch(pos -> level.hasChunkAt(pos) && player.canInteractWithBlock(pos, 0));
    }
    private boolean applyConfiguration(GateAllowedSide side, boolean open, ServerPlayer player) {
        if (!open && state != GateState.CLOSED && !canClose()) return false;
        boolean sideChanged = allowedSide != side;
        allowedSide = side; sideSetting.value = side.ordinal();
        if (open) activate(new MechanismActivationContext(player.serverLevel(), player, UUID.randomUUID(), true)); else close();
        if (sideChanged) configRevision++;
        setChanged(); sendData(); return true;
    }
    @Override public MechanismActivationResult activate(MechanismActivationContext context) {
        if (!(level instanceof ServerLevel) || isRemoving()) return MechanismActivationResult.INVALID;
        if (state != GateState.CLOSED || context.activationId().equals(lastActivation)) return MechanismActivationResult.ALREADY_ACTIVE;
        // Remote requests can originate far away or in another dimension. Their
        // direction follows the configured entrance, never that player's location.
        openingSign = !context.remote() && context.player() != null && context.player().level() == level
            ? GateOpening.awayFrom(orientation.sideA(worldPosition, context.player().getX(), context.player().getZ()))
            : GateOpening.remote(allowedSide);
        lastActivation = context.activationId(); state = GateState.OPENING; startedAt = level.getGameTime(); stateSetting.value = 1; configRevision++;
        level.playSound(null, worldPosition, variant == GateVariant.CHURCH_WOOD ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.IRON_DOOR_OPEN,
            SoundSource.BLOCKS, 1, .5f);
        setChanged(); sendData(); return MechanismActivationResult.ACTIVATED;
    }
    private void close() {
        if (!(level instanceof ServerLevel)) return;
        // The doorway barrier must not close around players, for either physical size.
        if (!canClose()) {
            stateSetting.value = state == GateState.CLOSED ? 0 : 1;
            return;
        }
        if (state != GateState.CLOSED) configRevision++;
        state = GateState.CLOSED; lastActivation = null; stateSetting.value = 0;
        updateCollision(false); setChanged(); sendData();
    }
    private boolean canClose() {
        for(BlockPos pos:occupied) {
            if(!level.hasChunkAt(pos)) return false;
            var boxes=GateShapeProfiles.shapes(profileAt(pos,layout)).leafBoxes();
            if(boxes.isEmpty()) continue;
            var entities=level.getEntities((net.minecraft.world.entity.Entity)null,new AABB(pos),e -> e.isAlive()&&!e.isSpectator());
            for(var entity:entities) for(var box:boxes) if(box.move(pos).intersects(entity.getBoundingBox())) return false;
        }
        return true;
    }
    @Override public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel)) return;
        if (state == GateState.OPENING && level.getGameTime() - startedAt >= OPEN_TICKS - 6) updateCollision(true);
        if (state == GateState.OPENING && level.getGameTime() - startedAt >= OPEN_TICKS) {
            state = GateState.OPEN; setChanged(); sendData();
        }
        if (state == GateState.OPEN && level.getGameTime() % 20 == 0) updateCollision(true);
        if (layout == GateLayout.LEGACY && level.getGameTime() % 20 == Math.floorMod(worldPosition.asLong(),20)) {
            refreshShapeProfiles();
            tryMigrateLayout();
        }
    }
    private void updateCollision(boolean open) {
        java.util.Set<BlockPos> otherClaims=null;
        for (BlockPos pos : occupied) {
            if (!level.hasChunkAt(pos)) continue;
            BlockState block = level.getBlockState(pos);
            if (!(block.getBlock() instanceof SoulGatePartBlock) || block.getValue(SoulGatePartBlock.OPEN)==open) continue;
            if(otherClaims==null)otherClaims=otherLoadedClaims();
            if(ownsCurrent(pos,block,otherClaims)) level.setBlock(pos, block.setValue(SoulGatePartBlock.OPEN, open), 3);
        }
    }
    public ItemStack gateItem() {
        return new ItemStack(size == GateSize.SMALL
            ? variant == GateVariant.CHURCH_WOOD ? CSMItems.CHURCH_WOOD_GATE_SMALL.get() : CSMItems.PARK_IRON_GATE_SMALL.get()
            : variant == GateVariant.CHURCH_WOOD ? CSMItems.CHURCH_WOOD_GATE.get() : CSMItems.PARK_IRON_GATE.get());
    }
    public boolean destroyWhole(boolean drop) {
        if (!(level instanceof ServerLevel server) || isRemoving() || occupied.isEmpty() || occupied.stream().anyMatch(pos -> server.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null)) return false;
        removing = true; BindingService.invalidate(server, id);
        var otherClaims=otherLoadedClaims();
        for (BlockPos pos : occupied) {
            if (pos.equals(worldPosition)) continue;
            if (ownsCurrent(pos,level.getBlockState(pos),otherClaims)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
        if (drop) Block.popResource(level, worldPosition, gateItem());
        if (ownsCurrent(worldPosition,level.getBlockState(worldPosition),otherClaims)) level.setBlock(worldPosition, Blocks.AIR.defaultBlockState(), 3);
        return true;
    }
    @Override public void destroy() {
        if (level instanceof ServerLevel server && !removing) BindingService.invalidate(server, id);
        super.destroy();
    }
    @Override protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putUUID("MechanismId", id); if (lastActivation != null) tag.putUUID("LastActivation", lastActivation);
        tag.putInt("Variant", variant.ordinal()); tag.putInt("Size", size.ordinal()); tag.putInt("OpeningSign", openingSign);
        tag.putInt("Orientation", orientation.ordinal());
        tag.putInt("LayoutVersion",layout.version());
        tag.putInt("LayoutStatus",layoutStatus.ordinal());
        tag.putInt("AllowedSide", allowedSide.ordinal()); tag.putInt("GateState", state.ordinal());
        tag.putLong("StartedAt", startedAt); tag.putLongArray("Occupied", occupied.stream().mapToLong(BlockPos::asLong).toArray());
        tag.putLong("ConfigRevision", configRevision);
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (tag.hasUUID("MechanismId")) id = tag.getUUID("MechanismId");
        lastActivation = tag.hasUUID("LastActivation") ? tag.getUUID("LastActivation") : null;
        var master = getBlockState().getBlock() instanceof SoulGateMasterBlock gateBlock ? gateBlock : null;
        variant = tag.contains("Variant") ? GateVariant.values()[Math.clamp(tag.getInt("Variant"), 0, 1)]
            : master == null ? GateVariant.CHURCH_WOOD : master.defaultVariant();
        // The old shared master defaults to LARGE. New small IDs also work with
        // command-created or partially specified NBT, without changing old saves.
        size = tag.contains("Size") ? GateSize.values()[Math.clamp(tag.getInt("Size"), 0, GateSize.values().length - 1)]
            : master == null ? GateSize.LARGE : master.defaultSize();
        openingSign = tag.contains("OpeningSign") && tag.getInt("OpeningSign") < 0 ? -1 : 1;
        orientation = GateOrientation.values()[Math.clamp(tag.getInt("Orientation"), 0, 3)];
        layout=GateLayout.fromVersion(tag.getInt("LayoutVersion"));
        layoutStatus=GateLayoutMigration.Status.values()[Math.clamp(tag.getInt("LayoutStatus"),0,GateLayoutMigration.Status.values().length-1)];
        allowedSide = GateAllowedSide.values()[Math.clamp(tag.getInt("AllowedSide"), 0, 2)];
        state = GateState.values()[Math.clamp(tag.getInt("GateState"), 0, 2)];
        startedAt = tag.getLong("StartedAt");
        occupied = java.util.Arrays.stream(tag.getLongArray("Occupied")).limit(256).mapToObj(BlockPos::of).toList();
        configRevision = Math.max(0, tag.getLong("ConfigRevision"));
        interactionBounds = null;
        invalidateRenderBoundingBox();
        sideSetting.value = allowedSide.ordinal(); stateSetting.value = state == GateState.CLOSED ? 0 : 1;
    }
    @Override protected AABB createRenderBoundingBox() { return interactionBounds(); }
}
