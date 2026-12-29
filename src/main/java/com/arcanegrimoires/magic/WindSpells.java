package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ArcaneVisuals.WindEffect;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import java.util.HashSet;
import java.util.Set;

public final class WindSpells {
    private WindSpells() {}

    public static void blade(Cast c) {
        c.tracedProjectile(c.eye.add(c.look.scale(0.35)), c.look, 2.4, 30, 0.54,
                hit -> { c.damage(hit, 7); c.push(hit, c.look.scale(0.36)); },
                (step, from, to, impact) -> ArcaneVisuals.wind(c.player, WindEffect.BLADE, from, to));
        c.sound(SoundEvents.PLAYER_ATTACK_SWEEP, c.eye, 0.8F, 1.28F);
    }

    public static final int STEP_DURATION = 240;

    // Project the look vector onto the horizontal plane, even when looking straight up.
    static Vec3 jumpVelocity(float yaw) {
        return Vec3.directionFromRotation(0, yaw).scale(.86).add(0,.53,0);
    }

    public static Vec3 accelerate(Vec3 velocity, float yaw, double forward, double left) {
        Vec3 facing = Vec3.directionFromRotation(0, yaw);
        Vec3 input = facing.scale(forward).add(facing.z * left, 0, -facing.x * left);
        if (input.lengthSqr() < .001) input = facing;
        Vec3 horizontal = velocity.multiply(1,0,1);
        double speed = horizontal.length();
        // Steer progressively. Do not clamp existing dash or knockback impulses.
        if (speed >= .93) return velocity;
        Vec3 next = horizontal.add(input.normalize().scale(.105));
        if (next.lengthSqr() > .93*.93) next = next.normalize().scale(.93);
        return next.add(0,velocity.y,0);
    }

    static final class Steps {
        private final long end;
        private int charges = 3;
        private long next;
        private long last = Long.MIN_VALUE;

        Steps(long start) { end = start + STEP_DURATION; }

        boolean spend(long now) {
            if (now >= end || last == now) return false;
            // Account for elapsed whole seconds without resetting a partial recharge.
            while (charges < 3 && now >= next) {
                charges++;
                next += 20;
            }
            if (charges == 0) return false;
            if (charges == 3) next = now + 20;
            charges--;
            last = now;
            return true;
        }

        boolean keepSafe(Player player, long now) {
            if (now >= end && player.onGround()) return false;
            var falling = player.getEffect(MobEffects.SLOW_FALLING);
            if (falling == null || (!falling.isInfiniteDuration() && falling.getDuration() <= 2)) {
                // Short renewals leave any longer potion intact when the player lands.
                int remaining = (int)Math.max(4, end - now);
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, remaining, 0));
            }
            if (!player.onGround()) player.resetFallDistance();
            return true;
        }
    }

    public static void step(Cast c) {
        c.buff(new MobEffectInstance(MobEffects.SLOW_FALLING, STEP_DURATION, 0));
        MagicRuntime.grantWindJump(c.player);
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(), c.player.position(), 0.66F, 1.4F);
    }

    private static void reflect(Cast c, Projectile projectile, Vec3 center) {
        Vec3 away = projectile.position().subtract(center).normalize();
        SpellMotion.reflect(c, projectile, away.add(0, .05, 0), 1.35);
        ArcaneVisuals.wind(c.player, WindEffect.DEFLECT, projectile.position(), away);
    }

    public static void repulse(Cast c) {
        Vec3 origin = c.player.position().add(0, 0.9, 0);
        c.enemies(origin, 7).forEach(hit ->
                c.move(hit, hit.position().subtract(origin).normalize().scale(2.15).add(0, 0.47, 0)));
        c.projectiles(origin, 7).forEach(projectile -> reflect(c, projectile, origin));
        ArcaneVisuals.wind(c.player, WindEffect.REPULSE, origin, Vec3.ZERO);
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(), origin, 1, 0.79F);
    }

    public static void cyclone(Cast c) {
        Vec3 center = c.aimGround(21);
        vortex(c, center, 5.5, 80);
        ArcaneVisuals.wind(c.player, WindEffect.CYCLONE, center, Vec3.ZERO);
    }

    static boolean collision(int age, int occupants) {
        return occupants >= 2 && (age + 1) % 20 == 0;
    }

    private static void disorientOnLanding(Cast c, LivingEntity target) {
        c.later(100, elapsed -> {
            if (!target.isAlive() || target.level()!=c.level || !c.enemy(target)) return false;
            if (!target.onGround()) return true;
            c.effect(target, MobEffects.CONFUSION, 40, 0);
            if (target instanceof net.minecraft.world.entity.Mob mob) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
            return false;
        });
    }

    private static void vortex(Cast c, Vec3 center, double size, int duration) {
        Set<LivingEntity> collided = new HashSet<>();
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(), center, 1.1F, 0.58F);
        c.later(duration, age -> {
            var inside = c.enemies(center.add(0, 3, 0), size + 4).stream()
                    .filter(e -> center.subtract(e.position()).horizontalDistanceSqr() < size * size
                            && center.y - e.getY() <= 1.2).toList();
            boolean crash = collision(age, inside.size());
            boolean squeeze = inside.size() >= 2 && age % 20 >= 15;
            double height = squeeze ? inside.stream().mapToDouble(LivingEntity::getY).average().orElse(center.y) : 0;
            for (var hit : inside) {
                Vec3 delta = center.subtract(hit.position());
                Vec3 pull = new Vec3(delta.x, 0, delta.z).normalize();
                Vec3 orbit = new Vec3(-pull.z, 0, pull.x);
                double lift = delta.y > -4.8 ? 0.23 : -0.06;
                if (squeeze) {
                    Vec3 inward = new Vec3(delta.x,height-hit.getY()+.14,delta.z);
                    c.move(hit, crash ? pull.scale(-.39).add(0,.2,0)
                            : inward.scale(Math.min(.64,1.26/Math.max(.01,inward.length()))).add(orbit.scale(.08)));
                } else {
                    c.move(hit, pull.scale(0.27).add(orbit.scale(0.46)).add(0, lift, 0));
                }
                if (crash) {
                    c.damage(hit,4);
                    collided.add(hit);
                    c.particles(ParticleTypes.CRIT, hit.getBoundingBox().getCenter(), 8, .23, .11);
                }
            }
            if (crash) {
                Vec3 point = new Vec3(center.x,height+.65,center.z);
                ArcaneVisuals.wind(c.player,WindEffect.DEFLECT,point,new Vec3(0,1,0));
                c.sound(SoundEvents.WIND_CHARGE_BURST.value(),point,.68F,1.3F);
            }
            if (!collided.isEmpty()) {
                collided.removeIf(hit -> {
                    if (age < duration-1 && inside.contains(hit)) return false;
                    disorientOnLanding(c, hit);
                    return true;
                });
            }
            return true;
        });
    }

    public static void armor(Cast c) {
        MagicRuntime.pressureArmor(c.player, 300);
        c.buff(new MobEffectInstance(MobEffects.DIG_SPEED, 300, 1));
    }

    public static void lance(Cast c) {
        HurricaneLance.start(c);
    }

    public static void tempest(Cast c) {
        VoidTempest.start(c);
    }
}
