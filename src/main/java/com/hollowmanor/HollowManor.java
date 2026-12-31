package com.hollowmanor;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.eventbus.api.IEventBus;

@Mod(HollowManor.MODID)
public class HollowManor {
    public static final String MODID = "hollowmanor";

    public HollowManor() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        Registry.register(bus);
        MinecraftForge.EVENT_BUS.register(new Haunting());
        MinecraftForge.EVENT_BUS.register(new Hiding());
        MinecraftForge.EVENT_BUS.register(new TrapGuard());
        MinecraftForge.EVENT_BUS.register(new DayCycle());
        MinecraftForge.EVENT_BUS.register(new Commands());
    }
}
