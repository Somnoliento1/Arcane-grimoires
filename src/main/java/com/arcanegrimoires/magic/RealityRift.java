package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Realidad Partida, the secret technique of Stellar Void. The raised hand gathers lightning, a line of light
 * cuts the world ahead and both halves part around a strip of open space. The strip is an image: no block changes.
 */
public final class RealityRift {
    public static final String BOOK = "stellar_void";
    public static final Component NAME = Component.translatable("spell.arcane_grimoires.reality_rift.name");
    public static final int MANA = 100;
    public static final int COOLDOWN = 300 * 20;

    /** The light in the palm splits in two, the line is drawn, the halves part. Each one falls on a beat of the theme. */
    public static final int SPLIT = 35, CUT = 43, OPEN = 57, OPENED = 159;
    public static final int CAMERA_RETURN = 156, CAMERA_END = 174;
    public static final int CLOSE = 171, CLOSED = 215, DURATION = 240;
    /** The theme beats every 14.3 ticks from the cut on. Eight beats tear the strip open, the next four shut it. */
    private static final double FIRST_BEAT = 57.3, BEAT = 14.3, SNAP = 1.2;
    private static final double[] STEPS = {.10, .22, .35, .48, .61, .74, .87, 1, .72, .45, .20, 0};

    public static final double NEAR = 3.5, LENGTH = 46, HALF_WIDTH = 17;
    public static final double HEIGHT = 120, DEPTH = 24;
    public static final double VISUAL_RANGE = 160;
    /** Fraction of the length where the strip is widest. */
    public static final double WIDEST = .6;

    static final float CUT_DAMAGE = 40, OPEN_DAMAGE = 60, VOID_DAMAGE = 14, CLOSE_DAMAGE = 50;
    private static final double REACH_UP = 48, REACH_DOWN = 24;

    private static final Map<UUID, Long> INVOKING = new HashMap<>();

    private final Cast cast;
    private final ServerLevel level;
    private final Vec3 origin;
    private final float yaw;
    private final Vec3 forward;
    private final Vec3 right;

    private RealityRift(Cast cast) {
        this.cast = cast;
        level = cast.level;
        origin = cast.player.position();
        yaw = cast.player.getYRot();
        forward = Vec3.directionFromRotation(0, yaw);
        right = new Vec3(-forward.z, 0, forward.x);
    }

    public static boolean belongsTo(AbstractGrimoire book) { return book != null && BOOK.equals(book.id); }

    /** While the camera is away the caster can neither act nor be hurt. */
    public static boolean invoking(ServerPlayer player) {
        Long end = INVOKING.get(player.getUUID());
        return end != null && player.serverLevel().getGameTime() < end;
    }

    public static void clear(ServerPlayer player) { INVOKING.remove(player.getUUID()); }

    public static void stop() { INVOKING.clear(); }

    /** 0 while there is only a line, 1 with the halves fully apart. It jumps on every beat and holds still between them. */
    public static double opening(double age) {
        int beat = beat(age);
        if (beat < 0 || age >= CLOSED) { return 0; }
        double from = beat == 0 ? 0 : STEPS[beat - 1], left = 1 - Math.min(1, sinceBeat(age) / SNAP);
        return STEPS[beat] + (from - STEPS[beat]) * left * left;
    }

    /** Index of the last beat that moved the halves, or -1 before the first one. */
    public static int beat(double age) {
        return age < FIRST_BEAT ? -1 : Math.min(STEPS.length - 1, (int) ((age - FIRST_BEAT) / BEAT));
    }

    /** Ticks since that beat; endless before the first one. */
    public static double sinceBeat(double age) {
        int beat = beat(age);
        return beat < 0 ? Double.POSITIVE_INFINITY : age - FIRST_BEAT - BEAT * beat;
    }

    /** Width of the strip along its length, both from 0 to 1. It starts as a knife point beside the caster. */
    public static double profile(double along) {
        if (along <= 0 || along >= 1) { return 0; }
        if (along <= WIDEST) { return Math.pow(along / WIDEST, .85); }
        double t = (along - WIDEST) / (1 - WIDEST);
        return Math.sqrt(1 - t * t);
    }

    /** Whether a body of this radius touches the strip, in blocks ahead of and beside the caster. */
    public static boolean touches(double ahead, double beside, double radius, double opening) {
        if (ahead < NEAR - radius || ahead > NEAR + LENGTH + radius) { return false; }
        double along = Mth.clamp((ahead - NEAR) / LENGTH, 0, 1);
        return Math.abs(beside) <= HALF_WIDTH * profile(along) * opening + radius;
    }

