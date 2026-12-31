package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.IdentityHashMap;
import java.util.Map;

public final class GrapplingVine {
    public static final int LIMIT=160;
    private static final Map<ServerPlayer,GrapplingVine> ACTIVE=new IdentityHashMap<>();
    private static final AttributeModifier SUSPEND=new AttributeModifier(ArcaneGrimoires.id("vine_hold"),
            -1,AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private final Cast cast;
    private final ServerPlayer player;
    private final LivingEntity target;
    private final BlockPos block;
    private final Vec3 anchor;
    private final boolean pull;
    private final int slot;
    private final ThornWoodSpecies wood;
    private Vec3 previous;
    private boolean held;
    private int age;

    private GrapplingVine(Cast cast, LivingEntity target, BlockPos block, Vec3 anchor, boolean pull) {
        this.cast=cast;
        player=cast.player;
        this.target=target;
        this.block=block;
        this.anchor=anchor;
        this.pull=pull;
        held=target==null;
        previous=player.position();
        wood=ThornWoodSpecies.detect(cast.level,previous);
        slot=GrimoireHolder.of(player).active*8+1;
    }

    public static boolean active(ServerPlayer player) { return ACTIVE.containsKey(player); }
    public static int heldCooldown(ServerPlayer player) {
        var vine=ACTIVE.get(player);
        return vine!=null && vine.held ? vine.slot : -1;
    }

    static void cast(Cast c) {
        boolean pull=c.player.isShiftKeyDown();
        double range=pull?18:24;
        var hit=c.level.clip(new ClipContext(c.eye,c.eye.add(c.look.scale(range)),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,c.player));
        var target=c.hits(c.eye,hit.getLocation(),.28).stream()
                .filter(e->!c.allied(e) && !e.isAlliedTo(c.player)
                        && e.getBoundingBox().distanceToSqr(c.eye)<=range*range)
                .findFirst().orElse(null);
        if (target==null && (pull || hit.getType()!=HitResult.Type.BLOCK)) {
            c.fail(pull?"message.arcane_grimoires.vine.enemy":"message.arcane_grimoires.vine.anchor");
            return;
        }
        Vec3 point=target==null?hit.getLocation():target.getBoundingBox().getCenter();
        var vine=new GrapplingVine(c,target,hit.getBlockPos(),point,pull);
        ACTIVE.put(c.player,vine);
        c.focusVisual(point);
        c.sound(SoundEvents.VINE_STEP,c.eye,1,.68F);
        vine.sync(0);
        c.schedule(LIMIT,t->vine.step(t+1),vine::finish,false);
    }

    public static void release(ServerPlayer p,int mode) {
        var vine=ACTIVE.get(p);
        if (vine==null || !vine.held) return;
        if (mode==0 && vine.age<5) {
            // A tap keeps the short dash but never enters suspension.
            vine.held=false;
            return;
        }
        vine.finish();
        if (mode==1 && vine.cast.validCaster() && SpellEffects.canAttack(p) && !p.isPassenger()) {
            Vec3 forward=p.getLookAngle().multiply(1,0,1).normalize();
            vine.cast.move(p,forward.scale(.82).add(0,.68,0));
        }
    }

    private void sync(int time) {
        ArcaneVisuals.vine(cast,new ArcaneVisuals.Vine(player.getId(),target==null?-1:target.getId(),anchor,time,wood));
    }

    private void finish() {
        if (!ACTIVE.remove(player,this)) return;
        player.getAttribute(Attributes.GRAVITY).removeModifier(SUSPEND.id());
        if (held) player.resetFallDistance();
        held=false;
        sync(-1);
        if (cast.validCaster()) ArcaneNetwork.send(player);
    }

    private boolean step(int time) {
        age=time;
        if (ACTIVE.get(player)!=this || time>=LIMIT || player.isPassenger() || player.isSpectator()
                || !SpellEffects.canAttack(player) || !cast.validCaster()) return false;
        if (target!=null && (!cast.enemy(target) || cast.allied(target) || !player.hasLineOfSight(target))) return false;
        if (target==null && (!cast.level.hasChunkAt(block)
                || cast.level.getBlockState(block).getCollisionShape(cast.level,block).isEmpty())) return false;
        Vec3 point=target==null?anchor:target.getBoundingBox().getCenter();
        Vec3 delta=point.subtract(player.getEyePosition());
        double dist=delta.length();
        if (dist>27) return false;
        if (time%10==0) sync(time);
        Vec3 motion=player.position().subtract(previous);
        previous=player.position();
        if (pull) {
            if (time==3) Cast.spellHit(cast.player, cast.book.id, target, cast.level.damageSources().thorns(player),cast.scaledDamage(3));
            if (time<3) return true;
            if (dist<1.65 || time>19 || !target.isAlive()) return false;
            Vec3 toward=player.getBoundingBox().getCenter().subtract(point);
            cast.move(target,toward.normalize().scale(Math.min(1.25,toward.length()*.27)).add(0,.075,0));
            return true;
        }
        if (time==5 && held) {
            player.getAttribute(Attributes.GRAVITY).addTransientModifier(SUSPEND);
        }
        player.resetFallDistance();
        if (!held) {
            if (time>17 || dist<1.2 || (time>3 && player.horizontalCollision)) return false;
            cast.move(player,delta.normalize().scale(Math.min(1.38,.44+dist*.09)));
        } else if (time<5 || dist>3.6 && time<=18 && !player.horizontalCollision) {
            cast.move(player,delta.normalize().scale(Math.min(1.38,Math.max(0,dist-1.2)*.42)));
        } else {
            // Damped spring below the hook. Preserve lateral movement from the rider's inputs.
            Vec3 spring=delta.add(0,-1.22,0).scale(.105);
            Vec3 velocity=motion.scale(.81).add(spring);
            if (velocity.length()>1) velocity=velocity.normalize();
            cast.move(player,velocity);
        }
        return true;
    }
}
