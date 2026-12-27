package com.vitalink.createsoulsmechanisms.mechanism.config;

import com.simibubi.create.AllItems;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.Tags;

/** Only called by this mod's lever/gate blocks; never changes other wrench targets. */
public final class WrenchInteractions {
    public static boolean isWrench(ItemStack stack) { return AllItems.WRENCH.isIn(stack) || stack.is(Tags.Items.TOOLS_WRENCH); }
    public static boolean hasWrench(Player player) { return isWrench(player.getMainHandItem()) || isWrench(player.getOffhandItem()); }

    public static ItemInteractionResult tryUse(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand) {
        // Consume even a main-hand empty interaction when a wrench is in the off hand.
        // Otherwise vanilla calls useWithoutItem first and activates the mechanism.
        if (!isWrench(stack) && !hasWrench(player)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!player.isShiftKeyDown() && player instanceof ServerPlayer server && player.isCreative())
            MechanismConfigService.open(server, pos);
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    public static InteractionResult onWrenched(UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer player && !player.isShiftKeyDown() && player.isCreative()
            && isWrench(context.getItemInHand())) MechanismConfigService.open(player, context.getClickedPos());
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    public static InteractionResult onSneakWrenched(UseOnContext context) {
        // Levers and gates have no wrench removal/rotation contract.
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }
    private WrenchInteractions() { throw new AssertionError(); }
}
