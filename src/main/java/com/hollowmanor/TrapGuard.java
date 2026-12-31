package com.hollowmanor;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** A trapdoor cannot be flipped while he stands on it or is about to step on it. */
public class TrapGuard {
    @SubscribeEvent
    public void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        BlockPos pos = event.getPos();
        if (!(event.getLevel().getBlockState(pos).getBlock() instanceof TrapDoorBlock)) {
            return;
        }
        AABB zone = new AABB(pos).inflate(1.6, 1.5, 1.6);
        if (!event.getLevel().getEntitiesOfClass(LongMan.class, zone).isEmpty()) {
            event.setCanceled(true);
        }
    }
}
