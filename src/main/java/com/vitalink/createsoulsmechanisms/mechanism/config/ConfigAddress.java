package com.vitalink.createsoulsmechanisms.mechanism.config;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Server-issued identity and the actual block/visible-leaf point used to open a screen. */
public record ConfigAddress(String dimension, BlockPos masterPos, UUID mechanismId,
                            BlockPos interactionPos, Vec3 hitLocation) {
    public ConfigAddress {
        masterPos = masterPos.immutable();
        interactionPos = interactionPos.immutable();
    }
}
