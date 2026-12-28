package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ArcaneVisuals.GaleStroke;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

public final class WindBarrage {
    public static final int SLOT = 4;
    static final int WINDOW = 240, BLADES = 5;
    private static final double RANGE = 25, SPEED = 2, TURN = Math.toRadians(4.5);
    private static final ResourceKey<DamageType> CUT =
            ResourceKey.create(Registries.DAMAGE_TYPE, ArcaneGrimoires.id("wind_cut"));
    private static final Map<ServerPlayer,WindBarrage> ACTIVE = new IdentityHashMap<>();

    // Planted charges are already paid for. Only a free charge can add a direct fan.
    static final class Charges {
        int free = 4, planted;
        boolean plant() {
            if (free == 0) return false;
            free--;
            planted++;
            return true;
        }
        boolean fire() {
            planted = 0;
            if (free == 0) return false;
            free--;
            return true;
        }
        boolean done() { return free == 0 && planted == 0; }
    }

    private final Cast initial;
    private final int cooldown;
    private final Charges charges = new Charges();
    private final List<GaleStroke> seals = new ArrayList<>(4);

    private WindBarrage(Cast c) {
        initial = c;
        cooldown = GrimoireHolder.of(c.player).active*8 + SLOT;
    }

    public static boolean isSpell(AbstractGrimoire book, int slot) {
        return slot == SLOT && book != null && "cutting_gale".equals(book.id);
    }

    public static int heldCooldown(ServerPlayer player) {
        var active = ACTIVE.get(player);
        return active == null ? -1 : active.cooldown;
    }

    public static void start(Cast c) { start(c,false); }

    public static void start(Cast c, boolean plant) {
        var volley = new WindBarrage(c);
        ACTIVE.put(c.player,volley);
        volley.press(c,plant);
        c.schedule(WINDOW, age -> {
            if (ACTIVE.get(c.player) != volley || age+1 >= WINDOW) return false;
            if ((age+1)%20 == 0) {
                if (!volley.seals.isEmpty()) volley.sync();
                if (GrimoireHolder.of(c.player).active*8+SLOT == volley.cooldown) volley.status();
            }
            return true;
        },volley::finish,false);
    }

    public static boolean repeat(ServerPlayer player, AbstractGrimoire book, boolean plant) {
        var volley = ACTIVE.get(player);
        if (volley == null) return false;
        if (!volley.initial.validCaster() || player.serverLevel().getGameTime()-volley.initial.visualSequence >= WINDOW) {
            volley.finish();
            return false;
        }
        var data = GrimoireHolder.of(player);
        if (volley.cooldown != data.active*8+SLOT) return false;
        var c = new Cast(player,book,SLOT);
        if (!volley.press(c,plant)) return false;
        data.focusCast(book);
        ArcaneVisuals.cast(c,SLOT);
        return true;
    }

    private void status() {
        long left = WINDOW - (initial.level.getGameTime()-initial.visualSequence);
        ArcaneNetwork.tell(initial.player,"message.arcane_grimoires.gale.charges",
                charges.free, charges.planted, (left+19)/20);
    }

    private void sync() { ArcaneVisuals.galeVolley(initial,true,seals); }

    private void finish() {
        if (!ACTIVE.remove(initial.player,this)) return;
        if (!seals.isEmpty()) {
            seals.clear();
            sync();
        }
        if (initial.validCaster()) {
            ArcaneNetwork.tell(initial.player,"message.arcane_grimoires.gale."+
                    (charges.done() ? "spent" : "expired"));
            ArcaneNetwork.send(initial.player);
        }
    }

