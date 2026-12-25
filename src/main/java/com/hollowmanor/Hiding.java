package com.hollowmanor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hiding: sneak + right click on a bed (under it) or on a closet (inside it). One player per bed, two per closet.
 * Let go of sneak to slip in. Sneak again to come out.
 */
public class Hiding {
    private static final class Pending {
        BlockPos spot;
        Vec3 seat;
        Vec3 exit;
        int kind;
        int deadline;
    }

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    public static boolean isHidden(Player p) {
        return p.getVehicle() instanceof HideSeat;
    }

    @SubscribeEvent
    public void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer sp) || !sp.isShiftKeyDown()) {
            return;
        }
        ServerLevel level = sp.serverLevel();
        BlockPos pos = event.getPos();
        BlockState st = level.getBlockState(pos);
        Pending pend = null;
        if (st.getBlock() instanceof BedBlock) {
            BlockPos head = st.getValue(BedBlock.PART) == BedPart.HEAD ? pos : pos.relative(st.getValue(BedBlock.FACING));
            if (seatsAt(level, head) >= 1) {
                taken(sp);
            } else {
                pend = new Pending();
                pend.spot = head;
                pend.kind = 0;
                pend.seat = Vec3.atBottomCenterOf(head);
            }
        } else if (st.getBlock() instanceof ClosetBlock) {
            BlockPos origin = ClosetBlock.origin(st, pos);
            Direction right = st.getValue(ClosetBlock.FACING).getCounterClockWise();
            BlockPos[] cells = {origin, origin.relative(right)};
            if (seatsAt(level, origin) >= 2) {
                taken(sp);
            } else {
                pend = new Pending();
                pend.spot = origin;
                pend.kind = 1;
                BlockPos use = cells[0];
                for (BlockPos c : cells) {
                    if (!seatAtCell(level, origin, c)) {
                        use = c;
                        break;
                    }
                }
                pend.seat = Vec3.atBottomCenterOf(use);
            }
        } else {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (pend != null && !isHidden(sp) && !PENDING.containsKey(sp.getUUID())) {
            pend.exit = sp.position();
            pend.deadline = sp.tickCount + 60;
            PENDING.put(sp.getUUID(), pend);
            sp.displayClientMessage(Component.literal("\u00a77Let go of sneak to hide."), true);
        }
    }

    private static void taken(ServerPlayer sp) {
        sp.displayClientMessage(Component.literal("\u00a7cSomeone is already hiding there."), true);
    }

    private static List<HideSeat> seats(ServerLevel level, BlockPos spot) {
        List<HideSeat> list = new ArrayList<>();
        for (HideSeat s : level.getEntitiesOfClass(HideSeat.class, new AABB(spot).inflate(3.0))) {
            if (s.spot.equals(spot) && !s.getPassengers().isEmpty()) {
                list.add(s);
            }
        }
        return list;
    }

    private static int seatsAt(ServerLevel level, BlockPos spot) {
        int n = seats(level, spot).size();
        for (Pending p : PENDING.values()) {
            if (p.spot.equals(spot)) {
                n++;
            }
        }
        return n;
    }

    private static boolean seatAtCell(ServerLevel level, BlockPos origin, BlockPos cell) {
        for (HideSeat s : seats(level, origin)) {
            if (s.blockPosition().equals(cell)) {
                return true;
            }
        }
        for (Pending p : PENDING.values()) {
            if (p.spot.equals(origin) && BlockPos.containing(p.seat).equals(cell)) {
                return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || event.getServer() == null) {
            return;
        }
        Iterator<Map.Entry<UUID, Pending>> it = PENDING.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Pending> e = it.next();
            ServerPlayer sp = event.getServer().getPlayerList().getPlayer(e.getKey());
            Pending p = e.getValue();
            if (sp == null || sp.tickCount > p.deadline || sp.isPassenger()) {
                it.remove();
                continue;
            }
            if (!sp.isShiftKeyDown()) {
                it.remove();
                mount(sp, p);
            }
        }
        if (event.getServer().getTickCount() % 20 == 0) {
            for (ServerPlayer sp : event.getServer().getPlayerList().getPlayers()) {
                if (isHidden(sp)) {
                    sp.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, true, false, false));
                    sp.displayClientMessage(Component.literal("\u00a77Hiding. Sneak to come out."), true);
                }
            }
        }
    }

    private static void mount(ServerPlayer sp, Pending p) {
        ServerLevel level = sp.serverLevel();
        HideSeat seat = new HideSeat(Registry.HIDE_SEAT.get(), level);
        seat.moveTo(p.seat.x, p.seat.y, p.seat.z, sp.getYRot(), 0.0F);
        seat.spot = p.spot;
        seat.exit = p.exit;
        seat.setKind(p.kind);
        level.addFreshEntity(seat);
        sp.startRiding(seat, true);
    }
}
