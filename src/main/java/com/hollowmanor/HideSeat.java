package com.hollowmanor;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

/** An invisible seat. A player hiding under a bed or in a closet rides one, which holds them still. */
public class HideSeat extends Entity {
    public static final EntityDataAccessor<Integer> DATA_KIND = SynchedEntityData.defineId(HideSeat.class, EntityDataSerializers.INT);

    public BlockPos spot = BlockPos.ZERO;
    public Vec3 exit = null;
    private int emptyTicks = 0;

    public HideSeat(EntityType<?> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    public int kind() {
        return entityData.get(DATA_KIND);
    }

    public void setKind(int kind) {
        entityData.set(DATA_KIND, kind);
    }

    @Override
    protected void defineSynchedData() {
        entityData.define(DATA_KIND, 0);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        spot = new BlockPos(tag.getInt("sx"), tag.getInt("sy"), tag.getInt("sz"));
        setKind(tag.getInt("kind"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("sx", spot.getX());
        tag.putInt("sy", spot.getY());
        tag.putInt("sz", spot.getZ());
        tag.putInt("kind", kind());
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide) {
            if (getPassengers().isEmpty()) {
                if (++emptyTicks > 6) {
                    discard();
                }
            } else {
                emptyTicks = 0;
            }
        }
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty();
    }

    @Override
    public double getPassengersRidingOffset() {
        return 0.35D; // cancels the player's own riding offset: feet end up exactly on the seat
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return exit != null ? exit : super.getDismountLocationForPassenger(passenger);
    }

    /** The rider stands (closet) or lies flat (bed) instead of sitting. */
    public boolean shouldRiderSit() {
        return false;
    }

    /** Keeps the hiding player's body lined up with the seat, so they lie along the bed or face out of the closet. */
    @Override
    public void onPassengerTurned(Entity passenger) {
        float limit = kind() == 0 ? 80.0F : 55.0F;
        passenger.setYBodyRot(getYRot());
        float d = net.minecraft.util.Mth.wrapDegrees(passenger.getYRot() - getYRot());
        float c = net.minecraft.util.Mth.clamp(d, -limit, limit);
        passenger.yRotO += c - d;
        passenger.setYRot(passenger.getYRot() + c - d);
        passenger.setYHeadRot(passenger.getYRot());
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return false;
    }

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }
}
