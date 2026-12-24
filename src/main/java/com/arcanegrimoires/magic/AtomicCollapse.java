package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class AtomicCollapse {
    public static final int RIFT_OPEN = 0;
    public static final int SWORD_OUT = 16;
    public static final int RIFT_CLOSED = 26;
    public static final int RAISE = 26;
    public static final int SLASH = 62;
    public static final int AIM = 74;
    public static final int SPHERE = 84;
    public static final int CONTRACT = 96;
    public static final int VANISH = 106;
    public static final int IMPACT = 106;
    public static final int BLAST = 114;
    public static final int BLAST_END = 150;
    public static final int DURATION = 176;
    public static final int CAMERA_RETURN = 140;
    public static final int CAMERA_END = 156;
    public static final double REACH = 40.0;
    public static final double MIN_DISTANCE = 10.0;
    public static final double PULL_RADIUS = 12.0;
    public static final double BLAST_RADIUS = 15.0;
    public static final double VISUAL_RANGE = 112.0;
    private final Cast cast;
    private final ServerLevel level;
    private final Vec3 target;

    private AtomicCollapse(Cast cast, Vec3 target) {
        this.cast = cast;
        this.level = cast.level;
        this.target = target;
    }

    public static void cast(Cast cast) {
        Vec3 aimed = cast.aim(REACH);
        if (aimed.distanceTo(cast.eye) < MIN_DISTANCE) {
            aimed = cast.eye.add(cast.look.scale(MIN_DISTANCE));
        }

        LivingEntity marked = cast.target(REACH);
        Vec3 target = marked != null && marked.distanceTo(cast.caster) >= MIN_DISTANCE ? cast.aimGround(REACH) : cast.ground(aimed);
        AtomicCollapse strike = new AtomicCollapse(cast, target);
        cast.focusVisual(target);
        strike.sync(0);
        MagicRuntime.scheduleWorld(cast.level, DURATION, strike::tick);
    }

    private boolean tick(int age) {
        ServerPlayer player = this.cast.player;
        if (age >= BLAST || player.isAlive() && !player.hasDisconnected() && player.level() == this.level) {
            Vec3 hand = player.position().add(0.0, 1.4, 0.0);
            switch (age) {
                case 0:
                    this.sound(SoundEvents.PORTAL_TRIGGER, hand, 0.55F, 1.7F);
                    this.sound(SoundEvents.ENDERMAN_TELEPORT, hand, 1.2F, 0.5F);
                    break;
                case 8:
                    this.sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, hand, 1.2F, 0.6F);
                    break;
                case 16:
                    this.sound(SoundEvents.TRIDENT_RETURN, hand, 1.6F, 0.55F);
                    this.sound(SoundEvents.ARMOR_EQUIP_NETHERITE.value(), hand, 1.4F, 0.7F);
                    this.sound(SoundEvents.AMETHYST_BLOCK_CHIME, hand, 2.0F, 0.6F);
                    break;
                case 26:
                    this.sound(SoundEvents.BEACON_POWER_SELECT, hand, 1.5F, 0.6F);
                    break;
                case 40:
                case 50:
                    this.sound(SoundEvents.AMETHYST_BLOCK_RESONATE, hand, 1.8F, age == 40 ? 0.7F : 0.9F);
                    break;
                case SLASH:
                    this.sound(SoundEvents.PLAYER_ATTACK_SWEEP, hand, 1.6F, 0.55F);
                    this.sound(SoundEvents.BELL_RESONATE, hand, 1.6F, 0.8F);
                    break;
                case AIM:
                    this.sound(SoundEvents.BEACON_ACTIVATE, hand, 1.4F, 1.3F);
                    break;
                case SPHERE:
                    this.sound(SoundEvents.WARDEN_SONIC_CHARGE, this.target, 2.5F, 0.7F);
                    this.sound(SoundEvents.BEACON_ACTIVATE, this.target, 2.0F, 0.5F);
                    break;
                case CONTRACT:
                    this.sound(SoundEvents.BEACON_DEACTIVATE, this.target, 2.5F, 0.6F);
                    break;
                case IMPACT:
                    this.sound(SoundEvents.WARDEN_SONIC_BOOM, this.target, 4.0F, 0.55F);
                    this.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, this.target, 3.0F, 0.6F);
                    break;
                case BLAST:
                    this.blast();
            }

            if (age >= SPHERE && age < IMPACT) {
                this.attract(age);
            }

            if (age % 20 == 0 || age == SPHERE || age == IMPACT || age == BLAST) {
                this.sync(age);
            }

            if (age + 1 >= DURATION) {
                this.sync(DURATION);
            }

            return true;
        } else {
            this.sync(DURATION);
            return false;
        }
    }

    private void attract(int age) {
        Vec3 core = this.target.add(0.0, 1.5, 0.0);

        for (LivingEntity enemy : this.level.getEntitiesOfClass(LivingEntity.class, new AABB(core, core).inflate(PULL_RADIUS), this.cast::enemy)) {
            Vec3 toward = core.subtract(enemy.getBoundingBox().getCenter());
            double distance = toward.length();
            if (!(distance > PULL_RADIUS) && !(distance < 0.3)) {
                double strength = age >= CONTRACT ? 0.34 : 0.18;
                this.cast.push(enemy, toward.normalize().scale(Math.min(strength, distance * 0.08)).add(0.0, 0.03, 0.0));
                if (age % 6 == 0) {
                    this.cast.effect(enemy, MobEffects.MOVEMENT_SLOWDOWN, 12, 3);
                }
            }
        }
    }

    private void blast() {
        for (LivingEntity enemy : this.cast.enemies(this.target, BLAST_RADIUS)) {
            double distance = enemy.position().distanceTo(this.target);
            this.cast.magicDamage(enemy, distance < 6.0 ? 70.0F : 48.0F);
            Vec3 outward = enemy.position().subtract(this.target).multiply(1.0, 0.0, 1.0);
            outward = outward.lengthSqr() < 1.0E-4 ? this.cast.forward : outward.normalize();
            this.cast.push(enemy, outward.scale(1.8).add(0.0, 1.0, 0.0));
        }

        this.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, this.target, 5.0F, 0.55F);
    }

    private void sound(SoundEvent sound, Vec3 at, float volume, float pitch) {
        this.level.playSound(this.cast.player, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    private void sync(int age) {
        ArcaneVisuals.atomic(this.cast, this.target, age);
    }
}
