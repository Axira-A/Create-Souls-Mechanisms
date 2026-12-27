package com.vitalink.createsoulsmechanisms.content.gate;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;

public class SoulGateItem extends Item {
    private final GateVariant variant;
    private final GateSize size;
    public SoulGateItem(GateVariant variant, Properties properties) { this(variant, GateSize.LARGE, properties); }
    public SoulGateItem(GateVariant variant, GateSize size, Properties properties) { super(properties); this.variant = variant; this.size = size; }
    public GateVariant variant() { return variant; }
    public GateSize size() { return size; }
    @Override public InteractionResult useOn(UseOnContext context) {
        var placement = new BlockPlaceContext(context);
        var player = context.getPlayer();
        if (player == null) return InteractionResult.FAIL;
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        if (!SoulGatePlacement.place(level, placement.getClickedPos(), GateOrientation.fromYaw(player.getYRot()), variant, size, player))
            return InteractionResult.FAIL;
        context.getItemInHand().consume(1, player);
        level.playSound(null, placement.getClickedPos(), SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1, .7f);
        return InteractionResult.CONSUME;
    }
}
