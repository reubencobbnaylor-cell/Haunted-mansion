package com.hollowmanor;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Test commands (operators): /manor haunt, /manor clear, /manor event <name>. */
public class Commands {
    @SubscribeEvent
    public void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(net.minecraft.commands.Commands.literal("manor")
                .requires(s -> s.hasPermission(2))
                .then(net.minecraft.commands.Commands.literal("haunt").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    p.addEffect(new MobEffectInstance(Registry.HAUNTED.get(), Haunting.EFFECT_TICKS, 0, false, true, true));
                    c.getSource().sendSuccess(() -> Component.literal("You are haunted."), false);
                    return 1;
                }))
                .then(net.minecraft.commands.Commands.literal("level").then(
                        net.minecraft.commands.Commands.argument("n", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 4)).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "n");
                            p.addEffect(new MobEffectInstance(Registry.HAUNTED.get(), Haunting.EFFECT_TICKS, n, false, true, true));
                            return 1;
                        })))
                .then(net.minecraft.commands.Commands.literal("clear").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    p.getPersistentData().putBoolean("hm_haunted", false);
                    p.removeEffect(Registry.HAUNTED.get());
                    p.removeEffect(Registry.HANGING.get());
                    p.removeEffect(Registry.COLLAPSED.get());
                    return 1;
                }))
                .then(net.minecraft.commands.Commands.literal("event").then(
                        net.minecraft.commands.Commands.argument("name", StringArgumentType.word()).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            Haunting.forceEvent(p, StringArgumentType.getString(c, "name"));
                            return 1;
                        }))));
    }
}
