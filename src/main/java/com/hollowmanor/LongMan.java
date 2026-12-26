package com.hollowmanor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.List;
import java.util.UUID;

/**
 * The Long Man. Seven blocks tall, and he folds himself down to fit through doors and under low ceilings.
 * The server side runs a small state machine; the client side only blends between poses (see LongManModel).
 */
public class LongMan extends PathfinderMob {
    public static final EntityDataAccessor<Integer> DATA_STATE = SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Float> DATA_HEIGHT = SynchedEntityData.defineId(LongMan.class, EntityDataSerializers.FLOAT);

    public static final int IDLE = 0, WATCH = 1, STALK = 2, APPROACH = 3, KNOCK = 4, GRAB = 5, DRAG = 6, CRY = 7,
            RISE = 8, CHASE = 9, SEARCH = 10, LEAVE = 11, PEEK = 12;
    public static final int STATES = 13;

    public static final float FULL = 7.0F;
    public static final float MIN = 1.0F;

    // ---- server side
    private UUID target;
    private int stateTicks = 0;
    private int life = 0;
    private BlockPos door;
    private Direction outward = Direction.NORTH;
    private Vec3 stand = Vec3.ZERO;
    private Vec3 home = null;
    private UUID victim;
    private Vec3 dragDest = Vec3.ZERO;
    private Vec3 searchCenter = Vec3.ZERO;
    private BlockPos hideSpot = null;
    private int lookedTicks = 0;
    private boolean waitingToBend = false;
    private boolean huntFromAfar = false;
    private boolean ambush = false;
    private int repath = 0;
    private int outsideTicks = 0;

    // ---- client side (animation)
    public int clientAge = 0;
    public final float[] weights = new float[STATES];
    public float heightPrev = FULL;
    public float heightCur = FULL;

