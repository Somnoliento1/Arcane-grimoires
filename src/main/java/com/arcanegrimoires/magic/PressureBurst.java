package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Three independently piercing, server-authoritative high-pressure jets. */
public final class PressureBurst {
    public static final int SHOTS=3,INTERVAL=2,FORBIDDEN_SHOTS=8;
    public static final float DAMAGE=2.5F;
    public static final double RANGE=29,SPEED=2.6,WIDTH=.3,PUSH=.20;
    public static final int FLIGHT_STEPS=(int)Math.ceil(RANGE/SPEED);
    public static final ResourceKey<DamageType> DAMAGE_TYPE=ResourceKey.create(Registries.DAMAGE_TYPE,ArcaneGrimoires.id("abyssal_pressure"));

    private PressureBurst(){}

    static void cast(Cast c){cast(c,SHOTS);}

    static void cast(Cast c,int shots){
        fire(c,0);
        // The first jet launches at activation, the next ones exactly every 2 ticks.
        c.later((shots-1)*INTERVAL,age->{
            int elapsed=age+1;
            if(elapsed%INTERVAL==0)fire(c,elapsed/INTERVAL);
            return true;
        });
    }

    public static int launchTick(int shot){return shot*INTERVAL;}
    public static double stepLength(double remaining){return Math.max(0,Math.min(SPEED,remaining));}

    private static void fire(Cast c,int shot){
        Vec3 origin=c.caster.getEyePosition(),direction=c.currentAim();
        if(direction.lengthSqr()<.99)return;
        var source=new DamageSource(c.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE),c.caster,c.caster);
        c.sound(SoundEvents.TRIDENT_THROW.value(),origin,.63F,1.60F+shot*.07F);
        c.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED,origin,.55F,1.44F+shot*.08F);
        var jet=new Jet(c,source,shot,origin,direction);
        if(jet.advance())c.later(FLIGHT_STEPS-1,age->jet.advance());
    }

    private static final class Jet{
        final Cast cast;
        final DamageSource source;
        final int shot;
        final Vec3 direction;
        final Set<UUID> struck=new HashSet<>();
        Vec3 cursor;
        double remaining=RANGE;
        int step,redirectDelay;
        Jet(Cast cast,DamageSource source,int shot,Vec3 origin,Vec3 direction){
            this.cast=cast;this.source=source;this.shot=shot;this.cursor=origin;this.direction=direction;
            if(cast.player==null)remaining=CorruptedMageEntity.ATTACK_RANGE;
        }
        boolean advance(){
            double travel=stepLength(remaining);if(travel<=1e-6)return false;
            Vec3 from=cursor;
            var block=cast.level.clip(new ClipContext(from,from.add(direction.scale(travel)),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,cast.caster));
            Vec3 to=block.getLocation();
            var route=step>=redirectDelay?SpatialPortals.route(cast.level,from,to,direction):null;
            if(route!=null)to=route.crossing();
            if (IceCrown.intercept(cast.level,from,to)!=null) return false;
            var impacts=new ArrayList<Vec3>();
            for(var contact:cast.projectileContacts(from,to,WIDTH)){
                var target=contact.entity();if(!struck.add(target.getUUID()))continue;
                // BYPASSES_COOLDOWN belongs only to this damage type: each jet may deal its full magic hit.
                if(cast.strike(target,source,DAMAGE))ElementalCombos.touch(cast,target);
                if(target.isAlive())cast.push(target,direction.scale(PUSH));
                impacts.add(contact.point());
                cast.particles(ParticleTypes.SPLASH,contact.point(),7,.18,.055);
            }
            Vec3 tail=from.lerp(to,.48);
            cast.particles(ParticleTypes.BUBBLE_POP,tail,5,.12,.022);
            cast.particles(ParticleTypes.SPLASH,tail,5,.13,.025);
            remaining-=travel;
            boolean blocked=route==null&&block.getType()!=HitResult.Type.MISS;
            boolean end=blocked||remaining<=1e-6;
            if(blocked)cast.particles(ParticleTypes.SPLASH,to,12,.20,.065);
            ArcaneVisuals.pressureTrace(cast,shot,step,from,to,direction,end,impacts);
            if(route!=null){cursor=route.exit();redirectDelay=step+3;}else cursor=to;
            step++;
            return !end;
        }
    }
}