    private boolean press(Cast c, boolean plant) {
        if (plant) {
            if (!charges.plant()) {
                ArcaneNetwork.tell(c.player,"message.arcane_grimoires.gale.detonate");
                return false;
            }
            Vec3 center = c.eye.add(0,-.35,0);
            seals.add(new GaleStroke(center,c.look,0));
            sync();
            c.sound(SoundEvents.AMETHYST_BLOCK_CHIME,center,.75F,1.3F);
        } else {
            List<Blade> flight = new ArrayList<>(20);
            if (!seals.isEmpty()) {
                Vec3 aim = c.aim(RANGE);
                var target = c.aimedEnemy(c.eye,aim,.28);
                if (target!=null) aim = target.getBoundingBox().getCenter();
                for (var seal : seals) {
                    Vec3 axis = aim.subtract(seal.from()).normalize();
                    fan(c,flight,seal.from(),axis.lengthSqr()<.5 ? c.look : axis,target,true);
                }
                seals.clear();
                sync();
            }
            if (charges.fire()) fan(c,flight,c.eye,c.look,null,false);
            launch(c,flight);
        }
        if (charges.done()) finish(); else status();
        return true;
    }

    private static void fan(Cast c,List<Blade> flight,Vec3 origin,Vec3 axis,LivingEntity target,boolean planted) {
        Vec3 right = axis.cross(new Vec3(0,1,0)).normalize();
        if (right.lengthSqr()<.5) right = c.right;
        for (int i=-2;i<=2;i++) {
            Vec3 dir = axis.add(right.scale(i*(planted?.056:.097))).normalize();
            flight.add(new Blade(origin,dir,planted?target:null,(i%2==0?.68F:-.68F)+i*.09F));
        }
        c.sound(SoundEvents.PLAYER_ATTACK_SWEEP,origin,.75F,planted?1.62F:1.35F);
    }

    static Vec3 steer(Vec3 direction, Vec3 desired) {
        double dot = direction.dot(desired);
        if (dot<=0) return direction; // Never turn back after a dodge.
        if (dot>=Math.cos(TURN)) return desired;
        Vec3 lateral = desired.subtract(direction.scale(dot)).normalize();
        return direction.scale(Math.cos(TURN)).add(lateral.scale(Math.sin(TURN))).normalize();
    }

    private static void launch(Cast c,List<Blade> blades) {
        var damage = new DamageSource(c.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(CUT),c.player,c.player);
        c.later((int)Math.ceil(RANGE/SPEED), age -> {
            List<GaleStroke> traces = new ArrayList<>(blades.size());
            blades.removeIf(blade -> !blade.advance(c,damage,age,traces));
            ArcaneVisuals.galeVolley(c,false,traces);
            return !blades.isEmpty();
        });
    }

    private static final class Blade {
        Vec3 position, direction;
        LivingEntity lock;
        final float roll;
        int portalReady;

        Blade(Vec3 position, Vec3 direction, LivingEntity lock, float roll) {
            this.position = position;
            this.direction = direction;
            this.lock = lock;
            this.roll = roll;
        }

        boolean advance(Cast c, DamageSource damage, int age, List<GaleStroke> traces) {
            // Leave the seal as a visible fan before bending toward the locked target.
            if (lock != null && age >= 2) {
                Vec3 desired = lock.getBoundingBox().getCenter().subtract(position).normalize();
                if (!c.enemy(lock) || desired.dot(direction)<=0) lock = null;
                else direction = steer(direction,desired);
            }
            double distance = Math.min(SPEED,RANGE-age*SPEED);
            var block = c.level.clip(new ClipContext(position,position.add(direction.scale(distance)),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,c.player));
            Vec3 end = block.getLocation();
            var portal = age>=portalReady ? SpatialPortals.route(c.level,position,end,direction.scale(SPEED)) : null;
            if (portal!=null) end = portal.crossing();
            if (IceCrown.intercept(c.level,position,end)!=null) return false;
            var contacts = c.projectileContacts(position,end,.24);
            if (!contacts.isEmpty()) {
                var first = contacts.getFirst();
                traces.add(new GaleStroke(position,first.point(),roll));
                c.piercingDamage(first.entity(),5,damage);
                c.particles(net.minecraft.core.particles.ParticleTypes.GUST,first.point(),1,.04,.01);
                return false;
            }
            traces.add(new GaleStroke(position,end,roll));
            if (portal!=null) {
                position = portal.exit();
                portalReady = age+3;
                return true;
            }
            position = end;
            return block.getType()==HitResult.Type.MISS;
        }
    }
}
