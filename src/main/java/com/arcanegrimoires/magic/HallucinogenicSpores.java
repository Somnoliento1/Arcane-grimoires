package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

public final class HallucinogenicSpores {
    public static final int DURATION = 120, MOB_INTERVAL = 10, PLAYER_TICKS = 80;
    public static final double RADIUS = 8;
    private static final Map<Mob, Delusion> CONFUSED = new IdentityHashMap<>();

    private HallucinogenicSpores() {}

    public static boolean rejects(Mob mob, LivingEntity proposed) {
        if (!(mob.level() instanceof ServerLevel)) return false;
        var state = CONFUSED.get(mob);
        return state != null && proposed != state.foe;
    }

    static boolean inside(Vec3 center, Vec3 point) {
        return point.distanceToSqr(center) <= RADIUS * RADIUS;
    }

    static void cast(Cast c) {
        Vec3 center = c.aimGround(23);
        c.focusVisual(center);
        var sites = sites(c, center);
        if (sites.size() < 6) {
            c.fail("message.arcane_grimoires.spores.ground");
            return;
        }
        var exposed = new HashSet<UUID>();
        var active = new IdentityHashMap<Mob, Delusion>();
        var bounds = new AABB(center, center).inflate(RADIUS);
        ArcaneVisuals.spores(c, center, sites, 0);
        expose(c, center, bounds, exposed, active, 0);
        MagicRuntime.scheduleWorld(c.level, DURATION, age -> {
            int tick = age + 1;
            if (tick >= DURATION || !c.validCaster()) return false;
            if (tick % 30 == 0) ArcaneVisuals.spores(c, center, sites, tick);
            expose(c, center, bounds, exposed, active, tick);
            return true;
        }, () -> {
            active.values().forEach(Delusion::release);
            ArcaneVisuals.spores(c, center, List.of(), -1);
        });
    }

    private static boolean eligible(Cast c, LivingEntity e) {
        if (e instanceof net.minecraft.world.entity.TamableAnimal pet && pet.getOwner() != null
                && c.allied(pet.getOwner())) return false;
        return c.enemy(e) && !c.allied(e) && !e.isAlliedTo(c.caster)
                && (!(e instanceof ServerPlayer p) || !p.isCreative());
    }

    private static boolean hostile(Mob mob) {
        return mob instanceof Enemy || mob instanceof Slime || mob.isAggressive()
                || mob.getTarget()!=null || CONFUSED.containsKey(mob);
    }

    private static void expose(Cast c, Vec3 center, AABB bounds, Set<UUID> exposed,
                               Map<Mob,Delusion> active, int tick) {
        for (ServerPlayer player : c.level.players()) {
            if (!exposed.contains(player.getUUID()) && inside(center,player.position()) && eligible(c,player)) {
                exposed.add(player.getUUID());
                // Those of a corrupted mage wear off sooner.
                int ticks = c.player == null ? PLAYER_TICKS / 2 : PLAYER_TICKS;
                c.effect(player, MobEffects.CONFUSION, ticks, 0);
                c.effect(player, MobEffects.DARKNESS, ticks, 0);
                ArcaneVisuals.hallucinate(player);
            }
        }
        if (tick % MOB_INTERVAL == 0) {
            for (Mob mob : c.level.getEntitiesOfClass(Mob.class,bounds,
                    m -> hostile(m) && inside(center,m.position()) && eligible(c,m))) {
                active.computeIfAbsent(mob, m -> {
                    var state = new Delusion(c,m,center,bounds);
                    CONFUSED.put(m,state);
                    return state;
                });
            }
        }
        active.values().removeIf(state -> {
            if (state.tick(tick)) return false;
            state.release();
            return true;
        });
    }

    private static final class Delusion {
        final Cast cast;
        final Mob mob;
        final Vec3 center;
        final AABB bounds;
        Mob foe;
        int nextSwing, nextScatter;

        Delusion(Cast cast, Mob mob, Vec3 center, AABB bounds) {
            this.cast=cast;
            this.mob=mob;
            this.center=center;
            this.bounds=bounds;
        }

        boolean candidate(Mob other) {
            return other!=mob && hostile(other) && inside(center,other.position()) && eligible(cast,other)
                    && mob.canAttack(other) && !mob.isAlliedTo(other);
        }

        void clear() {
            mob.setTarget(null);
            mob.setLastHurtByMob(null);
            mob.getBrain().eraseMemory(MemoryModuleType.HURT_BY_ENTITY);
            mob.getBrain().eraseMemory(MemoryModuleType.ANGRY_AT);
            mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
            mob.getNavigation().stop();
            foe=null;
        }

        void release() {
            if (CONFUSED.remove(mob,this) && !mob.isRemoved()) clear();
        }

