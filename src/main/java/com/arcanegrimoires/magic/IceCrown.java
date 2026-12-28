package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public final class IceCrown {
    public static final int TICKS = 360;
    public static final double OUTER = 10.5;
    private static final double INNER = 6.5, PROJECTILE_RADIUS = 5;
    private static final int COLD_INTERVAL = 16;
    private static final Map<ServerPlayer,IceCrown> ACTIVE = new HashMap<>();
    private static final Set<Projectile> HELD = new HashSet<>();
    private final Cast cast;
    private final long start;

    private IceCrown(Cast cast) {
        this.cast = cast;
        start = cast.level.getGameTime();
    }

    static void start(Cast cast) {
        var crown = new IceCrown(cast);
        ACTIVE.put(cast.player,crown);
        crown.tick(0);
        cast.schedule(TICKS-1,age -> crown.tick(age+1),crown::finish,false);
    }

    private void finish() {
        if (ACTIVE.remove(cast.player,this) && cast.validCaster()) sync(0);
    }

    private void sync(int remaining) {
        ArcaneVisuals.ice(cast.player,ArcaneVisuals.IceEffect.CROWN,Vec3.ZERO,new Vec3(0,remaining,0));
    }

    static int zone(double squared) {
        return squared<=INNER*INNER ? 2 : squared<=OUTER*OUTER ? 1 : 0;
    }

    static boolean coldPulse(int age) {
        return (age+1)%COLD_INTERVAL==0;
    }

    // Stable world-space pattern: two different snow patches per 3x3 tile.
    static boolean snowPatch(int x,int z) {
        long seed = net.minecraft.util.Mth.getSeed(Math.floorDiv(x,3),0,Math.floorDiv(z,3));
        int first = Math.floorMod(seed,9);
        int second = (first+1+((int)(seed>>>12)&7))%9;
        int cell = Math.floorMod(x,3)+3*Math.floorMod(z,3);
        return cell==first || cell==second;
    }

    private boolean tick(int age) {
        var player = cast.player;
        if (ACTIVE.get(player)!=this || player.isSpectator()) return false;
        if (age%20==0) sync(TICKS-age);
        Vec3 center = player.position();
        for (var target : cast.enemies(center,OUTER)) {
            if (cast.allied(target) || !(target instanceof Mob || target instanceof ServerPlayer p && !p.isCreative())) continue;
            int strength = zone(target.position().distanceToSqr(center));
            cast.effect(target,MobEffects.MOVEMENT_SLOWDOWN,2,strength);
            if (strength==2) {
                if (target.canFreeze()) {
                    int frozen = target.getTicksFrozen();
                    int cap = target.getTicksRequiredToFreeze()+4;
                    if (frozen<cap) target.setTicksFrozen(Math.min(cap,frozen+12));
                }
                if (coldPulse(age)) cast.magicDamage(target,2);
            }
        }
        if (player.mayBuild()) snow(center,age);
        return true;
    }

    // Stagger the footprint across five ticks, renewing only this spell's snow.
    private void snow(Vec3 center,int age) {
        var level = cast.level;
        var leases = TerrainLeases.of(level);
        BlockPos origin = BlockPos.containing(center);
        int extent = (int)OUTER;
        for (int x=-extent+age%5;x<=extent;x+=5) for (int z=-extent;z<=extent;z++) {
            if (!snowPatch(origin.getX()+x,origin.getZ()+z)) continue;
            BlockPos column = origin.offset(x,0,z);
            double dx = column.getX()+.5-center.x, dz = column.getZ()+.5-center.z;
            if (zone(dx*dx+dz*dz)==0 || !level.hasChunkAt(column)) continue;
            for (int y=2;y>=-2;y--) {
                BlockPos pos = column.above(y);
                var state = level.getBlockState(pos);
                if (state.is(Blocks.SNOW) || state.isAir() && Blocks.SNOW.defaultBlockState().canSurvive(level,pos)) {
                    if (level.mayInteract(cast.player,pos)) leases.crownSnow(level,pos);
                    break;
                }
                if (!state.isAir() && !state.getCollisionShape(level,pos).isEmpty()) break;
            }
        }
    }

    // First intersection of a swept segment, including shots that cross the entire sphere in one tick.
    static double entry(Vec3 from, Vec3 to, Vec3 center) {
        Vec3 offset = from.subtract(center), delta = to.subtract(from);
        double c = offset.lengthSqr()-PROJECTILE_RADIUS*PROJECTILE_RADIUS;
        if (c<=0) return 0;
        double a = delta.lengthSqr(), b = offset.dot(delta), disc = b*b-a*c;
        if (a<1e-10 || b>=0 || disc<0) return Double.POSITIVE_INFINITY;
        double t = (-b-Math.sqrt(disc))/a;
        return t<=1 ? t : Double.POSITIVE_INFINITY;
    }

    static Vec3 intercept(ServerLevel level,Vec3 from,Vec3 to) {
        IceCrown nearest = null;
        double first = Double.POSITIVE_INFINITY;
        for (var crown : ACTIVE.values()) {
            var c = crown.cast;
            if (c.level!=level || !c.validCaster() || level.getGameTime()-crown.start>=TICKS) continue;
            double t = entry(from,to,c.player.getBoundingBox().getCenter());
            if (t<first) { first=t; nearest=crown; }
        }
        if (nearest==null) return null;
        Vec3 point = from.lerp(to,first);
        nearest.cast.sound(SoundEvents.GLASS_BREAK,point,.45F,1.7F);
        nearest.cast.particles(new BlockParticleOption(ParticleTypes.BLOCK,Blocks.BLUE_ICE.defaultBlockState()),point,20,.4,.16);
        nearest.cast.particles(ParticleTypes.SNOWFLAKE,point,12,.4,.12);
        return point;
    }

    public static boolean stop(Projectile shot) {
        if (HELD.contains(shot)) return true;
        if (ACTIVE.isEmpty() || !(shot.level() instanceof ServerLevel level) || shot.isRemoved()) return false;
        Vec3 from = shot.position(), to = from.add(shot.getDeltaMovement());
        Vec3 point = intercept(level,from,to);
        if (point==null) return false;
        HELD.add(shot);
        shot.setPos(point);
        shot.setDeltaMovement(Vec3.ZERO);
        shot.hurtMarked = true;
        ArcaneVisuals.iceProjectile(shot,point,10);
        MagicRuntime.scheduleWorld(level,9,age -> !shot.isRemoved(),() -> {
            HELD.remove(shot);
            if (shot.isRemoved()) return;
            if (shot instanceof AbstractArrow arrow && arrow.pickup==AbstractArrow.Pickup.ALLOWED)
                shot.spawnAtLocation(arrow.getPickupItemStackOrigin().copy());
            shot.discard();
        });
        return true;
    }
}
