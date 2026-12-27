package com.vitalink.createsoulsmechanisms.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.item.ItemDisplayContext;

/** Camera-relative correction for the miniature gate, before its existing .1 model scale. */
public final class GateItemDisplayTransform {
    public static void applyFirstPerson(PoseStack pose, ItemDisplayContext context) {
        if (context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) pose.translate(-.10, .55, -.25);
        else if (context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) pose.translate(.10, .55, -.25);
    }

    private GateItemDisplayTransform() { throw new AssertionError(); }
}
