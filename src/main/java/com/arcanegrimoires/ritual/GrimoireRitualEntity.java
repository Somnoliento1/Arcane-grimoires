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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import static com.arcanegrimoires.ritual.RitualSequence.*;

public final class GrimoireRitualEntity extends Entity {
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(GrimoireRitualEntity.class, EntityDataSerializers.INT);
    private String pending = "";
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
        data.define(OWNER, -1);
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
        entityData.set(OWNER, player.getId());
        pending = second;
        entityData.set(FACING, player.getYRot());
    }

    public AbstractGrimoire first() { return Grimoires.get(entityData.get(FIRST)); }
    public AbstractGrimoire second() { return Grimoires.get(entityData.get(SECOND)); }
    public AbstractGrimoire book(int slot) { return RitualOrder.book(entityData.get(ORDER), slot); }
    public int ownerId() { return entityData.get(OWNER); }
    public int duration() { return RitualSequence.duration(!pending.isEmpty() || second() != null); }
    public int firstSlot() { return RitualOrder.slot(entityData.get(ORDER), first()); }
    public Vec3 front() { return Vec3.directionFromRotation(0, facing()); }
    public float facing() { return entityData.get(FACING); }
    public float age(float partial) { return Math.max(0, level().getGameTime() - entityData.get(START) + partial); }

    public Vec3 bookPosition(int slot, float age) {
        int delta = slot - firstSlot();
        return delta == 0 && age >= REVEAL ? delivery(front(), false, age - REVEAL)
                : orbit(front(), delta, age);
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel world) || first() == null) return;
        int age = (int) age(0);
        if (age >= duration() + 2) { discard(); return; }
        int winner = firstSlot();
        for (int i = 0; i < RitualOrder.SIZE; i++) {
            if (i == winner || age != discardTime(i, winner)) continue;
            Vec3 at = position().add(bookPosition(i, age));
            int color = book(i).color;
            var dust = new DustParticleOptions(new Vector3f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F,
                    (color & 255) / 255F), .8F);
            world.sendParticles(dust, at.x, at.y, at.z, 17, .21, .24, .21, .03);
            world.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 7, .16, .19, .16, .035);
            world.playSound(null, at.x, at.y, at.z, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, .4F, .8F + (age-52)*.016F);
        }
        if (age >= SURPRISE && !pending.isEmpty()) {
            entityData.set(SECOND, pending);
            pending = "";
            world.sendParticles(ParticleTypes.ELECTRIC_SPARK, getX(), getY()+.25, getZ(), 56, 1.6, .12, 1.6, .13);
            world.playSound(null, blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 1F, 1.05F);
            world.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1F, .85F);
            for (int i = 0; i < 24; i++) {
                double a = Math.TAU * i / 24;
                world.sendParticles(ParticleTypes.END_ROD, getX()+Math.cos(a), getY()+.2, getZ()+Math.sin(a),
                        0, .12*Math.cos(a), 1, .12*Math.sin(a), .35 + .06*(i%4));
            }
        }
        boolean extra = second() != null;
        int time = age - (extra ? SECOND_REVEAL : REVEAL);
        if (time >= 0 && time < IGNITE && (int) search(time) != (int) search(time - 1)) {
            float walked = search(time) / RitualOrder.SIZE;
            world.playSound(null, blockPosition(), SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.PLAYERS, .35F + .3F * walked, .7F + .9F * walked);
        }
        if (time == IGNITE) {
            world.playSound(null, blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1, extra ? 1.35F : .84F);
            world.playSound(null, blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, .8F, 1.35F);
        }
        if (time == BURST) {
            Vec3 at = position().add(delivery(front(), extra, time));
            world.sendParticles((extra ? second() : first()).particle, at.x, at.y, at.z, 32, .38, .26, .38, .08);
            world.sendParticles(ParticleTypes.END_ROD, at.x, at.y, at.z, 18, .18, .14, .18, .09);
            world.playSound(null, blockPosition(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1F, extra ? 1.35F : 1F);
        }
    }

    @Override public boolean shouldRenderAtSqrDistance(double distance) { return distance < 4096; }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {}
}