        void scatter() {
            Vec3 away = mob.position().subtract(cast.caster.position()).multiply(1,0,1).normalize();
            double turn = (mob.getRandom().nextDouble()-.5)*2.7;
            Vec3 dir = away.lengthSqr()<.01 ? new Vec3(1,0,0).yRot((float)turn) : away.yRot((float)turn);
            float yaw = (float)Math.toDegrees(Math.atan2(-dir.x,dir.z));
            mob.setYRot(yaw);
            mob.setYHeadRot(yaw);
            mob.setYBodyRot(yaw);
            mob.setDeltaMovement(dir.scale(.42).add(0,mob.onGround()?.38:mob.getDeltaMovement().y,0));
            mob.hurtMarked=true;
        }

        void pick() {
            double nearest=Double.MAX_VALUE;
            for (Mob other:cast.level.getEntitiesOfClass(Mob.class,bounds,this::candidate)) {
                double d=mob.distanceToSqr(other);
                if (d<nearest) {
                    foe=other;
                    nearest=d;
                }
            }
            if (foe!=null) mob.setTarget(foe);
        }

        boolean tick(int elapsed) {
            if (!inside(center,mob.position()) || CONFUSED.get(mob)!=this || !cast.validCaster()
                    || mob.level()!=cast.level || !eligible(cast,mob)) return false;
            if (MagicRuntime.actionsBlocked(mob) || MistCurtain.disorients(mob)) {
                if (foe!=null) clear();
                return true;
            }
            if (elapsed % MOB_INTERVAL == 0 || (foe!=null && !candidate(foe))) {
                clear();
                if (mob instanceof Slime) {
                    int duration=Math.min(MOB_INTERVAL,DURATION-elapsed);
                    cast.effect(mob,MobEffects.CONFUSION,duration,0);
                    cast.effect(mob,MobEffects.BLINDNESS,duration,0);
                    if (elapsed>=nextScatter) { scatter(); nextScatter=elapsed+20; }
                } else pick();
            }
            if (mob instanceof Slime) return true;
            if (foe!=null) {
                if (mob.getTarget()!=foe) mob.setTarget(foe);
                // Brain-based mobs and classic target goals must agree on the victim.
                mob.getBrain().setMemoryWithExpiry(MemoryModuleType.ATTACK_TARGET,foe,2);
            } else {
                mob.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
                if (elapsed>=nextSwing) {
                    double angle=mob.getRandom().nextDouble()*Math.PI*2;
                    mob.getLookControl().setLookAt(mob.getX()+Math.sin(angle)*2,
                            mob.getEyeY()-.3,mob.getZ()+Math.cos(angle)*2);
                    mob.swing(InteractionHand.MAIN_HAND);
                    nextSwing=elapsed+10+mob.getRandom().nextInt(13);
                }
            }
            return true;
        }
    }

    private static List<Vec3> sites(Cast c, Vec3 center) {
        var result = new ArrayList<Vec3>();
        double phase = c.level.random.nextDouble()*Math.PI*2;
        // Try eight spokes first. On narrow ledges, fill the gaps from the center out.
        for (int i=0; i<8; i++) {
            for (int trial=0;trial<6;trial++) {
                double a=phase+i*Math.PI/4+trial*2.39996;
                double r=trial==0 ? (i%3==0 ? 2.5 : 5.75) : 1+5.6*c.level.random.nextDouble();
                Vec3 p=center.add(r*Math.cos(a),0,r*Math.sin(a));
                if (plant(c, center, p, result)) break;
            }
        }
        for (int i=0;i<72 && result.size()<6;i++) {
            double a=phase+2.39996*i, r=.8*Math.sqrt(i);
            plant(c,center,center.add(Math.cos(a)*r,0,Math.sin(a)*r),result);
        }
        return List.copyOf(result);
    }

    private static boolean plant(Cast c, Vec3 center, Vec3 p, List<Vec3> result) {
        var hit=c.level.clip(new ClipContext(p.add(0,1.8,0),p.add(0,-4,0),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,c.caster));
        if (hit.getType()!=HitResult.Type.BLOCK || hit.getDirection()!=net.minecraft.core.Direction.UP) return false;
        if (hit.isInside()) return false;
        // The upward face of the collider also gives the correct height on paths and slabs.
        Vec3 ground=hit.getLocation();
        if (!inside(center,ground) || result.stream().anyMatch(v->v.distanceToSqr(ground)<2.25)) return false;
        if (!c.level.noBlockCollision(c.caster,new AABB(ground.add(-.46,.02,-.46),ground.add(.46,1.45,.46)))) return false;
        result.add(ground);
        return true;
    }
}
