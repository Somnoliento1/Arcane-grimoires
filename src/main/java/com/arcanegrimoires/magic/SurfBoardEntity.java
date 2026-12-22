package com.arcanegrimoires.magic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import java.util.UUID;

/** Uses vanilla boat steering, vehicle packets and flotation; never drops boat items. */
public final class SurfBoardEntity extends Boat {
    private static final EntityDataAccessor<Integer> EMERGE = SynchedEntityData.defineId(SurfBoardEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> BANK = SynchedEntityData.defineId(SurfBoardEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> SPEED = SynchedEntityData.defineId(SurfBoardEntity.class, EntityDataSerializers.FLOAT);
    private UUID owner;
    private double dryTravel;
    private boolean boost, left, right, forward;
    private float bank, previousBank, speed, previousSpeed;
    private Vec3 lastPosition;
    private float lastYaw;
    public SurfBoardEntity(EntityType<? extends SurfBoardEntity> type, Level level) { super(type, level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder); builder.define(EMERGE, 12); builder.define(BANK, 0F); builder.define(SPEED, 0F);
    }
    public void owner(UUID id) { owner = id; }
    public int emergence() { return entityData.get(EMERGE); }
    public float bank(float partial) { return Mth.lerp(partial, previousBank, bank); }
    public float speed(float partial) { return Mth.lerp(partial, previousSpeed, speed); }
    public float pitch(float partial) { return .045F * Mth.sin((tickCount + partial) * .23F) * Math.min(1F, speed(partial) * 3F); }
    public void setLocalBoost(boolean value) { boost = value; }
    @Override public void setInput(boolean left, boolean right, boolean forward, boolean back) {
        super.setInput(left, right, forward, back);
        this.left = left; this.right = right; this.forward = forward;
    }
    @Override public void tick() {
        previousBank = bank; previousSpeed = speed;
        if (emergence() > 0) {
            super.baseTick();
            if (level() instanceof ServerLevel server) {
                if (!valid(server)) { dissolve(); return; }
                setDeltaMovement(Vec3.ZERO);
                entityData.set(EMERGE, emergence() - 1);
                server.sendParticles(ParticleTypes.BUBBLE_POP, getX(), getY() + .25, getZ(), 8, .45, .4, .45, .035);
                if (emergence() == 0) server.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, .8F, 1.55F);
            }
            return;
        }
        Vec3 before = position();
        super.tick();
        if (level().isClientSide && isControlledByLocalInstance() && boost && forward && getControllingPassenger() != null) {
            Vec3 direction = Vec3.directionFromRotation(0, getYRot());
            Vec3 v = getDeltaMovement();
            // Additional travel is bounded; normal boat movement remains responsible for collision.
            double extra = Math.min(.18, Math.max(0, .64 - v.horizontalDistance()));
            if (extra > 0) move(MoverType.SELF, direction.scale(extra));
        }
        // Vanilla boat attachment and buoyancy are designed for a seated rider and a
        // tall hull. This thin deck instead rests on the actual fluid surface.
        if (!level().isClientSide || isControlledByLocalInstance()) {
            double surface = SurfSurface.waterline(level(),position(),this,2,1);
            if (Double.isFinite(surface) && Math.abs(surface-getY())<1.5) {
                double delta=surface-.105-getY();
                if(level().noBlockCollision(this,getBoundingBox().move(0,delta,0))) {
                    setPos(getX(),getY()+delta,getZ());
                    var velocity=getDeltaMovement();
                    setDeltaMovement(velocity.x,0,velocity.z);
                }
            }
        }
        Vec3 current = position();
        double travel = lastPosition == null ? before.distanceTo(current) : current.subtract(lastPosition).horizontalDistance();
        float turn = Mth.wrapDegrees(getYRot() - lastYaw);
        lastYaw = getYRot(); lastPosition = current;
        if (level() instanceof ServerLevel server) {
            if (!valid(server)) { dissolve(); return; }
            float target = Mth.clamp(-turn * .045F, -.27F, .27F);
            bank = Mth.lerp(.27F, bank, target);
            speed = Mth.lerp(.35F, speed, (float) Math.min(.8, travel));
            entityData.set(BANK, bank); entityData.set(SPEED, speed);
            if (isNearWater()) dryTravel = 0;
            else if (travel > .025) dryTravel += travel;
            if (dryTravel >= 7) { dissolve(); return; }
            if (speed > .035F && tickCount % 3 == 0) {
                Vec3 wake = current.subtract(Vec3.directionFromRotation(0, getYRot()).scale(.62));
                server.sendParticles(ParticleTypes.SPLASH, wake.x, wake.y + .1, wake.z, 7, .36, .08, .28, .08);
                server.sendParticles(ParticleTypes.BUBBLE_POP, wake.x, wake.y + .1, wake.z, 4, .34, .07, .24, .04);
                if (tickCount % 12 == 0) server.playSound(null, blockPosition(), SoundEvents.PLAYER_SWIM, SoundSource.PLAYERS, .42F, 1.3F);
            }
        } else {
            boolean local = isControlledByLocalInstance() && getControllingPassenger() != null;
            float target = local ? (left ? .24F : 0) - (right ? .24F : 0) : entityData.get(BANK);
            bank = Mth.lerp(.24F, bank, target);
            speed = Mth.lerp(.3F, speed, local ? (float)Math.min(.8, travel) : entityData.get(SPEED));
        }
    }
    private boolean isNearWater() {
        if (isInWater()) return true;
        BlockPos pos = blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(pos.offset(-2,-1,-2),pos.offset(2,1,2))) {
            if (level().getFluidState(p).is(FluidTags.WATER)) return true;
        }
        return false;
    }
    private boolean valid(ServerLevel server) { return owner != null && getUUID().equals(SurfBoardRegistry.of(server).get(owner)); }
    public void dissolve() {
        if (level() instanceof ServerLevel server) {
            if (owner != null) SurfBoardRegistry.of(server).remove(owner, getUUID());
            server.sendParticles(ParticleTypes.SPLASH, getX(), getY()+.25, getZ(), 38, .65,.35,.65,.15);
            server.sendParticles(ParticleTypes.BUBBLE_POP, getX(), getY()+.25, getZ(), 22, .5,.3,.5,.07);
            server.playSound(null, blockPosition(), SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, .75F, 1.45F);
        }
        ejectPassengers(); discard();
    }
    @Override protected boolean canAddPassenger(Entity passenger) {
        return emergence() == 0 && getPassengers().isEmpty() && passenger instanceof Player
                && (level().isClientSide || passenger.getUUID().equals(owner));
    }
    @Override public InteractionResult interact(Player player, InteractionHand hand) {
        if (emergence() > 0 || player.isSecondaryUseActive()) return InteractionResult.PASS;
        if (level().isClientSide) return InteractionResult.SUCCESS;
        return player.getUUID().equals(owner) && player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }
    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dims, float scale) { return new Vec3(0,getBbHeight()+passenger.getVehicleAttachmentPoint(this).y,0); }
    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Vec3 deck = position().add(0,getBbHeight()+.035,0);
        return level().noBlockCollision(passenger, passenger.getBoundingBox().move(deck.subtract(passenger.position()))) ? deck : super.getDismountLocationForPassenger(passenger);
    }
    @Override public void remove(RemovalReason reason) {
        if (reason.shouldDestroy() && owner!=null && level() instanceof ServerLevel server)
            SurfBoardRegistry.of(server).remove(owner,getUUID());
        super.remove(reason);
    }
    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) { resetFallDistance(); }
    @Override protected SoundEvent getPaddleSound() { return null; }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) tag.putUUID("SurfOwner",owner);
        tag.putInt("Emergence",emergence()); tag.putDouble("DryTravel",dryTravel);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("SurfOwner")) owner = tag.getUUID("SurfOwner");
        entityData.set(EMERGE,Mth.clamp(tag.getInt("Emergence"),0,12)); dryTravel = tag.getDouble("DryTravel");
    }
}


