package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.SteelCue;
import com.arcanegrimoires.net.SteelCue.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lluvia de Mil Hojas: swords born in a fan over the caster's head that chase the crosshair.
 * Holding the key fires until it is released; a short tap keeps firing until the key is pressed again.
 */
public final class BladeStorm {
    public static final int SLOT = 4, INTERVAL = 5, CHANNEL_TICKS = 200, TAP_TICKS = 6;
    public static final int FAN = 7;
    public static final double SPEED = 1.9, RANGE = 40, TURN_DEGREES = 12;
    public static final int FLIGHT_TICKS = (int) Math.ceil(RANGE / SPEED);
    public static final float DAMAGE = 2.5F;
    private static final double WIDTH = .28;
    private static final AttributeModifier SLOW = new AttributeModifier(ArcaneGrimoires.id("blade_storm"),
            -.2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final Map<ServerPlayer, BladeStorm> ACTIVE = new IdentityHashMap<>();

    private static final class Blade {
        final int index;
        Vec3 point, velocity;
        int age, redirectDelay;
        boolean struck;

        Blade(int index, Vec3 point, Vec3 velocity) {
            this.index = index;
            this.point = point;
            this.velocity = velocity;
        }
    }

    private final Cast cast;
    private final int cooldownSlot;
    private final List<Blade> blades = new ArrayList<>();
    private int elapsed;

    private BladeStorm(Cast cast) {
        this.cast = cast;
        cooldownSlot = GrimoireHolder.of(cast.player).active * 8 + SLOT;
    }

    public static boolean isSpell(AbstractGrimoire book, int slot) {
        return slot == SLOT && book != null && "phantom_steel".equals(book.id);
    }

    public static boolean active(ServerPlayer player) { return ACTIVE.containsKey(player); }

    /** The cooldown waits at its full value while the swords are being fired. */
    public static int heldCooldown(ServerPlayer player) {
        var storm = ACTIVE.get(player);
        return storm == null ? -1 : storm.cooldownSlot;
    }

    static void snapshot(ServerPlayer player, List<SteelCue> cues) {
        var storm = ACTIVE.get(player);
        if (storm != null && player.level() == storm.cast.level) { cues.add(storm.cue(true)); }
    }

    public static void start(Cast cast) {
        stop(cast.player);
        var storm = new BladeStorm(cast);
        ACTIVE.put(cast.player, storm);
        cast.focusVisual(cast.eye.add(cast.look.scale(12)));
        var speed = cast.player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) { speed.addOrUpdateTransientModifier(SLOW); }
        SteelCue.sendAroundCaster(cast, storm.cue(true));
        cast.sound(SoundEvents.TRIDENT_RETURN, cast.eye, 1.1F, .8F);
        // Swords already in the air outlive the channel, so the job lasts one flight longer.
        MagicRuntime.schedule(cast.player, CHANNEL_TICKS + FLIGHT_TICKS + 2, storm::tick, storm::finish, false);
    }

    /** The key went up, or the client lost control of it (focus, menus) when {@code released} is false. */
    public static void release(ServerPlayer player, boolean released) {
        var storm = ACTIVE.get(player);
        if (storm != null && !(released && latches(storm.elapsed))) { storm.finish(); }
    }

    static boolean latches(int heldTicks) { return heldTicks < TAP_TICKS; }

    /** The single way out: repeated key, death, dimension change, disconnection, swap or timeout. */
    public static void stop(ServerPlayer player) {
        var storm = ACTIVE.get(player);
        if (storm != null) { storm.finish(); }
    }

    static int shotAt(int tick) {
        return tick > 0 && tick <= CHANNEL_TICKS && tick % INTERVAL == 0 ? tick / INTERVAL - 1 : -1;
    }

    /** Neighbouring places never fire one after the other. */
    public static int fanSlot(int shot) { return shot * 3 % FAN; }

    public static Vec3 fanPoint(Vec3 eye, float yaw, int slot) {
        Vec3 forward = Vec3.directionFromRotation(0, yaw);
        Vec3 right = new Vec3(-forward.z, 0, forward.x);
        double angle = Math.toRadians(-72 + 144.0 * slot / (FAN - 1));
        return eye.subtract(forward.scale(.8)).add(right.scale(1.45 * Math.sin(angle))).add(0, .30 + .85 * Math.cos(angle), 0);
    }

    /** Turns the velocity toward the wanted direction without exceeding the limit. */
    static Vec3 steer(Vec3 velocity, Vec3 wanted, double maxDegrees) {
        double speed = velocity.length();
        Vec3 from = velocity.scale(1 / speed), to = wanted.normalize();
        double angle = Math.acos(Math.clamp(from.dot(to), -1, 1));
        double limit = Math.toRadians(maxDegrees);
        if (angle <= limit) { return to.scale(speed); }
        Vec3 side = to.subtract(from.scale(from.dot(to)));
        if (side.lengthSqr() < 1.0E-8) { return velocity; }
        return from.scale(Math.cos(limit)).add(side.normalize().scale(Math.sin(limit))).scale(speed);
    }

