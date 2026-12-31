package com.hollowmanor;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Quaternionf;

/** What the haunted and the hidden see: players hanging or collapsed, the upside-down view, and the hiding screen. */
@Mod.EventBusSubscriber(modid = HollowManor.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class ClientEffects {
    private static boolean posePushed = false;

    private ClientEffects() {
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRenderPre(RenderPlayerEvent.Pre event) {
        Player p = event.getEntity();
        boolean hang = p.hasEffect(Registry.HANGING.get());
        MobEffectInstance col = p.getEffect(Registry.COLLAPSED.get());
        if (!hang && col == null) {
            return;
        }
        PoseStack ps = event.getPoseStack();
        ps.pushPose();
        posePushed = true;
        if (hang) {
            float sway = Mth.sin((p.tickCount + event.getPartialTick()) * 0.12F) * 0.06F;
            ps.translate(0.0, 0.9, 0.0);
            ps.mulPose(new Quaternionf().rotationZ((float) Math.PI + sway));
            ps.translate(0.0, -0.9, 0.0);
        } else {
            // flat on the face, then back up
            float left = col.getDuration() - event.getPartialTick();
            float t = 42.0F - left;
            float k = t < 8.0F ? ease(t / 8.0F) : (left < 12.0F ? ease(left / 12.0F) : 1.0F);
            float yaw = (float) Math.toRadians(Mth.rotLerp(event.getPartialTick(), p.yBodyRotO, p.yBodyRot));
            float fx = -Mth.sin(yaw);
            float fz = Mth.cos(yaw);
            ps.mulPose(new Quaternionf().rotationAxis(1.5F * k, fz, 0.0F, -fx));
        }
    }

    private static float ease(float x) {
        x = Mth.clamp(x, 0.0F, 1.0F);
        return x * x * (3.0F - 2.0F * x);
    }

    @SubscribeEvent
    public static void onRenderPost(RenderPlayerEvent.Post event) {
        if (posePushed) {
            event.getPoseStack().popPose();
            posePushed = false;
        }
    }

    @SubscribeEvent
    public static void onCamera(ViewportEvent.ComputeCameraAngles event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) {
            return;
        }
        if (p.hasEffect(Registry.HANGING.get())) {
            event.setRoll(180.0F + Mth.sin(p.tickCount * 0.12F) * 3.0F);
        }
        float dread = dread(p);
        if (dread > 0.0F) {
            float t = p.tickCount + (float) event.getPartialTick();
            event.setPitch(event.getPitch() + Mth.sin(t * 1.7F) * 1.4F * dread);
            event.setYaw(event.getYaw() + Mth.sin(t * 2.3F + 1.0F) * 1.4F * dread);
            event.setRoll(event.getRoll() + Mth.sin(t * 1.1F) * 2.0F * dread);
        }
    }

    /** 0..1: how close the nearest awake Long Man is. */
    static float dread(LocalPlayer p) {
        float best = 0.0F;
        for (LongMan m : p.level().getEntitiesOfClass(LongMan.class, p.getBoundingBox().inflate(22.0))) {
            if (m.state() == LongMan.IDLE || m.state() == LongMan.CRY) {
                continue;
            }
            float d = 1.0F - (float) (m.distanceTo(p) / 22.0);
            d = d * d * (m.state() == LongMan.CHASE ? 1.0F : 0.5F);
            best = Math.max(best, d);
        }
        return Mth.clamp(best, 0.0F, 1.0F);
    }

    @SubscribeEvent
    public static void onVignette(RenderGuiEvent.Pre event) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) {
            return;
        }
        float dread = dread(p);
        if (dread < 0.05F) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = g.guiWidth();
        int h = g.guiHeight();
        int a = (int) (dread * 150) << 24;
        int edge = Math.max(w, h) / 4;
        g.fillGradient(0, 0, w, edge, a, 0);
        g.fillGradient(0, h - edge, w, h, 0, a);
    }

    /** Opening the inventory: a clear note in the corner that you are haunted, and how badly. */
    @SubscribeEvent
    public static void onInventory(ScreenEvent.Render.Post event) {
        if (!(event.getScreen() instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) {
            return;
        }
        MobEffectInstance e = p.getEffect(Registry.HAUNTED.get());
        if (e == null) {
            return;
        }
        String[] names = {"uneasy", "watched", "followed", "hunted", "doomed"};
        String text = "You are haunted: " + names[Mth.clamp(e.getAmplifier(), 0, 4)];
        GuiGraphics g = event.getGuiGraphics();
        int w = mc.font.width(text);
        g.fill(4, 4, 12 + w, 18, 0xAA000000);
        g.drawString(mc.font, text, 8, 7, 0xFFB070E0, true);
    }

    /** The local player lies flat under a bed too (the server's pose is overwritten by the client's own tick otherwise). */
    @SubscribeEvent
    public static void onClientTick(net.minecraftforge.event.TickEvent.PlayerTickEvent event) {
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && event.player.level().isClientSide
                && event.player.getVehicle() instanceof HideSeat seat && seat.kind() == 0) {
            event.player.setPose(net.minecraft.world.entity.Pose.SWIMMING);
        }
    }

    @SubscribeEvent
    public static void onGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.options.hideGui || !(p.getVehicle() instanceof HideSeat seat)) {
            return;
        }
        GuiGraphics g = event.getGuiGraphics();
        int w = event.getWindow().getGuiScaledWidth();
        int h = event.getWindow().getGuiScaledHeight();
        int dark = 0xE6000000;
        if (seat.kind() == 1) {
            // inside a closet: a thin slit between the doors
            int slitTop = (int) (h * 0.46F);
            int slitBottom = (int) (h * 0.54F);
            g.fill(0, 0, w, slitTop, dark);
            g.fill(0, slitBottom, w, h, dark);
            g.fill(0, slitTop, (int) (w * 0.3F), slitBottom, dark);
            g.fill((int) (w * 0.7F), slitTop, w, slitBottom, dark);
        } else {
            // under a bed: the room seen low along the floor
            g.fill(0, 0, w, (int) (h * 0.5F), dark);
            g.fill(0, (int) (h * 0.93F), w, h, dark);
        }
    }
}
