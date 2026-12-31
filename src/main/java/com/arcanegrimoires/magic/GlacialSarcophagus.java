package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class GlacialSarcophagus {
    public static final int CLOSE = 24, APEX = 64, IMPACT = 70;
    public static final double RADIUS = 6.5, RISE = 7, BLAST = 5.5;
    static final int RANGE = 25, SLOW = 70;
    static final float DAMAGE = 18;
    private record Hold(GlacialSarcophagus owner, boolean priorNoGravity) {}
    private static final Map<LivingEntity,Hold> HELD = new java.util.IdentityHashMap<>();
    private final Cast cast;
    private final Vec3 center;
    private final Map<LivingEntity,Vec3> caught = new LinkedHashMap<>();
    private double lift = RISE;
    private boolean shattered;

    private GlacialSarcophagus(Cast c,Vec3 point) {
        cast = c;
        center = point;
    }

    public static double ease(double t) {
        t = Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }

    public static double closure(double age) {
        return ease((age-4)/(CLOSE-4));
    }

    public static double elevation(double age,double height) {
        if (age<=APEX) return height*ease((age-CLOSE)/(APEX-CLOSE));
        double fall = Math.min(1,(age-APEX)/(IMPACT-APEX));
        return height*(1-fall*fall);
    }

    // The shell's vertical center is 1.55 blocks above its base. Ease feet into
    // the socket at closure and back onto the ground during the downward stroke.
    public static Vec3 anchor(Vec3 base,Vec3 center,double bodyHeight,double age,double lift) {
        double blend = ease((age-CLOSE)/5)*ease((IMPACT-age)/2);
        Vec3 core = center.add(0,Math.max(0,1.55-bodyHeight*.5),0);
        return base.lerp(core,blend).add(0,elevation(age,lift),0);
    }

    static void start(Cast c) {
        var aim = c.level.clip(new ClipContext(c.eye,c.eye.add(c.look.scale(RANGE)),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,c.player));
        var target = c.aimedEnemy(c.eye,aim.getLocation(),.15);
        Vec3 point = target!=null ? target.position() : aim.getLocation();
        if (target==null && aim.getType()==HitResult.Type.BLOCK)
            point = point.add(Vec3.atLowerCornerOf(aim.getDirection().getNormal()).scale(.08));
        var ground = c.level.clip(new ClipContext(point.add(0,.18,0),point.add(0,-8,0),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,c.player));
        Vec3 base = ground.getLocation();
        if (ground.getType()==HitResult.Type.MISS || base.subtract(c.eye).horizontalDistanceSqr()>RANGE*RANGE+1e-6
                || !c.level.hasChunkAt(BlockPos.containing(base)) || !c.level.getWorldBorder().isWithinBounds(BlockPos.containing(base))) {
            c.fail("message.arcane_grimoires.sarcophagus.ground");
            return;
        }
        var spell = new GlacialSarcophagus(c,base);
        c.focusVisual(base);
        c.sound(SoundEvents.GLASS_BREAK,base,1.4F,.54F);
        spell.tick(0);
        c.schedule(IMPACT,age -> spell.tick(age+1),spell::finish,false);
    }

    private boolean foe(LivingEntity e) {
        return SpellEffects.combatant(e)
                && !(e instanceof net.minecraft.server.level.ServerPlayer p &&
                        com.arcanegrimoires.data.GrimoireHolder.of(p).fullBond("eternal_winter"))
                && cast.enemy(e) && !cast.allied(e);
    }

    private void gather(int age) {
        for (var e : cast.enemies(center,RADIUS)) {
            // The colossus is too big for the claw: only the final blast reaches it.
            if (e instanceof com.arcanegrimoires.coliseum.ColossusPartEntity || !foe(e) || caught.containsKey(e) || HELD.containsKey(e)) continue;
            e.stopRiding();
            // Preserve the approach angle and a little space between captured bodies.
            Vec3 offset = e.position().subtract(center).multiply(1,0,1);
            caught.put(e,center.add(offset.scale(.125)));
        }
        if (age==0) return;
        double remaining = 1-closure(age-1);
        double fraction = (closure(age)-closure(age-1))/remaining;
        for (var entry : caught.entrySet()) {
            var e = entry.getKey();
            Vec3 destination = e.position().lerp(entry.getValue(),fraction);
            if (fraction>0) move(e,destination);
            if (age==CLOSE) {
                if (e.position().distanceToSqr(center)>2.5*2.5) continue;
                entry.setValue(e.position());
                // Reserve clearance for the body-centered offset as well as the lift.
                Vec3 seat = anchor(e.position(),center,e.getBbHeight(),APEX,0);
                Vec3 shift = seat.subtract(e.position());
                var box = e.getBoundingBox().expandTowards(shift.x,0,shift.z);
                double extra = Math.max(0,shift.y);
                for (var shape : cast.level.getBlockCollisions(e,box.expandTowards(0,lift+extra,0))) {
                    double clearance = shape.collide(net.minecraft.core.Direction.Axis.Y,box,lift+extra);
                    lift = Math.max(0,clearance-extra);
                }
            }
        }
    }

    private void move(LivingEntity e,Vec3 destination) {
        e.resetFallDistance();
        e.setDeltaMovement(Vec3.ZERO);
        Vec3 delta = destination.subtract(e.position());
        if (delta.lengthSqr()<1e-8) return;
        // The closing sweep still follows terrain collisions.
        e.move(MoverType.SELF,delta);
        e.resetFallDistance();
        if (e instanceof ServerPlayer player)
            player.connection.teleport(e.getX(),e.getY(),e.getZ(),player.getYRot(),player.getXRot(),
                    Set.of(RelativeMovement.X_ROT,RelativeMovement.Y_ROT));
    }

    private void hold(LivingEntity e,Vec3 base,int age) {
        if (age==CLOSE) {
            HELD.put(e,new Hold(this,e.isNoGravity()));
            e.setNoGravity(true);
            e.hurtMarked = true;
        }
        if (age<IMPACT) SpellEffects.mark(e,SpellEffects.Mark.FROZEN,Math.min(2,IMPACT-age));
        Vec3 feet = anchor(base,center,e.getBbHeight(),age,lift);
        e.resetFallDistance();
        e.setDeltaMovement(Vec3.ZERO);
        if (!cast.canPlace(e,feet)) {
            move(e,feet);
        } else if (e instanceof ServerPlayer player) {
            player.connection.teleport(feet.x,feet.y,feet.z,player.getYRot(),player.getXRot(),
                    Set.of(RelativeMovement.X_ROT,RelativeMovement.Y_ROT));
        } else {
            e.setPos(feet);
        }
    }

    private void release(LivingEntity e) {
        Hold hold = HELD.get(e);
        if (hold==null || hold.owner()!=this) return;
        HELD.remove(e);
        e.setNoGravity(hold.priorNoGravity());
        e.resetFallDistance();
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = true;
        if (!shattered) ArcaneVisuals.sarcophagusAnchor(cast,e.getId(),center,-1);
    }

    // Restore before logout saves the player's NoGravity flag.
    public static void disconnect(ServerPlayer player) {
        Hold hold = HELD.get(player);
        if (hold!=null) {
            hold.owner().caught.remove(player);
            hold.owner().release(player);
        }
    }

    private boolean tick(int age) {
        caught.keySet().removeIf(e -> {
            if (foe(e) && e.position().distanceToSqr(center)<=16*16
                    && (age>CLOSE || !HELD.containsKey(e))) return false;
            release(e);
            return true;
        });
        if (age<=CLOSE) gather(age);
        if (age==CLOSE) {
            caught.keySet().removeIf(e -> e.position().distanceToSqr(center)>2.5*2.5);
            cast.sound(SoundEvents.AMETHYST_CLUSTER_BREAK,center,1.6F,.55F);
        }
        if (age>=CLOSE) caught.forEach((e,base) -> hold(e,base,age));
        if (age==APEX) cast.sound(SoundEvents.TRIDENT_RIPTIDE_3.value(),center.add(0,lift,0),1,.7F);
        if (age%10==0 || age==CLOSE || age==APEX) sync(age);
        if (age<IMPACT) return true;
        shattered = true;
        caught.keySet().forEach(this::release);
        caught.clear();
        for (var hit : cast.enemies(center,BLAST)) {
            if (!foe(hit)) continue;
            cast.magicDamage(hit,DAMAGE);
            cast.effect(hit,MobEffects.MOVEMENT_SLOWDOWN,SLOW,2);
        }
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(),center,1.25F,.77F);
        cast.sound(SoundEvents.GLASS_BREAK,center,2,1.24F);
        cast.level.sendParticles(ParticleTypes.SNOWFLAKE,center.x,center.y+1,center.z,145,2.1,1.2,2.1,.32);
        for (var block : new net.minecraft.world.level.block.Block[]{Blocks.BLUE_ICE,Blocks.PACKED_ICE}) {
            cast.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK,block.defaultBlockState()),
                    center.x,center.y+1.3,center.z,82,1.6,1.1,1.6,.32);
        }
        return false;
    }

    private void sync(int age) {
        ArcaneVisuals.sarcophagus(cast,center,new Vec3(Math.atan2(-cast.right.z,cast.right.x),age,lift));
        if (age>=CLOSE && age<IMPACT) caught.forEach((e,base) ->
                ArcaneVisuals.sarcophagusAnchor(cast,e.getId(),base,e.getBbHeight()));
    }

    private void finish() {
        caught.keySet().forEach(this::release);
        if (!shattered) sync(-1);
        caught.clear();
    }
}