    public LongMan(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        setPersistenceRequired();
        if (getNavigation() instanceof GroundPathNavigation nav) {
            nav.setCanOpenDoors(true);
            nav.setCanPassDoors(true);
        }
        weights[IDLE] = 1.0F;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 1000.0D)
                .add(Attributes.MOVEMENT_SPEED, 0.22D)
                .add(Attributes.FOLLOW_RANGE, 64.0D);
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        return new LongNavigation(this, level);
    }

    /** Path finding treats him as a short creature, so it plans through doors and low gaps; the real size is bent to fit. */
    private static final class LongNavigation extends GroundPathNavigation {
        LongNavigation(net.minecraft.world.entity.Mob mob, Level level) {
            super(mob, level);
        }

        @Override
        protected PathFinder createPathFinder(int maxVisitedNodes) {
            this.nodeEvaluator = new ShortEvaluator();
            this.nodeEvaluator.setCanPassDoors(true);
            return new PathFinder(this.nodeEvaluator, maxVisitedNodes);
        }
    }

    private static final class ShortEvaluator extends WalkNodeEvaluator {
        @Override
        public void prepare(PathNavigationRegion region, net.minecraft.world.entity.Mob mob) {
            super.prepare(region, mob);
            this.entityHeight = 1;
        }
    }

    // ------------------------------------------------------------------ data and size

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(DATA_STATE, IDLE);
        entityData.define(DATA_HEIGHT, FULL);
    }

    public int state() {
        return entityData.get(DATA_STATE);
    }

    public void setState(int s) {
        if (state() != s) {
            entityData.set(DATA_STATE, s);
            stateTicks = 0;
            lookedTicks = 0;
        }
    }

    public float bodyHeight() {
        return entityData.get(DATA_HEIGHT);
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.scalable(0.8F, Mth.clamp(entityData.get(DATA_HEIGHT), MIN, FULL));
    }

    @Override
    protected float getStandingEyeHeight(Pose pose, EntityDimensions dimensions) {
        return dimensions.height * 0.94F;
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_HEIGHT.equals(key)) {
            refreshDimensions();
        }
        if (DATA_STATE.equals(key)) {
            clientAge = 0;
        }
    }

    @Override
    public boolean isInWall() {
        return false;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource source) {
        return !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean canBeLeashed(Player player) {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(Registry.STEP.get(), 1.0F, 0.8F + random.nextFloat() * 0.15F);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("State", state());
        if (home != null) {
            tag.putDouble("hx", home.x);
            tag.putDouble("hy", home.y);
            tag.putDouble("hz", home.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.contains("hx")) {
            home = new Vec3(tag.getDouble("hx"), tag.getDouble("hy"), tag.getDouble("hz"));
        }
        // after a reload everything but the crying man is forgotten
        entityData.set(DATA_STATE, tag.getInt("State") == CRY ? CRY : LEAVE);
    }

    // ------------------------------------------------------------------ setup used by the haunting system

    public static LongMan spawn(ServerLevel level, Vec3 pos, int state, ServerPlayer target) {
        LongMan m = new LongMan(Registry.LONG_MAN.get(), level);
        m.moveTo(pos.x, pos.y, pos.z, level.random.nextFloat() * 360.0F, 0.0F);
        if (target != null) {
            m.target = target.getUUID();
            double dx = target.getX() - pos.x;
            double dz = target.getZ() - pos.z;
            float yaw = (float) (Mth.atan2(dz, dx) * (180.0D / Math.PI)) - 90.0F;
            m.setYRot(yaw);
            m.yBodyRot = yaw;
            m.yHeadRot = yaw;
        }
        m.entityData.set(DATA_STATE, state);
        m.entityData.set(DATA_HEIGHT, clearanceAt(level, m, pos.x, pos.y, pos.z, FULL));
        m.refreshDimensions();
        level.addFreshEntity(m);
        return m;
    }

    public void setTargetPlayer(ServerPlayer p) {
        target = p == null ? null : p.getUUID();
    }

    public void setDoor(BlockPos doorPos, Direction out, Vec3 standPos) {
        door = doorPos;
        outward = out;
        stand = standPos;
    }

    public void setHome(Vec3 pos) {
        home = pos;
    }

    public void faceYaw(float y) {
        setYRot(y);
        yRotO = y;
        yBodyRot = y;
        yBodyRotO = y;
        yHeadRot = y;
        yHeadRotO = y;
    }

    public boolean isCrying() {
        return state() == CRY;
    }

    public void setAmbush(boolean b) {
        ambush = b;
    }

    /** He stands still in a room, bent to fit. Look at him for a moment, or come too close, and the chase begins. */
    private void tickAmbush(ServerPlayer p) {
        if (p == null || !p.isAlive()) {
            if (stateTicks > 200) {
                vanish();
            }
            return;
        }
        faceToward(p.getX(), p.getZ(), 6.0F);
        lookAtPlayer(p);
        if (lookedAtBy(p)) {
            lookedTicks++;
        } else if (lookedTicks > 0 && tickCount % 4 == 0) {
            lookedTicks--;
        }
        if (lookedTicks == 8) {
            p.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.4F, 0.8F);
        }
        if (lookedTicks >= 30 || distanceTo(p) < 4.5F) {
            ambush = false;
            p.playNotifySound(Registry.SCREECH.get(), SoundSource.HOSTILE, 1.0F, 0.7F);
            hunt(p);
            return;
        }
        if (stateTicks > 2400) {
            vanish();
        }
    }

    public void setHuntFromAfar(boolean b) {
        huntFromAfar = b;
    }

    /** Called when somebody walks into the crying room. */
    public void wakeUp() {
        if (state() == CRY) {
            setState(RISE);
        }
    }

    public void hunt(ServerPlayer p) {
        target = p.getUUID();
        setState(CHASE);
    }

    private ServerPlayer targetPlayer() {
        if (target == null || !(level() instanceof ServerLevel sl)) {
            return null;
        }
        Player p = sl.getPlayerByUUID(target);
        return p instanceof ServerPlayer sp && sp.isAlive() && !sp.isSpectator() ? sp : null;
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide) {
            clientTick();
        } else {
            serverTick();
        }
    }

    private void clientTick() {
        clientAge++;
        int s = state();
        for (int i = 0; i < STATES; i++) {
            float goal = i == s ? 1.0F : 0.0F;
            weights[i] += Mth.clamp(goal - weights[i], -0.05F, 0.05F);
        }
        heightPrev = heightCur;
        heightCur += (bodyHeight() - heightCur) * 0.4F;
    }

    private void serverTick() {
        life++;
        stateTicks++;
        ServerPlayer tp = targetPlayer();
        updateHeight();

        switch (state()) {
            case WATCH -> tickWatch(tp);
            case STALK -> tickStalk(tp);
            case APPROACH -> tickApproach(tp);
            case KNOCK -> tickKnock(tp);
            case GRAB -> tickGrab();
            case DRAG -> tickDrag();
            case CRY -> tickCry();
            case RISE -> tickRise(tp);
            case CHASE -> tickChase(tp);
            case SEARCH -> tickSearch(tp);
            case PEEK -> tickPeek(tp);
            case LEAVE -> tickLeave(tp);
            default -> {
                getNavigation().stop();
                if (ambush && state() == IDLE) {
                    tickAmbush(tp);
                }
            }
        }
        if (state() == CHASE && tickCount % 100 == 0) {
            playSound(Registry.GROAN.get(), 1.6F, 0.7F + random.nextFloat() * 0.2F);
        }
    }

    // ---- size control: he never gets taller than the space he is in or about to walk into

    private float wantedHeight() {
        switch (state()) {
            case KNOCK:
                return 2.0F;
            case APPROACH:
                return door != null && distanceToSqr(Vec3.atCenterOf(door)) < 100.0 ? 2.0F : FULL;
            case CRY:
                return 2.2F;
            case RISE:
                return Mth.lerp(Mth.clamp(stateTicks / 140.0F, 0.0F, 1.0F), 2.2F, FULL);
            case PEEK:
                return 1.2F;
            case CHASE:
                return 5.0F;
            case SEARCH:
                return 3.6F;
            case GRAB:
            case DRAG:
                return 4.0F;
            default:
                return FULL;
        }
    }

    private static float clearanceAt(Level level, LongMan self, double x, double y, double z, float max) {
        double hw = 0.4;
        for (float h = max; h > MIN; h -= 0.25F) {
            AABB box = new AABB(x - hw, y + 0.01, z - hw, x + hw, y + h, z + hw);
            if (level.noCollision(self, box)) {
                return h;
            }
        }
        return MIN;
    }

    private Vec3 heading() {
        Path path = getNavigation().getPath();
        if (path != null && !path.isDone()) {
            Node n = path.getNextNode();
            Vec3 d = new Vec3(n.x + 0.5 - getX(), 0.0, n.z + 0.5 - getZ());
            if (d.lengthSqr() > 0.01) {
                return d.normalize();
            }
        }
        Vec3 m = getDeltaMovement();
        Vec3 h = new Vec3(m.x, 0.0, m.z);
        return h.lengthSqr() > 1.0E-4 ? h.normalize() : Vec3.ZERO;
    }

    private void updateHeight() {
        float cur = bodyHeight();
        float want = wantedHeight();
        float here = clearanceAt(level(), this, getX(), getY(), getZ(), FULL);
        float ahead = here;
        Vec3 dir = heading();
        waitingToBend = false;
        if (dir.lengthSqr() > 0.0) {
            for (double d : new double[] {1.0, 2.2, 3.6}) {
                ahead = Math.min(ahead, clearanceAt(level(), this, getX() + dir.x * d, getY() + 0.3, getZ() + dir.z * d, FULL));
            }
        }
        float target = Mth.clamp(Math.min(want, ahead), MIN, FULL);
        if (cur > here + 0.02F) {
            cur = Math.max(here, MIN); // never be inside the ceiling
        } else if (target < cur) {
            cur = Math.max(target, cur - 0.09F);   // folding down takes a moment
            if (cur > ahead + 0.25F) {
                waitingToBend = true;               // stop and fold before walking on
            }
        } else if (target > cur) {
            cur = Math.min(target, cur + 0.05F);    // standing up is slower still
        }
        if (Math.abs(cur - bodyHeight()) > 0.001F) {
            entityData.set(DATA_HEIGHT, cur);
            refreshDimensions();
        }
    }

    @Override
    public void travel(Vec3 input) {
        if (waitingToBend && !level().isClientSide) {
            super.travel(Vec3.ZERO);
            return;
        }
        super.travel(input);
    }

    // ---- helpers

    private void faceToward(double x, double z, float speed) {
        float want = (float) (Mth.atan2(z - getZ(), x - getX()) * (180.0D / Math.PI)) - 90.0F;
        float yaw = Mth.rotLerp(speed / 90.0F, getYRot(), want);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw;
    }

    /** True when the player's crosshair is on him or close to him: a ray against his body box, grown a little. */
    private boolean lookedAtBy(ServerPlayer p) {
        Vec3 eye = p.getEyePosition();
        Vec3 view = p.getViewVector(1.0F);
        AABB box = getBoundingBox().inflate(0.9, 0.3, 0.9);
        Vec3 end = eye.add(view.scale(80.0));
        boolean onBody = box.contains(eye) || box.clip(eye, end).isPresent();
        if (!onBody) {
            // or looking towards his head from far away
            Vec3 to = new Vec3(getX() - p.getX(), getY() + bodyHeight() * 0.9 - p.getEyeY(), getZ() - p.getZ());
            double len = to.length();
            if (len < 1.0E-3 || view.dot(to.scale(1.0 / len)) < 0.985) {
                return false;
            }
        }
        return p.hasLineOfSight(this);
    }

    /** What happens the moment he is looked at: a sting, a flash of darkness, and he snaps his head round. */
    private void reactToStare(ServerPlayer p) {
        if (lookedTicks == 12) {
            p.playNotifySound(Registry.SCREECH.get(), SoundSource.HOSTILE, 0.8F, 0.6F);
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 50, 0, false, false, false));
        }
        if (lookedTicks == 40) {
            p.playNotifySound(Registry.HEARTBEAT.get(), SoundSource.HOSTILE, 1.2F, 1.0F);
        }
    }

    public void vanish() {
        if (level() instanceof ServerLevel sl) {
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, getX(), getY() + bodyHeight() * 0.5, getZ(), 40, 0.4, bodyHeight() * 0.3, 0.4, 0.02);
        }
        discard();
    }

    private void openDoorsAhead() {
        Vec3 dir = heading();
        if (dir.lengthSqr() == 0.0) {
            return;
        }
        for (double d : new double[] {0.9, 1.5}) {
            BlockPos base = BlockPos.containing(getX() + dir.x * d, getY() + 0.2, getZ() + dir.z * d);
            for (int dy = 0; dy < 2; dy++) {
                BlockPos q = base.above(dy);
                BlockState s = level().getBlockState(q);
                if (s.getBlock() instanceof DoorBlock doorBlock && s.getBlock() != Blocks.IRON_DOOR && !s.getValue(DoorBlock.OPEN)) {
                    doorBlock.setOpen(this, level(), s, q, true);
                }
            }
        }
    }

    private void walkTo(double x, double y, double z, double speed) {
        getNavigation().moveTo(x, y, z, speed);
    }

    // ---- states

    private void tickWatch(ServerPlayer p) {
        getNavigation().stop();
        if (p == null) {
            vanish();
            return;
        }
        faceToward(p.getX(), p.getZ(), 6.0F);
        lookAtPlayer(p);
        if (lookedAtBy(p)) {
            lookedTicks++;
            reactToStare(p);
        } else if (lookedTicks > 0 && tickCount % 4 == 0) {
            lookedTicks--;
        }
        if (distanceTo(p) < 16.0F || lookedTicks > 70 || stateTicks > 700) {
            vanish();
        }
    }

    private void lookAtPlayer(ServerPlayer p) {
        getLookControl().setLookAt(p.getX(), p.getEyeY(), p.getZ());
    }

    private void tickStalk(ServerPlayer p) {
        if (p == null) {
            vanish();
            return;
        }
        faceToward(p.getX(), p.getZ(), 5.0F);
        lookAtPlayer(p);
        boolean seen = lookedAtBy(p);
        double dist = distanceTo(p);
        if (seen) {
            lookedTicks++;
            reactToStare(p);
            getNavigation().stop();
        } else if (dist > 11.0) {
            // he only moves while nobody looks, and quicker the longer he has been seen
            if (tickCount % 10 == 0) {
                walkTo(p.getX(), p.getY(), p.getZ(), 1.1);
            }
        } else {
            getNavigation().stop();
        }
        if (dist < 10.0 || lookedTicks > 100 || stateTicks > 1000) {
            vanish();
        }
    }

    private void tickApproach(ServerPlayer p) {
        if (door == null || stand == Vec3.ZERO) {
            vanish();
            return;
        }
        if (tickCount % 10 == 0) {
            walkTo(stand.x, stand.y, stand.z, 0.9);
        }
        openDoorsAhead();
        double d = Math.hypot(getX() - stand.x, getZ() - stand.z);
        if (d < 0.6 || stateTicks > 500) {
            if (d > 1.5) {
                moveTo(stand.x, stand.y, stand.z, getYRot(), 0.0F);
            }
            getNavigation().stop();
            setState(KNOCK);
        }
    }

    private boolean doorIsOpen() {
        BlockState s = level().getBlockState(door);
        if (!(s.getBlock() instanceof DoorBlock)) {
            return false;
        }
        return s.getValue(DoorBlock.OPEN);
    }

    private void tickKnock(ServerPlayer p) {
        getNavigation().stop();
        Vec3 dc = Vec3.atCenterOf(door);
        faceToward(dc.x, dc.z, 10.0F);
        getLookControl().setLookAt(dc.x, dc.y + 0.2, dc.z);
        setDeltaMovement(0.0, getDeltaMovement().y, 0.0);
        int t = stateTicks % 90;
        if (t == 12 || t == 22 || t == 32) {
            level().playSound(null, door, Registry.KNOCK.get(), SoundSource.HOSTILE, 2.0F, 0.75F);
        }
        if (doorIsOpen()) {
            setState(GRAB);
            return;
        }
        if (stateTicks > 1100 || p == null) {
            setState(LEAVE);
        }
    }

    private void tickGrab() {
        getNavigation().stop();
        ServerPlayer v = nearestPlayer(12.0);
        if (v == null) {
            setState(LEAVE);
            return;
        }
        victim = v.getUUID();
        faceToward(v.getX(), v.getZ(), 20.0F);
        getLookControl().setLookAt(v.getX(), v.getEyeY(), v.getZ());
        if (stateTicks == 1) {
            playSound(Registry.SCREECH.get(), 2.0F, 0.8F);
        }
        if (stateTicks > 6 && stateTicks < 22) {
            // the victim is hauled in
            Vec3 to = new Vec3(getX(), getY(), getZ()).add(Vec3.directionFromRotation(0.0F, getYRot()).scale(1.1));
            double k = 0.28;
            Haunting.pull(v, v.getX() + (to.x - v.getX()) * k, Math.max(v.getY() + (getY() - v.getY()) * k, getY()), v.getZ() + (to.z - v.getZ()) * k);
        }
        if (stateTicks >= 24) {
            Haunting.beginDrag(v, this);
            Vec3 out = Vec3.atLowerCornerOf(outward.getNormal());
            dragDest = position().add(out.scale(-30.0));    // away from the door, the way he came
            setState(DRAG);
        }
    }

    private void tickDrag() {
        ServerPlayer v = victim == null || !(level() instanceof ServerLevel sl) ? null
                : (sl.getPlayerByUUID(victim) instanceof ServerPlayer sp ? sp : null);
        if (v == null || !v.isAlive()) {
            setState(LEAVE);
            return;
        }
        if (tickCount % 10 == 0 || getNavigation().isDone()) {
            walkTo(dragDest.x, dragDest.y, dragDest.z, 0.8);
        }
        Vec3 fwd = Vec3.directionFromRotation(0.0F, yBodyRot);
        Haunting.pull(v, getX() - fwd.x * 1.8, getY(), getZ() - fwd.z * 1.8);
        if (stateTicks % 14 == 0) {
            playSound(Registry.GROAN.get(), 1.2F, 0.6F);
        }
        if (stateTicks >= 150) {
            Haunting.endDrag(v);
            vanish();
        }
    }

    private void tickCry() {
        getNavigation().stop();
        if (home != null) {
            setPos(home.x, home.y, home.z);
        }
        setDeltaMovement(Vec3.ZERO);
        if (tickCount % 5 != 0 || home == null || !(level() instanceof ServerLevel sl)) {
            return;
        }
        // anyone who steps into the room, comes close, or looks straight at him wakes him
        for (ServerPlayer p : sl.players()) {
            if (p.isSpectator() || p.isCreative() || !p.isAlive()) {
                continue;
            }
            double dx = p.getX() - home.x;
            double dz = p.getZ() - home.z;
            double dy = Math.abs(p.getY() - home.y);
            boolean inRoom = dy < 3.5 && Math.abs(dx) < 7.0 && Math.abs(dz) < 6.0;
            boolean seen = dy < 4.0 && dx * dx + dz * dz < 18.0 * 18.0 && lookedAtBy(p);
            if (inRoom || seen) {
                target = p.getUUID();
                sl.playSound(null, getX(), getY() + 1.0, getZ(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.5F, 0.7F);
                setState(RISE);
                return;
            }
        }
    }

    private void tickRise(ServerPlayer p) {
        getNavigation().stop();
        if (home != null) {
            setPos(home.x, home.y, home.z);
        }
        setDeltaMovement(Vec3.ZERO);
        if (p != null) {
            faceToward(p.getX(), p.getZ(), 4.0F);
            lookAtPlayer(p);
        }
        if (stateTicks == 40) {
            playSound(Registry.GROAN.get(), 1.4F, 0.6F);
        }
        if (stateTicks >= 150) {
            setState(CHASE);
        }
    }

    private void tickChase(ServerPlayer p) {
        if (p == null) {
            p = nearestPlayer(60.0);
            if (p != null) {
                target = p.getUUID();
            } else {
                setState(LEAVE);
                return;
            }
        }
        if (Hiding.isHidden(p)) {
            searchCenter = p.position();
            hideSpot = p.getVehicle() instanceof HideSeat seat ? seat.spot : p.blockPosition();
            setState(SEARCH);
            return;
        }
        lookAtPlayer(p);
        if (tickCount % 8 == 0 || getNavigation().isDone()) {
            walkTo(p.getX(), p.getY(), p.getZ(), 1.45);
        }
        openDoorsAhead();
        double reach = 2.0 + Math.min(1.6, bodyHeight() * 0.3);
        if (distanceTo(p) < reach && Math.abs(p.getY() - getY()) < 4.0) {
            victim = p.getUUID();
            setState(GRAB);
            return;
        }
        if (!huntFromAfar) {
            if (level() instanceof ServerLevel sl && Mansion.startAt(sl, p.blockPosition()) == null) {
                outsideTicks++;
            } else {
                outsideTicks = 0;
            }
            if (outsideTicks > 160) {
                setState(LEAVE);
            }
        }
        if (stateTicks > 2400) {
            setState(LEAVE);
        }
    }

    private void tickSearch(ServerPlayer p) {
        if (p == null) {
            setState(LEAVE);
            return;
        }
        if (!Hiding.isHidden(p)) {
            if (distanceTo(p) < 18.0F) {
                setState(CHASE);
            } else {
                setState(LEAVE);
            }
            return;
        }
        if (stateTicks % 70 == 1) {
            double a = random.nextDouble() * Math.PI * 2.0;
            double r = 3.0 + random.nextDouble() * 5.0;
            walkTo(searchCenter.x + Math.cos(a) * r, searchCenter.y, searchCenter.z + Math.sin(a) * r, 0.7);
        }
        openDoorsAhead();
        getLookControl().setLookAt(searchCenter.x + Math.sin(stateTicks * 0.07) * 3.0, searchCenter.y + 1.0, searchCenter.z + Math.cos(stateTicks * 0.07) * 3.0);
        if (stateTicks == 160 || stateTicks == 330) {
            setState(PEEK);
            return;
        }
        if (stateTicks > 520) {
            setState(LEAVE);
        }
    }

    private void tickPeek(ServerPlayer p) {
        if (p == null || !Hiding.isHidden(p)) {
            setState(p != null ? CHASE : LEAVE);
            return;
        }
        Vec3 spot = hideSpot != null ? Vec3.atCenterOf(hideSpot) : searchCenter;
        if (stateTicks == 1) {
            walkTo(spot.x, spot.y, spot.z, 0.6);
        }
        double d = Math.hypot(getX() - spot.x, getZ() - spot.z);
        if (d < 2.2) {
            getNavigation().stop();
            faceToward(spot.x, spot.z, 10.0F);
        }
        getLookControl().setLookAt(spot.x, spot.y + 0.2, spot.z);
        if (stateTicks > 110) {
            setState(SEARCH);
            stateTicks = 200;
        }
    }

    private void tickLeave(ServerPlayer p) {
        if (stateTicks == 1 && home == null) {
            double a = random.nextDouble() * Math.PI * 2.0;
            walkTo(getX() + Math.cos(a) * 40.0, getY(), getZ() + Math.sin(a) * 40.0, 0.9);
        }
        if (home != null && stateTicks == 1) {
            walkTo(home.x, home.y, home.z, 0.9);
        }
        if (home != null && distanceToSqr(home) < 4.0) {
            moveTo(home.x, home.y, home.z, getYRot(), 0.0F);
            setState(CRY);
            return;
        }
        if (tickCount % 40 == 0 && p != null && distanceTo(p) > 38.0F) {
            vanish();
        }
        if (stateTicks > 400) {
            if (home != null) {
                moveTo(home.x, home.y, home.z, getYRot(), 0.0F);
                setState(CRY);
            } else {
                vanish();
            }
        }
    }

    private ServerPlayer nearestPlayer(double range) {
        if (!(level() instanceof ServerLevel sl)) {
            return null;
        }
        Player p = sl.getNearestPlayer(this, range);
        return p instanceof ServerPlayer sp && !sp.isSpectator() && !sp.isCreative() ? sp : (p instanceof ServerPlayer sp2 && !sp2.isSpectator() ? sp2 : null);
    }

    public List<ServerPlayer> playersNear(double range) {
        if (level() instanceof ServerLevel sl) {
            return sl.getPlayers(pl -> !pl.isSpectator() && pl.distanceToSqr(this) < range * range);
        }
        return List.of();
    }
}