    private boolean tick(int scheduledAge) {
        boolean firing = ACTIVE.get(cast.player) == this;
        if (firing) {
            var data = GrimoireHolder.of(cast.player);
            if (cast.player.isSpectator() || data.binding || !data.assigned() || !isSpell(data.activeBook(), SLOT)
                    || !SpellEffects.canAttack(cast.player)) {
                finish();
                firing = false;
            }
        }
        Vec3 aim = blades.isEmpty() && !firing ? null : crosshair();
        if (firing) {
            elapsed = scheduledAge + 1;
            int shot = shotAt(elapsed);
            if (shot >= 0) { launch(shot, aim); }
            if (elapsed % 20 == 0) { SteelCue.sendAroundCaster(cast, cue(true)); }
            if (elapsed >= CHANNEL_TICKS) { finish(); }
        }
        if (!blades.isEmpty()) {
            for (Blade blade : blades) { advance(blade, aim); }
            boolean struck = blades.stream().anyMatch(blade -> blade.struck);
            if (struck || scheduledAge % 2 == 0) { sync(); }
            blades.removeIf(blade -> blade.struck || blade.age >= FLIGHT_TICKS);
        }
        return ACTIVE.get(cast.player) == this || !blades.isEmpty();
    }

    private Vec3 crosshair() {
        Vec3 eye = cast.player.getEyePosition();
        Vec3 end = cast.clip(eye, eye.add(cast.player.getLookAngle().scale(RANGE)));
        return cast.firstContact(eye, end).orElse(end);
    }

    private void launch(int shot, Vec3 aim) {
        Vec3 eye = cast.player.getEyePosition();
        // A low ceiling or a wall behind the caster must not let swords appear on the other side.
        Vec3 wanted = fanPoint(eye, cast.player.getYRot(), fanSlot(shot));
        Vec3 origin = cast.clip(eye, wanted);
        if (origin.distanceToSqr(wanted) > 1.0E-4) { origin = eye.lerp(origin, .85); }
        Vec3 direction = aim.subtract(origin);
        if (direction.lengthSqr() < 1) { direction = cast.player.getLookAngle(); }
        blades.add(new Blade(shot, origin, direction.normalize().scale(SPEED)));
        cast.sound(SoundEvents.TRIDENT_THROW.value(), origin, .38F, 1.45F + .07F * (shot % 4));
    }

    private void advance(Blade blade, Vec3 aim) {
        blade.age++;
        Vec3 wanted = aim.subtract(blade.point);
        // Once the sword has passed the aimed point it keeps going instead of circling around it.
        if (wanted.lengthSqr() > SPEED * SPEED && wanted.dot(blade.velocity) > 0) {
            blade.velocity = steer(blade.velocity, wanted, TURN_DEGREES);
        }
        Vec3 from = blade.point, to = from.add(blade.velocity);
        var block = cast.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cast.player));
        Vec3 end = block.getLocation();
        var route = blade.age >= blade.redirectDelay ? SpatialPortals.route(cast.level, from, end, blade.velocity) : null;
        if (route != null) { end = route.crossing(); }
        Vec3 frost = IceCrown.intercept(cast.level,from,end);
        if (frost!=null) {
            blade.point = frost;
            blade.struck = true;
            return;
        }
        var contacts = cast.projectileContacts(from, end, WIDTH);
        if (!contacts.isEmpty()) {
            var contact = contacts.getFirst();
            cast.spectralDamage(contact.entity(), DAMAGE);
            blade.point = contact.point();
            blade.struck = true;
        } else if (route != null) {
            blade.point = route.exit();
            blade.redirectDelay = blade.age + 3;
        } else {
            blade.point = end;
            blade.struck = block.getType() != HitResult.Type.MISS;
        }
        if (blade.struck) { cast.sound(SoundEvents.TRIDENT_HIT, blade.point, .35F, 1.6F); }
    }

    private void sync() {
        ArcaneVisuals.steelFlock(cast, blades.stream()
                .map(blade -> new SteelCue.Blade(blade.index, blade.point, blade.velocity, blade.struck)).toList());
    }

    private SteelCue cue(boolean open) {
        return SteelCue.of(cast, Kind.STORM, cast.player.position(), Vec3.ZERO, elapsed, open ? 1 : 0, 0);
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        var speed = cast.player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) { speed.removeModifier(SLOW.id()); }
        SteelCue.sendAroundCaster(cast, cue(false));
        if (!cast.player.hasDisconnected()) { ArcaneNetwork.send(cast.player); }
    }
}
