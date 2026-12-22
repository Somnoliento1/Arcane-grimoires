package com.arcanegrimoires.ritual;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

public final class GrimoireRitualEntity extends Entity {
    public static final int DURATION = 180;
    public static final int APPROACH = 128;
    public static final int REVEAL = 150;
    public static final int EQUIP = 163;
    private static final int FIRST_DISCARD = 58;
    private static final int DISCARD_INTERVAL = 6;
    private static final EntityDataAccessor<Long> ORDER = SynchedEntityData.defineId(GrimoireRitualEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Long> START = SynchedEntityData.defineId(GrimoireRitualEntity.class, EntityDataSerializers.LONG);
    private static final EntityDataAccessor<String> FIRST = SynchedEntityData.defineId(GrimoireRitualEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<String> SECOND = SynchedEntityData.defineId(GrimoireRitualEntity.class, EntityDataSerializers.STRING);
    private static final EntityDataAccessor<Float> FACING = SynchedEntityData.defineId(GrimoireRitualEntity.class, EntityDataSerializers.FLOAT);

    public GrimoireRitualEntity(EntityType<?> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        data.define(ORDER, 0L);
        data.define(START, 0L);
        data.define(FIRST, "");
        data.define(SECOND, "");
        data.define(FACING, 0F);
    }

    public void start(ServerPlayer player, String first, String second) {
        moveTo(player.position());
        entityData.set(ORDER, RitualOrder.shuffle(player.getRandom()));
        entityData.set(START, level().getGameTime());
        entityData.set(FIRST, first);
        entityData.set(SECOND, second);
        entityData.set(FACING, player.getYRot());
    }

    public AbstractGrimoire first() { return Grimoires.get(entityData.get(FIRST)); }
    public AbstractGrimoire second() { return Grimoires.get(entityData.get(SECOND)); }
    public AbstractGrimoire book(int slot) { return RitualOrder.book(entityData.get(ORDER), slot); }
    public int winner(int slot) { return RitualOrder.winner(entityData.get(ORDER), slot, first(), second()); }
    public float facing() { return entityData.get(FACING); }
    public float age(float partial) { return Math.max(0, level().getGameTime() - entityData.get(START) + partial); }

    public static float eased(float value) {
        return (1 - Mth.cos(Mth.PI * Mth.clamp(value, 0, 1))) * .5F;
    }

    public int vanishAt(int index) {
        return FIRST_DISCARD + DISCARD_INTERVAL * RitualOrder.discardRank(entityData.get(ORDER), index, first(), second());
    }

    public Vec3 orbit(int index, float age) {
        double acceleration = Math.max(0, age - 43);
        double angle = 2 * Math.PI * index / RitualOrder.SIZE + age * .031 + acceleration * acceleration * .00048;
        return new Vec3(Math.cos(angle) * 3.8, 1.29 + .26 * Math.sin(angle * 2), Math.sin(angle) * 3.8);
    }

    public Vec3 bookPosition(int slot, float age) {
        Vec3 orbit = orbit(slot, age);
        int lane = winner(slot);
        if (lane < 0) { return orbit; }
        boolean dual = second() != null;
        if (dual && age >= 98) {
            double angle = age * .15 + lane * Math.PI;
            Vec3 pair = new Vec3(Math.cos(angle) * 2.65, 1.72 + .24 * Math.sin(angle * 2), Math.sin(angle) * 2.65);
            orbit = orbit.lerp(pair, eased((age - 98) / 14));
        }
        if (age < APPROACH) { return orbit; }
        Vec3 forward = Vec3.directionFromRotation(0, facing());
        Vec3 side = new Vec3(-forward.z, 0, forward.x);
        Vec3 front = forward.scale(1.92).add(0, 1.96, 0);
        if (dual) { front = front.add(side.scale(lane == 0 ? -.85 : .85)); }
        Vec3 rest = GrimoireOrbit.offset(GrimoireOrbit.phase(entityData.get(START) + (double) age) + lane * Math.PI);
        return orbit.lerp(front, eased((age - APPROACH) / 18)).lerp(rest, eased((age - EQUIP) / (DURATION - EQUIP)));
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world) || first() == null) { return; }
        int age = (int) age(0);
        if (age >= DURATION + 2) { discard(); return; }
        for (int i = 0; i < RitualOrder.SIZE; i++) {
            if (winner(i) < 0 && age == vanishAt(i)) {
                Vec3 at = position().add(orbit(i, age));
                int color = book(i).color;
                var dust = new DustParticleOptions(new Vector3f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F,
                        (color & 255) / 255F), .74F);
                world.sendParticles(dust, at.x, at.y, at.z, 13, .22, .24, .22, .03);
                world.sendParticles(ParticleTypes.ASH, at.x, at.y, at.z, 5, .19, .15, .19, .028);
                world.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, .25F, 1.1F + i * .035F);
            }
        }
        if (age == REVEAL) {
            if (second() != null) {
                world.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 2.6, getZ(), 14, .20, 1.8, .20, .04);
            }
            world.playSound(null, blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, .86F, 1.4F);
            world.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, .84F);
            world.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, .8F, 1.35F);
        }
    }

    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 4096; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}

