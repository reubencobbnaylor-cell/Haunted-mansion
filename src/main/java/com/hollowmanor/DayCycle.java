package com.hollowmanor;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** The day ends twice as fast: during daylight the clock gets one extra tick every tick. */
public class DayCycle {
    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer() == null) {
            return;
        }
        ServerLevel overworld = event.getServer().overworld();
        if (overworld == null || event.getServer().getPlayerList().getPlayers().isEmpty()) {
            return;
        }
        if (!overworld.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)) {
            return;
        }
        long t = overworld.getDayTime();
        if (t % 24000L < 12000L) {
            overworld.setDayTime(t + 1L);
        }
    }
}
