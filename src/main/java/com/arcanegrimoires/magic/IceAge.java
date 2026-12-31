package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class IceAge {
    public static final int CHANNEL = 80, DURATION = 440, RADIUS = 82;
    static final int DROPS = 14, FLIGHT = 20;
    private static final Map<ServerPlayer, IceAge> CHANNELS = new HashMap<>();
    private final Cast cast;
    private final Vec3 center, feet;
    private final GlacierField field;
    private final List<GlacierGuard> guards = new ArrayList<>();
    private final Vec3[] strikes = new Vec3[DROPS];

    private IceAge(Cast c) {
        cast = c;
        feet = c.player.position();
        Vec3 aim = c.aimGround(25);
        // A crosshair above the horizon can otherwise leave the entire domain in midair.
        Vec3 floor = c.clip(aim.add(0,.12,0),aim.add(0,-64,0));
        center = floor.y>aim.y-64 ? floor.add(0,.05,0) : aim;
        c.focusVisual(center);
        field = new GlacierField(c,center);
    }

    static boolean channeling(ServerPlayer player) {
        return CHANNELS.containsKey(player);
    }

    static void start(Cast c) {
        var age = new IceAge(c);
        CHANNELS.put(c.player,age);
        c.sound(SoundEvents.BEACON_ACTIVATE,age.feet,1.5F,.68F);
        age.tick(0);
        c.schedule(DURATION-1,i -> age.tick(i+1),age::finish,false);
    }

    public static double radius(double age) {
        return RADIUS * Math.clamp(age / CHANNEL, 0, 1);
    }

    static int launch(int index) {
        return CHANNEL + index * (DURATION - CHANNEL - FLIGHT - 1) / (DROPS - 1);
    }

    private boolean tick(int age) {
        if (cast.player.isSpectator()) return false;
        if (age%20==0) ArcaneVisuals.iceAge(cast,center,age);
        if (age<CHANNEL) {
            hover(age);
            if (cast.player.mayBuild()) field.expand(age);
            if (age%12==0) cast.sound(SoundEvents.GLASS_PLACE,center,1.7F,.55F+age*.012F);
            return true;
        }
        if (age==CHANNEL) {
            release();
            GlacierGuard.summon(cast,center,field,guards);
            cast.sound(SoundEvents.BEACON_DEACTIVATE,center,2,.6F);
        }
        var foes = cast.enemies(center,RADIUS);
        foes.removeIf(e -> !enemy(e));
        for (var e : foes) {
            if (age%5==0) cast.effect(e,MobEffects.MOVEMENT_SLOWDOWN,5,2);
            int cap = e.getTicksRequiredToFreeze()+4;
            if (e.getTicksFrozen()<cap) e.setTicksFrozen(Math.min(cap,e.getTicksFrozen()+16));
            if (age%20==19 && Cast.spellHit(cast.player, cast.book.id, e, cast.level.damageSources().freeze(),cast.scaledDamage(2))) ElementalCombos.touch(cast,e);
        }
        for (int i=0;i<DROPS;i++) {
            if (age==launch(i)) {
                double angle = i*2.399963, r = cast.radius(RADIUS) * (7 + (i*13)%27) / 38.0;
                Vec3 point = foes.isEmpty() ? field.surface(r*Math.cos(angle),r*Math.sin(angle))
                        : cast.ground(foes.get(i%foes.size()).position());
                strikes[i] = point;
                cast.showSkyDrop(ArcaneVisuals.DropForm.GLACIER,point,new Vec3(0,31,0),0,FLIGHT);
            }
            if (age==launch(i)+FLIGHT) shatter(strikes[i]);
        }
        return true;
    }

    private boolean enemy(LivingEntity e) {
        return !cast.allied(e) && SpellEffects.combatant(e);
    }

    private void hover(int age) {
        var player = cast.player;
        if (player.isPassenger()) return;
        double rise = Math.min(1, Math.min(age, CHANNEL-1-age)/12.0);
        Vec3 at = feet.add(0,1.65*rise*rise*(3-2*rise),0);
        player.resetFallDistance();
        player.setDeltaMovement(Vec3.ZERO);
        if (cast.canPlace(player,at)) {
            player.connection.teleport(at.x,at.y,at.z,player.getYRot(),player.getXRot(),
                    Set.of(RelativeMovement.X_ROT,RelativeMovement.Y_ROT));
        }
    }

    private void shatter(Vec3 point) {
        var magic = cast.level.damageSources().indirectMagic(cast.player,cast.player);
        for (var e : cast.enemies(point,4.7)) {
            if (enemy(e) && cast.piercingDamage(e,13,magic)) ElementalCombos.touch(cast,e);
        }
        cast.level.sendParticles(ParticleTypes.SNOWFLAKE,point.x,point.y+1,point.z,54,1.6,1,1.6,.17);
        cast.sound(SoundEvents.GLASS_BREAK,point,1.6F,.62F);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(),point,.65F,1.3F);
    }

    private void release() {
        if (CHANNELS.remove(cast.player,this)) cast.player.resetFallDistance();
    }

    private void finish() {
        release();
        guards.forEach(GlacierGuard::dismiss);
        field.restore();
        ArcaneVisuals.iceAge(cast,center,-1);
    }
}
