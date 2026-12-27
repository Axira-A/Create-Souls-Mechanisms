package com.vitalink.createsoulsmechanisms.content.lever;

import java.util.List;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateLocator;
import com.vitalink.createsoulsmechanisms.mechanism.api.SoulMechanismTarget;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.registry.CSMDataComponents;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

public class SoulLeverBlockItem extends BlockItem {
    public SoulLeverBlockItem(Block block, Properties properties) { super(block, properties); }
    static void clearBindings(ItemStack stack) {
        stack.remove(CSMDataComponents.LEVER_BINDINGS.get());
        // Older Ctrl-picked items can also carry the binding in custom block-entity NBT.
        // Preserve mode/feedback and other data, but never resurrect that copy on placement.
        CustomData.update(DataComponents.BLOCK_ENTITY_DATA, stack, tag -> tag.remove("Bindings"));
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var pos = context.getClickedPos();
        if (player != null && player.isCreative() && !player.isShiftKeyDown()) {
            Object candidate = context.getLevel().getBlockEntity(pos);
            var gate = SoulGateLocator.find(context.getLevel(), pos);
            if (gate != null) { candidate = gate; pos = gate.getBlockPos(); }
            if (candidate instanceof SoulMechanismTarget target) {
                if (context.getLevel() instanceof ServerLevel server && player.distanceToSqr(context.getClickLocation()) <= 64) {
                    BindingService.registerStatic(server, target, pos);
                    var stack = context.getItemInHand();
                    var bindings = stack.getOrDefault(CSMDataComponents.LEVER_BINDINGS.get(), LeverBindings.EMPTY);
                    bindings = bindings.toggle(BindingService.newBinding(server, target, pos));
                    stack.set(CSMDataComponents.LEVER_BINDINGS.get(), bindings);
                    player.displayClientMessage(Component.translatable("create_souls_mechanisms.bound_targets", bindings.targets().size()), true);
                }
                return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
            }
        }
        return super.useOn(context);
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isCreative() && player.isShiftKeyDown()) {
            if (!level.isClientSide) clearBindings(stack);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return super.use(level, player, hand);
    }
    @Override public boolean isFoil(ItemStack stack) {
        return !stack.getOrDefault(CSMDataComponents.LEVER_BINDINGS.get(), LeverBindings.EMPTY).targets().isEmpty() || super.isFoil(stack);
    }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.translatable("create_souls_mechanisms.wrench_configuration_hint"));
        tooltip.add(Component.translatable("create_souls_mechanisms.bound_targets",
            stack.getOrDefault(CSMDataComponents.LEVER_BINDINGS.get(), LeverBindings.EMPTY).targets().size()));
    }
}
