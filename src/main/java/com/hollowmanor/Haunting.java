package com.hollowmanor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * The haunting. Stay in the mansion for three minutes and you are Haunted. A haunted player gets small hauntings,
 * and every few of those a main event. It gets worse over time (the effect level goes up).
 */
public class Haunting {
    static final int ENTER_TICKS = 60 * 20;
    static final int EFFECT_TICKS = 20 * 60 * 20;

    private static final class St {
        int inside = 0;          // ticks spent indoors in the mansion
        int hauntSecs = 0;
        int nextMinor = 40;      // seconds
        int minors = 0;
        int mainAfter = 3;
        int mains = 0;
        long busyUntil = 0;
        int cryTimer = 100;
        Vec3 lastPos = Vec3.ZERO;
        boolean indoor = false;
    }

    private static final class Frozen {
        Vec3 pos;
        long until;
    }

    private static final Map<UUID, St> STATES = new HashMap<>();
    private static final Map<UUID, Frozen> FROZEN = new HashMap<>();
    private static final Map<String, Long> CRY_COOLDOWN = new HashMap<>();
    private static final Random R = new Random();

    // ------------------------------------------------------------------ events

    @SubscribeEvent
    public void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            Scheduler.tick();
        }
    }

    @SubscribeEvent
    public void onPlayerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer sp)) {
            return;
        }
        long now = sp.server.getTickCount();
        Frozen f = FROZEN.get(sp.getUUID());
        if (f != null) {
            if (now >= f.until) {
                FROZEN.remove(sp.getUUID());
            } else if (sp.position().distanceToSqr(f.pos) > 0.01) {
                sp.teleportTo(f.pos.x, f.pos.y, f.pos.z);
                sp.setDeltaMovement(Vec3.ZERO);
            }
        }
        if (sp.tickCount % 12 == 0) {
            walkingSounds(sp);
        }
        if (sp.tickCount % 20 == 0) {
            secondTick(sp);
        }
    }

    @SubscribeEvent
    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
        FROZEN.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            FROZEN.remove(sp.getUUID());
            sp.setForcedPose(null);
            sp.setNoGravity(false);
            STATES.remove(sp.getUUID());
        }
    }

    // ------------------------------------------------------------------ per player, every second

    private static St state(ServerPlayer sp) {
        return STATES.computeIfAbsent(sp.getUUID(), id -> {
            St s = new St();
            s.inside = sp.getPersistentData().getInt("hm_inside");
            return s;
        });
    }

    private static int amp(ServerPlayer sp) {
        MobEffectInstance e = sp.getEffect(Registry.HAUNTED.get());
        return e == null ? -1 : e.getAmplifier();
    }

    private void secondTick(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        St st = state(sp);
        BlockPos pos = sp.blockPosition();
        StructureStart start = Mansion.startAt(level, pos);
        boolean inMansion = start != null;
        boolean indoor = inMansion && !level.canSeeSky(pos.above());
        st.indoor = indoor;

        if (sp.isSpectator()) {
            return;
        }
        int a = amp(sp);
        boolean haunted = a >= 0;

        if (indoor) {
            st.inside += 20;
            if (!haunted && st.inside >= ENTER_TICKS) {
                applyHaunted(sp, level, start);
                haunted = true;
                a = 0;
            }
            ambient(sp, level, st);
        } else {
            st.inside = Math.max(0, st.inside - 10);
        }
        sp.getPersistentData().putInt("hm_inside", st.inside);

        if (inMansion) {
            crying(sp, level, start, st);
        }

        if (haunted) {
            st.hauntSecs++;
            if (st.hauntSecs % 150 == 0 && a < 4) {
                a++;
                sp.addEffect(new MobEffectInstance(Registry.HAUNTED.get(), EFFECT_TICKS, a, false, true, true));
                sp.displayClientMessage(Component.literal("\u00a78It is getting closer."), true);
            }
            MobEffectInstance e = sp.getEffect(Registry.HAUNTED.get());
            if (e != null && e.getDuration() < 6000 && indoor) {
                sp.addEffect(new MobEffectInstance(Registry.HAUNTED.get(), EFFECT_TICKS, a, false, true, true));
            }
            long now = sp.server.getTickCount();
            if (now >= st.busyUntil && !sp.isDeadOrDying()) {
                st.nextMinor--;
                if (st.nextMinor <= 0) {
                    st.nextMinor = Math.max(10, (int) ((50 - 9 * a) * (0.7 + R.nextDouble() * 0.6)));
                    minorHaunt(sp, a);
                    st.minors++;
                    if (st.minors >= st.mainAfter) {
                        st.minors = 0;
                        st.mainAfter = 3 + R.nextInt(3);
                        mainEvent(sp, st);
                    }
                }
            }
        } else {
            st.hauntSecs = 0;
        }
    }

    /** Applies the effect and remembers the front door of this mansion for later. */
    public static void applyHaunted(ServerPlayer sp, ServerLevel level, StructureStart start) {
        sp.addEffect(new MobEffectInstance(Registry.HAUNTED.get(), EFFECT_TICKS, 0, false, true, true));
        sp.playNotifySound(Registry.WHISPER.get(), SoundSource.AMBIENT, 1.0F, 0.8F);
        sp.displayClientMessage(Component.literal("\u00a75You are being haunted."), true);
        if (start != null) {
            Mansion.Info info = Mansion.info(level, start);
            if (info.frontDoor != null) {
                CompoundTag t = sp.getPersistentData();
                t.putInt("hm_dx", info.frontDoor.getX());
                t.putInt("hm_dy", info.frontDoor.getY());
                t.putInt("hm_dz", info.frontDoor.getZ());
                t.putInt("hm_df", info.doorFacing.get3DDataValue());
                t.putString("hm_dim", level.dimension().location().toString());
            }
        }
        STATES.remove(sp.getUUID());
        St st = state(sp);
        st.inside = ENTER_TICKS;
    }

    // ------------------------------------------------------------------ the mansion itself: sounds and the crying man

    private void walkingSounds(ServerPlayer sp) {
        St st = STATES.get(sp.getUUID());
        if (st == null || !st.indoor) {
            return;
        }
        Vec3 p = sp.position();
        boolean moved = p.distanceToSqr(st.lastPos) > 0.5;
        st.lastPos = p;
        if (moved && sp.onGround() && R.nextFloat() < 0.35F) {
            sp.serverLevel().playSound(null, sp.blockPosition(), Registry.CREAK.get(), SoundSource.AMBIENT,
                    0.45F + R.nextFloat() * 0.3F, 0.7F + R.nextFloat() * 0.5F);
        }
    }

    private void ambient(ServerPlayer sp, ServerLevel level, St st) {
        if (R.nextFloat() < 0.07F) {
            SoundEvent[] pool = {Registry.CREAK.get(), Registry.WHISPER.get(), Registry.DRONE.get(), Registry.SCRATCH.get(), Registry.CREAK.get()};
            SoundEvent s = pool[R.nextInt(pool.length)];
            double a = R.nextDouble() * Math.PI * 2.0;
            double d = 4.0 + R.nextDouble() * 6.0;
            level.playSound(null, sp.getX() + Math.cos(a) * d, sp.getY() + 1.0, sp.getZ() + Math.sin(a) * d, s,
                    SoundSource.AMBIENT, 0.5F + R.nextFloat() * 0.4F, 0.75F + R.nextFloat() * 0.4F);
        }
    }

    private void crying(ServerPlayer sp, ServerLevel level, StructureStart start, St st) {
        Mansion.Info info = Mansion.info(level, start);
        if (info.cryPos == null) {
            return;
        }
        AABB area = new AABB(info.cryPos, info.cryPos).inflate(3.0, 3.0, 3.0);
        List<LongMan> men = level.getEntitiesOfClass(LongMan.class, start.getBoundingBox() == null ? area
                : new AABB(start.getBoundingBox().minX(), start.getBoundingBox().minY(), start.getBoundingBox().minZ(),
                start.getBoundingBox().maxX() + 1, start.getBoundingBox().maxY() + 1, start.getBoundingBox().maxZ() + 1));
        LongMan crier = null;
        boolean any = !men.isEmpty();
        for (LongMan m : men) {
            if (m.isCrying()) {
                crier = m;
            }
        }
        String key = start.getBoundingBox().minX() + "," + start.getBoundingBox().minZ();
        if (!any) {
            Long until = CRY_COOLDOWN.get(key);
            if (until == null || sp.server.getTickCount() > until) {
                LongMan m = LongMan.spawn(level, info.cryPos, LongMan.CRY, null);
                m.setHome(info.cryPos);
                m.faceYaw(info.cryYaw);
                CRY_COOLDOWN.put(key, sp.server.getTickCount() + 20L * 60 * 5);
            }
            return;
        }
        if (crier == null) {
            return;
        }
        st.cryTimer -= 20;
        if (st.cryTimer <= 0) {
            st.cryTimer = 120 + R.nextInt(160);
            level.playSound(null, info.cryPos.x, info.cryPos.y + 0.5, info.cryPos.z, Registry.CRY.get(), SoundSource.AMBIENT,
                    1.0F, 0.92F + R.nextFloat() * 0.16F);
        }
        double dx = sp.getX() - info.cryPos.x;
        double dz = sp.getZ() - info.cryPos.z;
        if (Math.abs(sp.getY() - info.cryPos.y) < 3.0 && dx * dx + dz * dz < 3.6 * 3.6 && !sp.isCreative()) {
            crier.setTargetPlayer(sp);
            crier.wakeUp();
            level.playSound(null, info.cryPos.x, info.cryPos.y, info.cryPos.z, Registry.DRONE.get(), SoundSource.HOSTILE, 1.5F, 0.6F);
        }
    }

    // ------------------------------------------------------------------ small hauntings

    public static void minorHaunt(ServerPlayer sp, int amp) {
        List<Runnable> pool = new ArrayList<>();
        pool.add(() -> deadRats(sp, 2 + amp));
        pool.add(() -> deadRats(sp, 2 + amp));
        pool.add(() -> windowSpiders(sp, 1 + amp));
        pool.add(() -> windowSpiders(sp, 1 + amp));
        pool.add(() -> doorHaunt(sp));
        pool.add(() -> footsteps(sp));
        pool.add(() -> whisper(sp, 0.9F));
        pool.add(() -> wallKnock(sp));
        pool.add(() -> candles(sp));
        pool.add(() -> scratch(sp));
        if (amp >= 1) {
            pool.add(() -> darkness(sp, 60 + amp * 30));
            pool.add(() -> message(sp));
            pool.add(() -> breath(sp));
        }
        if (amp >= 2) {
            pool.add(() -> heartbeat(sp));
            pool.add(() -> bloodDrip(sp));
            pool.add(() -> footsteps(sp));
            pool.add(() -> doorHaunt(sp));
        }
        if (amp >= 3) {
            pool.add(() -> glimpse(sp));
            pool.add(() -> deadRats(sp, 8));
            pool.add(() -> windowSpiders(sp, 6));
            pool.add(() -> scare(sp));
        }
        if (amp >= 4) {
            pool.add(() -> glimpse(sp));
            pool.add(() -> scare(sp));
            pool.add(() -> sp.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0, false, false, false)));
        }
        pool.get(R.nextInt(pool.size())).run();
    }

    private static void cmd(ServerLevel level, String command) {
        MinecraftServer server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput().withLevel(level), command);
    }

    private static BlockPos nearestDoor(ServerLevel level, BlockPos around, int radius, int notThis) {
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(around.offset(-radius, -3, -radius), around.offset(radius, 3, radius))) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                double d = p.distSqr(around);
                if (d < bestD && d >= notThis) {
                    bestD = d;
                    best = p.immutable();
                }
            }
        }
        return best;
    }

    private static List<BlockPos> doorsNear(ServerLevel level, BlockPos around, int radius) {
        List<BlockPos> list = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(around.offset(-radius, -3, -radius), around.offset(radius, 3, radius))) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                list.add(p.immutable());
            }
        }
        list.sort((x, y) -> Double.compare(x.distSqr(around), y.distSqr(around)));
        return list;
    }

    /** Which side of the door the player is on: +1 along the door's facing, -1 against it. */
    private static int sideOf(BlockPos door, BlockState state, ServerPlayer sp) {
        Direction f = state.getValue(DoorBlock.FACING);
        double dot = (sp.getX() - (door.getX() + 0.5)) * f.getStepX() + (sp.getZ() - (door.getZ() + 0.5)) * f.getStepZ();
        return dot >= 0 ? 1 : -1;
    }

    // ---- dead rats on the floor in front of a door
    private static void deadRats(ServerPlayer sp, int count) {
        ServerLevel level = sp.serverLevel();
        BlockPos door = nearestDoor(level, sp.blockPosition(), 16, 0);
        Vec3 base;
        if (door != null) {
            BlockState s = level.getBlockState(door);
            int side = sideOf(door, s, sp);
            Direction f = s.getValue(DoorBlock.FACING);
            base = new Vec3(door.getX() + 0.5 + f.getStepX() * 0.9 * side, door.getY() + 0.02, door.getZ() + 0.5 + f.getStepZ() * 0.9 * side);
        } else {
            Vec3 back = sp.getLookAngle().scale(-3.0);
            base = new Vec3(sp.getX() + back.x, sp.getY() + 0.02, sp.getZ() + back.z);
        }
        List<String> tags = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            double x = base.x + (R.nextDouble() - 0.5) * 1.3;
            double z = base.z + (R.nextDouble() - 0.5) * 1.3;
            String tag = "hm_rat_" + Math.abs(R.nextInt());
            tags.add(tag);
            cmd(level, String.format(java.util.Locale.ROOT,
                    "summon item_display %.3f %.3f %.3f {item:{id:\"hollowmanor:dead_rat\",Count:1b},item_display:\"fixed\","
                            + "transformation:{left_rotation:[-0.7071f,0f,0f,0.7071f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[0.6f,0.6f,0.6f]},"
                            + "Rotation:[%.1ff,0f],Tags:[\"hm_haunt\",\"%s\"]}", x, base.y + 0.03, z, R.nextFloat() * 360.0F, tag));
        }
        level.playSound(null, BlockPos.containing(base), SoundEvents.WOOL_PLACE, SoundSource.AMBIENT, 1.2F, 0.6F);
        Scheduler.later(20 * 60 * 6, () -> {
            for (String t : tags) {
                cmd(level, "kill @e[tag=" + t + "]");
            }
        });
    }

    // ---- spiders crawling on a window pane
    private static void windowSpiders(ServerPlayer sp, int count) {
        ServerLevel level = sp.serverLevel();
        BlockPos center = sp.blockPosition();
        List<BlockPos> panes = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(center.offset(-9, -2, -9), center.offset(9, 3, 9))) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof IronBarsBlock && s.getBlock() != net.minecraft.world.level.block.Blocks.IRON_BARS) {
                panes.add(p.immutable());
            }
        }
        if (panes.isEmpty()) {
            return;
        }
        BlockPos pane = panes.get(R.nextInt(panes.size()));
        BlockState ps = level.getBlockState(pane);
        boolean alongX = ps.getValue(IronBarsBlock.EAST) || ps.getValue(IronBarsBlock.WEST);
        // the face away from the player, so it is seen through the glass
        double nx = alongX ? 0.0 : 1.0;
        double nz = alongX ? 1.0 : 0.0;
        double side = ((sp.getX() - (pane.getX() + 0.5)) * nx + (sp.getZ() - (pane.getZ() + 0.5)) * nz) >= 0 ? -1.0 : 1.0;
        double yaw = alongX ? (side > 0 ? 0.0 : 180.0) : (side > 0 ? -90.0 : 90.0);
        List<String> tags = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            String tag = "hm_spider_" + Math.abs(R.nextInt());
            tags.add(tag);
            double x = pane.getX() + 0.5 + nx * 0.13 * side + (alongX ? (R.nextDouble() - 0.5) * 0.8 : 0.0);
            double z = pane.getZ() + 0.5 + nz * 0.13 * side + (alongX ? 0.0 : (R.nextDouble() - 0.5) * 0.8);
            double y = pane.getY() + 0.3 + R.nextDouble() * 0.7;
            cmd(level, String.format(java.util.Locale.ROOT,
                    "summon item_display %.3f %.3f %.3f {item:{id:\"hollowmanor:window_spider\",Count:1b},item_display:\"fixed\","
                            + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[0.55f,0.55f,0.55f]},"
                            + "Rotation:[%.1ff,0f],Tags:[\"hm_haunt\",\"%s\"]}", x, y, z, (float) yaw, tag));
            crawl(level, tag, x, y, z, alongX, 0);
        }
        Scheduler.later(70, () -> {
            for (String t : tags) {
                cmd(level, "kill @e[tag=" + t + "]");
            }
        });
        level.playSound(null, pane, SoundEvents.SPIDER_AMBIENT, SoundSource.HOSTILE, 0.6F, 1.2F);
    }

    private static void crawl(ServerLevel level, String tag, double x, double y, double z, boolean alongX, int step) {
        if (step >= 28) {
            return;
        }
        double dx = (alongX ? 1.0 : 0.0) * (R.nextDouble() - 0.45) * 0.28;
        double dz = (alongX ? 0.0 : 1.0) * (R.nextDouble() - 0.45) * 0.28;
        double dy = (R.nextDouble() - 0.5) * 0.25;
        double nx = x + dx;
        double ny = Math.max(y + dy, y - 0.3);
        double nz = z + dz;
        Scheduler.later(2, () -> {
            cmd(level, String.format(java.util.Locale.ROOT, "tp @e[tag=%s] %.3f %.3f %.3f", tag, nx, ny, nz));
            if (step % 4 == 0) {
                level.playSound(null, BlockPos.containing(nx, ny, nz), SoundEvents.SPIDER_STEP, SoundSource.HOSTILE, 0.4F, 1.4F);
            }
            crawl(level, tag, nx, ny, nz, alongX, step + 1);
        });
    }

    // ---- doors
    private static void doorHaunt(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        List<BlockPos> doors = doorsNear(level, sp.blockPosition(), 14);
        if (doors.isEmpty()) {
            return;
        }
        BlockPos p = doors.get(R.nextInt(Math.min(doors.size(), 4)));
        BlockState s = level.getBlockState(p);
        if (!(s.getBlock() instanceof DoorBlock d) || s.getBlock() == net.minecraft.world.level.block.Blocks.IRON_DOOR) {
            return;
        }
        boolean open = s.getValue(DoorBlock.OPEN);
        if (open) {
            d.setOpen(null, level, s, p, false);
            level.playSound(null, p, SoundEvents.WOODEN_DOOR_CLOSE, SoundSource.BLOCKS, 2.0F, 0.6F);
        } else {
            d.setOpen(null, level, s, p, true);
            level.playSound(null, p, Registry.CREAK.get(), SoundSource.BLOCKS, 1.2F, 0.7F);
        }
    }

    // ---- sounds
    private static void footsteps(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        Vec3 back = sp.getLookAngle().multiply(1, 0, 1).normalize().scale(-1.0);
        for (int i = 0; i < 6; i++) {
            final int k = i;
            Scheduler.later(i * 9, () -> {
                double d = 8.0 - k * 1.2;
                level.playSound(null, sp.getX() + back.x * d, sp.getY(), sp.getZ() + back.z * d, Registry.STEP.get(),
                        SoundSource.HOSTILE, 0.8F, 0.9F);
            });
        }
    }

    private static void whisper(ServerPlayer sp, float vol) {
        double a = R.nextDouble() * Math.PI * 2.0;
        sp.serverLevel().playSound(null, sp.getX() + Math.cos(a) * 1.5, sp.getEyeY(), sp.getZ() + Math.sin(a) * 1.5,
                Registry.WHISPER.get(), SoundSource.HOSTILE, vol, 0.8F + R.nextFloat() * 0.3F);
    }

    private static void wallKnock(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        double a = R.nextDouble() * Math.PI * 2.0;
        double x = sp.getX() + Math.cos(a) * 4.0;
        double z = sp.getZ() + Math.sin(a) * 4.0;
        for (int i = 0; i < 3; i++) {
            Scheduler.later(i * 8, () -> level.playSound(null, x, sp.getY() + 1.0, z, Registry.KNOCK.get(), SoundSource.HOSTILE, 1.3F, 0.8F));
        }
    }

    private static void scratch(ServerPlayer sp) {
        double a = R.nextDouble() * Math.PI * 2.0;
        sp.serverLevel().playSound(null, sp.getX() + Math.cos(a) * 3.0, sp.getY() + 1.0, sp.getZ() + Math.sin(a) * 3.0,
                Registry.SCRATCH.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
    }

    private static void heartbeat(ServerPlayer sp) {
        sp.playNotifySound(Registry.HEARTBEAT.get(), SoundSource.HOSTILE, 1.0F, 1.0F);
    }

    private static void breath(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        Vec3 back = sp.getLookAngle().multiply(1, 0, 1).normalize().scale(-0.6);
        level.sendParticles(ParticleTypes.SMOKE, sp.getX() + back.x, sp.getEyeY() - 0.2, sp.getZ() + back.z, 8, 0.1, 0.1, 0.1, 0.01);
        whisper(sp, 1.2F);
    }

    private static void bloodDrip(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        DustParticleOptions red = new DustParticleOptions(new org.joml.Vector3f(0.5F, 0.0F, 0.0F), 1.4F);
        for (int i = 0; i < 25; i++) {
            Scheduler.later(i * 3, () -> level.sendParticles(red, sp.getX() + (R.nextDouble() - 0.5) * 2.0, sp.getY() + 2.3,
                    sp.getZ() + (R.nextDouble() - 0.5) * 2.0, 2, 0.05, 0.0, 0.05, 0.0));
        }
    }

    private static void darkness(ServerPlayer sp, int ticks) {
        sp.addEffect(new MobEffectInstance(MobEffects.DARKNESS, ticks, 0, false, false, false));
        sp.playNotifySound(Registry.DRONE.get(), SoundSource.HOSTILE, 1.0F, 0.7F);
    }

    private static final String[] LINES = {"it is behind you", "do not look", "you should not have come in", "i can hear you breathing",
            "stay still", "he is tall", "i can see you", "run"};

    private static void message(ServerPlayer sp) {
        sp.displayClientMessage(Component.literal("\u00a74\u00a7o" + LINES[R.nextInt(LINES.length)]), true);
    }

    private static void candles(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        BlockPos c = sp.blockPosition();
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-8, -2, -8), c.offset(8, 3, 8))) {
            BlockState s = level.getBlockState(p);
            if (s.getBlock() instanceof CandleBlock && !s.getValue(CandleBlock.LIT) && n < 6) {
                level.setBlock(p, s.setValue(CandleBlock.LIT, true), 3);
                n++;
            }
        }
        if (n > 0) {
            level.playSound(null, c, SoundEvents.FIRECHARGE_USE, SoundSource.AMBIENT, 0.6F, 0.5F);
        }
    }

    private static void scare(ServerPlayer sp) {
        sp.playNotifySound(Registry.SCREECH.get(), SoundSource.HOSTILE, 0.9F, 1.0F);
        sp.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 25, 0, false, false, false));
    }

    /** He is seen for a moment, then gone. */
    private static void glimpse(ServerPlayer sp) {
        ServerLevel level = sp.serverLevel();
        Vec3 spot = findWatchSpot(level, sp, 10.0, 22.0);
        if (spot == null) {
            return;
        }
        LongMan m = LongMan.spawn(level, spot, LongMan.IDLE, sp);
        Scheduler.later(50, () -> {
            if (m.isAlive()) {
                m.vanish();
            }
        });
    }

    // ------------------------------------------------------------------ main events

    private static void mainEvent(ServerPlayer sp, St st) {
        st.mains++;
        if (st.mains <= 2) {
            watch(sp, st);
            return;
        }
        double r = R.nextDouble();
        if (r < 0.8) {
            if (r < 0.45) {
                if (!knock(sp, st)) {
                    hide(sp, st);
                }
            } else {
                hide(sp, st);
            }
        } else if (R.nextBoolean()) {
            stalk(sp, st);
        } else {
            watch(sp, st);
        }
    }

    public static void forceEvent(ServerPlayer sp, String name) {
        St st = state(sp);
        switch (name) {
            case "watch" -> watch(sp, st);
            case "stalk" -> stalk(sp, st);
            case "knock" -> {
                if (!knock(sp, st)) {
                    sp.displayClientMessage(Component.literal("No door nearby for the knocking event."), false);
                }
            }
            case "hide" -> hide(sp, st);
            case "minor" -> minorHaunt(sp, Math.max(0, amp(sp)));
            case "rats" -> deadRats(sp, 5);
            case "spiders" -> windowSpiders(sp, 4);
            case "door" -> doorHaunt(sp);
            case "steps" -> footsteps(sp);
            case "glimpse" -> glimpse(sp);
            default -> {
            }
        }
    }

    /** A spot at the edge of sight where he can stand and be seen. */
    public static Vec3 findWatchSpot(ServerLevel level, ServerPlayer sp, double min, double max) {
        for (int i = 0; i < 50; i++) {
            double a = R.nextDouble() * Math.PI * 2.0;
            double d = min + R.nextDouble() * (max - min);
            double x = sp.getX() + Math.cos(a) * d;
            double z = sp.getZ() + Math.sin(a) * d;
            BlockPos bp = BlockPos.containing(x, sp.getY(), z);
            if (!level.hasChunkAt(bp)) {
                continue;
            }
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bp.getX(), bp.getZ());
            BlockPos ground = new BlockPos(bp.getX(), y - 1, bp.getZ());
            if (!level.getBlockState(ground).blocksMotion() || !level.getFluidState(ground.above()).isEmpty()) {
                continue;
            }
            if (Math.abs(y - sp.getY()) > 14) {
                continue;
            }
            Vec3 feet = new Vec3(bp.getX() + 0.5, y, bp.getZ() + 0.5);
            Vec3 head = feet.add(0.0, 6.0, 0.0);
            BlockHitResult hit = level.clip(new ClipContext(sp.getEyePosition(), head, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, sp));
            if (hit.getType() == HitResult.Type.MISS || hit.getLocation().distanceTo(head) < 4.0) {
                return feet;
            }
        }
        return null;
    }

    private static void busy(ServerPlayer sp, St st, int seconds) {
        st.busyUntil = sp.server.getTickCount() + seconds * 20L;
    }

    private static void watch(ServerPlayer sp, St st) {
        ServerLevel level = sp.serverLevel();
        Vec3 spot = findWatchSpot(level, sp, 38.0, 60.0);
        if (spot == null) {
            spot = findWatchSpot(level, sp, 18.0, 36.0);
        }
        if (spot == null) {
            return;
        }
        LongMan.spawn(level, spot, LongMan.WATCH, sp);
        sp.playNotifySound(Registry.DRONE.get(), SoundSource.HOSTILE, 0.6F, 0.6F);
        busy(sp, st, 45);
    }

    private static void stalk(ServerPlayer sp, St st) {
        ServerLevel level = sp.serverLevel();
        Vec3 spot = findWatchSpot(level, sp, 28.0, 42.0);
        if (spot == null) {
            return;
        }
        LongMan.spawn(level, spot, LongMan.STALK, sp);
        busy(sp, st, 70);
    }

    private static boolean knock(ServerPlayer sp, St st) {
        ServerLevel level = sp.serverLevel();
        List<BlockPos> doors = doorsNear(level, sp.blockPosition(), 24);
        for (BlockPos door : doors) {
            BlockState s = level.getBlockState(door);
            if (s.getBlock() == net.minecraft.world.level.block.Blocks.IRON_DOOR || s.getValue(DoorBlock.OPEN)) {
                continue;
            }
            Direction f = s.getValue(DoorBlock.FACING);
            int side = sideOf(door, s, sp);
            Direction out = side > 0 ? f.getOpposite() : f;   // he stands on the side away from the player
            Vec3 stand = new Vec3(door.getX() + 0.5 + out.getStepX() * 1.4, door.getY(), door.getZ() + 0.5 + out.getStepZ() * 1.4);
            if (!standable(level, stand)) {
                continue;
            }
            Vec3 start = stand;
            for (int d = 14; d >= 6; d -= 2) {
                Vec3 far = new Vec3(stand.x + out.getStepX() * d, stand.y, stand.z + out.getStepZ() * d);
                if (standable(level, far)) {
                    start = far;
                    break;
                }
            }
            LongMan m = LongMan.spawn(level, start, LongMan.APPROACH, sp);
            m.setDoor(door, out, stand);
            sp.playNotifySound(Registry.DRONE.get(), SoundSource.HOSTILE, 0.8F, 0.5F);
            busy(sp, st, 120);
            return true;
        }
        return false;
    }

    private static boolean standable(ServerLevel level, Vec3 p) {
        BlockPos below = BlockPos.containing(p.x, p.y - 0.5, p.z);
        if (!level.getBlockState(below).blocksMotion()) {
            return false;
        }
        AABB box = new AABB(p.x - 0.4, p.y + 0.02, p.z - 0.4, p.x + 0.4, p.y + 1.95, p.z + 0.4);
        return level.noCollision(box);
    }

    private static void hide(ServerPlayer sp, St st) {
        ServerLevel level = sp.serverLevel();
        Vec3 spot = findWatchSpot(level, sp, 30.0, 48.0);
        if (spot == null) {
            spot = findWatchSpot(level, sp, 18.0, 30.0);
        }
        if (spot == null) {
            return;
        }
        LongMan m = LongMan.spawn(level, spot, LongMan.IDLE, sp);
        m.setHuntFromAfar(true);
        busy(sp, st, 150);
        countdown(sp, m, 30);
    }

    private static void countdown(ServerPlayer sp, LongMan m, int left) {
        if (!sp.isAlive() || !m.isAlive()) {
            return;
        }
        if (left <= 0) {
            sp.displayClientMessage(Component.literal("\u00a74\u00a7lHe is here."), true);
            m.hunt(sp);
            return;
        }
        sp.displayClientMessage(Component.literal("\u00a7cHide, he is coming in " + left + " seconds"), true);
        if (left % 4 == 0 || left <= 5) {
            sp.playNotifySound(Registry.HEARTBEAT.get(), SoundSource.HOSTILE, 1.0F, left <= 10 ? 1.3F : 1.0F);
        }
        Scheduler.later(20, () -> countdown(sp, m, left - 1));
    }

    // ------------------------------------------------------------------ being taken

    public static void freeze(ServerPlayer p, int ticks, Vec3 at) {
        Frozen f = new Frozen();
        f.pos = at == null ? p.position() : at;
        f.until = p.server.getTickCount() + ticks;
        FROZEN.put(p.getUUID(), f);
    }

    /** Moves the victim while he drags them. */
    public static void pull(ServerPlayer v, double x, double y, double z) {
        FROZEN.remove(v.getUUID());
        v.setForcedPose(Pose.SWIMMING);
        v.fallDistance = 0.0F;
        v.teleportTo(x, y, z);
        v.setDeltaMovement(Vec3.ZERO);
    }

    public static void beginDrag(ServerPlayer v, LongMan man) {
        v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 200, 10, false, false, false));
        v.displayClientMessage(Component.literal("\u00a74He has you by the legs."), true);
        for (ServerPlayer other : man.playersNear(64.0)) {
            if (other != v) {
                other.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 170, 0, false, false, false));
                other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 170, 10, false, false, false));
                freeze(other, 160, null);
            }
        }
        Scheduler.later(110, () -> {
            if (v.isAlive()) {
                v.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 120, 0, false, false, false));
            }
        });
    }

    /** The end of the drag: black screen, then hanging upside down from the mansion door, then a fall. */
    public static void endDrag(ServerPlayer v) {
        v.setForcedPose(null);
        v.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        CompoundTag t = v.getPersistentData();
        if (!t.contains("hm_dx")) {
            return;
        }
        MinecraftServer server = v.server;
        ResourceKey<Level> dim = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(t.getString("hm_dim")));
        ServerLevel level = server.getLevel(dim);
        if (level == null) {
            level = v.serverLevel();
        }
        BlockPos door = new BlockPos(t.getInt("hm_dx"), t.getInt("hm_dy"), t.getInt("hm_dz"));
        Direction out = Direction.from3DDataValue(t.getInt("hm_df"));
        Vec3 hang = new Vec3(door.getX() + 0.5 + out.getStepX() * 1.4, door.getY() + 0.7, door.getZ() + 0.5 + out.getStepZ() * 1.4);
        float yaw = out.getOpposite().toYRot();
        v.teleportTo(level, hang.x, hang.y, hang.z, yaw, 0.0F);
        v.fallDistance = 0.0F;
        v.setNoGravity(true);
        v.addEffect(new MobEffectInstance(Registry.HANGING.get(), 85, 0, false, false, true));
        v.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, false, false));
        freeze(v, 85, hang);
        Scheduler.later(80, () -> {
            v.setNoGravity(false);
            v.removeEffect(Registry.HANGING.get());
            v.fallDistance = 0.0F;
            v.addEffect(new MobEffectInstance(Registry.COLLAPSED.get(), 42, 0, false, false, true));
            v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 42, 10, false, false, false));
        });
    }
}