    public static void cast(Cast cast) {
        var rift = new RealityRift(cast);
        INVOKING.put(cast.player.getUUID(), cast.level.getGameTime() + CAMERA_RETURN);
        cast.player.setDeltaMovement(Vec3.ZERO);
        cast.player.hurtMarked = true;
        rift.sync(0);
        MagicRuntime.scheduleWorld(cast.level, DURATION, rift::tick);
    }

    private boolean tick(int age) {
        ServerPlayer player = cast.player;
        if (age < CUT && (!player.isAlive() || player.hasDisconnected() || player.level() != level)) {
            clear(player);
            sync(DURATION);
            return false;
        }
        Vec3 hand = origin.add(0, 2.1, 0);
        Vec3 middle = origin.add(forward.scale(NEAR + LENGTH * .4)).add(0, 3, 0);
        if (age == 2 || age == 21) { sound(SoundEvents.WARDEN_HEARTBEAT, hand, 2, .6F); }
        if (age == 6) { sound(SoundEvents.TRIDENT_RETURN, hand, 1.6F, .5F); }
        if (age == SPLIT) { sound(SoundEvents.AMETHYST_BLOCK_RESONATE, hand, 2.4F, 1.4F); }
        if (age == CUT) {
            sound(SoundEvents.TRIDENT_THUNDER.value(), middle, 5, 1.3F);
            sound(SoundEvents.WARDEN_SONIC_BOOM, middle, 4, 1.2F);
            strike(CUT_DAMAGE, 0);
        }
        if (age == OPEN) {
            sound(SoundEvents.END_PORTAL_SPAWN, middle, 5, .5F);
            sound(SoundEvents.GENERIC_EXPLODE.value(), middle, 4, .5F);
            strike(OPEN_DAMAGE, .15F);
        }
        if (age > OPEN && age < CLOSED) { engulf(age); }
        if (age == CLOSED) {
            sound(SoundEvents.LIGHTNING_BOLT_THUNDER, middle, 5, .7F);
            strike(CLOSE_DAMAGE, .10F);
        }
        if (age % 20 == 0 || age == CUT || age == OPEN || age == CLOSE) { sync(age); }
        if (age + 1 >= DURATION) { sync(DURATION); }
        return true;
    }

    private void strike(float damage, float share) {
        for (LivingEntity target : caught(1)) {
            cast.magicDamage(target, damage + share * Math.min(400, target.getMaxHealth()));
        }
    }

    /** Whatever stands between the halves has no floor or sky any more: it hangs over the seam and is worn away. */
    private void engulf(int age) {
        boolean jolt = age > OPEN + 2 && beat(age - 2) != beat(age - 3);
        if (jolt) { sound(SoundEvents.WARDEN_HEARTBEAT, origin.add(forward.scale(NEAR + LENGTH * .4)).add(0, 3, 0), 4, .5F); }
        for (LivingEntity target : caught(opening(age))) {
            double beside = target.position().subtract(origin).dot(right);
            Vec3 inward = right.scale(-Mth.clamp(beside * .05, -.18, .18));
            cast.move(target, new Vec3(inward.x, Mth.clamp(origin.y + 3 - target.getY(), -1, 1) * .12, inward.z));
            target.resetFallDistance();
            if (jolt) { cast.magicDamage(target, VOID_DAMAGE); }
        }
    }

    private Iterable<LivingEntity> caught(double opening) {
        Vec3 tip = origin.add(forward.scale(NEAR)), end = origin.add(forward.scale(NEAR + LENGTH));
        AABB box = new AABB(tip, end).inflate(HALF_WIDTH + 2, 0, HALF_WIDTH + 2).expandTowards(0, REACH_UP, 0)
                .expandTowards(0, -REACH_DOWN, 0);
        return level.getEntitiesOfClass(LivingEntity.class, box, target -> {
            if (!cast.enemy(target)) { return false; }
            Vec3 offset = target.position().subtract(origin);
            return touches(offset.dot(forward), offset.dot(right), target.getBbWidth() / 2, opening);
        });
    }

    /** The caster hears the theme instead, which already carries these hits. */
    private void sound(SoundEvent sound, Vec3 at, float volume, float pitch) {
        level.playSound(cast.player, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    private void sync(int age) { ArcaneVisuals.realityRift(cast, origin, yaw, age); }

    /** Every check the ordinary slots make, for a technique that has no slot. */
    public static boolean ready(ServerPlayer player) {
        if (!player.onGround() || player.isPassenger() || player.isInWater()) {
            ArcaneNetwork.tell(player, "message.arcane_grimoires.rift.ground");
            return false;
        }
        return true;
    }
}
