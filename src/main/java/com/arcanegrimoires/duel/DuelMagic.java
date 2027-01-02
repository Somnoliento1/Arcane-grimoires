package com.arcanegrimoires.duel;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.duel.DuelCue.Shape;
import com.arcanegrimoires.magic.MagicRuntime;
import com.arcanegrimoires.magic.SpellEffects;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** The strokes that guardians and their relics share. Every one of them is announced on the ground before it lands. */
public final class DuelMagic {
    /** Blocks that a wave covers each tick. A jump clears it. */
    static final double WAVE_SPEED = .55;
    private static final double WAVE_HEIGHT = .55, WAVE_DEPTH = 1.1;
    /** How close one of her moons has to pass. */
    public static final double MOON = 1.05;
    private static final double HAND_WIDTH = .55, HAND_HEIGHT = 1.0;
    private static final int ZONE_BEAT = 10;
    /** Whoever stands on the dividing line is spared. */
    private static final double EDGE = .25;
    static final String STEEL = "phantom_steel";

    final LivingEntity caster;
    final ServerLevel level;
    /** Null when it is the magic of the Herald or that of Phantom Steel. */
    final Guardian style;
    /** Phantom Steel has no guardian: its keeper is Saber, and from her come its wind and its weight. */
    private final boolean steel;
    private final Predicate<LivingEntity> foe;
    /** What all its damage is multiplied by. */
    float power = 1;
    private int breath;

    DuelMagic(LivingEntity caster, Guardian style, Predicate<LivingEntity> foe) { this(caster, style, false, foe); }

    private DuelMagic(LivingEntity caster, Guardian style, boolean steel, Predicate<LivingEntity> foe) {
        this.steel = steel;
        this.caster = caster;
        this.level = (ServerLevel) caster.level();
        this.style = style;
        this.foe = foe;
    }

    /** The magic of any of the twelve grimoires. */
    static DuelMagic of(LivingEntity caster, String book, Predicate<LivingEntity> foe) { return new DuelMagic(caster, Guardian.of(Grimoires.get(book)), book.equals(STEEL), foe); }

    // ---------- strokes ----------

    void circle(Vec3 at, double radius, int delay, float damage) { circle(at, radius, delay, damage, hit -> {}); }

    void circle(Vec3 at, double radius, int delay, float damage, Consumer<LivingEntity> also) {
        Vec3 spot = ground(at);
        cue(Shape.CIRCLE, spot, spot, radius, 0, delay, 16);
        after(delay, () -> {
            boom(spot, radius);
            for (LivingEntity hit : around(spot, radius)) { if (strike(hit, damage, spot)) { also.accept(hit); } }
        });
    }

    /** Safe next to the middle and beyond the edge. */
    void donut(Vec3 at, double inner, double outer, int delay, float damage) {
        Vec3 spot = ground(at);
        cue(Shape.DONUT, spot, spot, outer, inner, delay, 18);
        after(delay, () -> {
            boom(spot, outer);
            for (LivingEntity hit : around(spot, outer)) { if (flat(hit.position(), spot) > inner) { strike(hit, damage, spot); } }
        });
    }

    /** Stops at the first wall. */
    void line(Vec3 from, Vec3 to, double halfWidth, int delay, float damage) { line(from, to, halfWidth, 0, delay, 14, damage); }

    /** A row of swords that hang over the floor and fall all at once. */
    void blades(Vec3 from, Vec3 to, double halfWidth, int delay, float damage) { line(from, to, halfWidth, 1, delay, 24, damage); }

    private void line(Vec3 from, Vec3 to, double halfWidth, double look, int delay, int life, float damage) {
        Vec3 start = ground(from), way = to.subtract(from).multiply(1, 0, 1);
        var wall = level.clip(new ClipContext(start.add(0, 1.1, 0), start.add(way).add(0, 1.1, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        double length = Math.min(way.length(), flat(wall.getLocation(), start) + .4);
        if (length < .5) { return; }
        Vec3 axis = way.normalize(), end = start.add(axis.scale(length));
        cue(Shape.LINE, start, end, halfWidth, look, delay, life);
        after(delay, () -> {
            boom(start.lerp(end, .5), 4);
            var box = new AABB(start, end).inflate(halfWidth + 1, 3.5, halfWidth + 1);
            for (LivingEntity hit : level.getEntitiesOfClass(LivingEntity.class, box, foe)) {
                Vec3 offset = hit.position().subtract(start).multiply(1, 0, 1);
                double along = offset.dot(axis), across = offset.subtract(axis.scale(along)).length();
                double margin = hit.getBbWidth() * .5;
                if (along > -margin && along < length + margin && across <= halfWidth + margin) { strike(hit, damage, hit.position().subtract(axis)); }
            }
        });
    }

    /** A line that opens again, wider, over its own scar. */
    void wound(Vec3 from, Vec3 to, double halfWidth, int delay, float damage) {
        line(from, to, halfWidth, delay, damage);
        after(delay + 6, () -> line(from, to, halfWidth * 2.1, 20, damage));
    }

    /** Everything on one side of a middle, as far as a radius. {@code way} looks towards the side that is lost. */
    void half(Vec3 at, Vec3 way, double radius, int delay, float damage) {
        Vec3 spot = ground(at);
        cue(Shape.HALF, spot, way, radius, 0, delay, 22);
        after(delay, () -> {
            boom(spot, radius);
            for (LivingEntity hit : around(spot, radius)) {
                if (hit.position().subtract(spot).dot(way) > EDGE) { strike(hit, damage, hit.position().subtract(way)); }
            }
        });
    }

    /** A slice of a dial. {@code half} is half of its angle. */
    void wedge(Vec3 at, double angle, double half, double radius, int delay, float damage) {
        Vec3 spot = ground(at), way = new Vec3(Math.cos(angle), 0, Math.sin(angle));
        cue(Shape.WEDGE, spot, way, radius, half, delay, 12);
        after(delay, () -> {
            sound(landing(), spot.add(way.scale(radius * .5)), 1.3F, 1.2F);
            for (LivingEntity hit : around(spot, radius)) {
                Vec3 off = hit.position().subtract(spot).multiply(1, 0, 1);
                if (off.length() < .3 || off.normalize().dot(way) > Math.cos(half)) { strike(hit, damage, spot); }
            }
        });
    }

    /** Where a rock that hides from a star stands. */
    public static Vec3 shelter(Vec3 middle, double first, double away, int count, int which) {
        double angle = first + Math.TAU * which / count;
        return middle.add(Math.cos(angle) * away, 0, Math.sin(angle) * away);
    }

    /** Whether a rock stands between the middle and a point, no wider than its shadow. */
    public static boolean sheltered(Vec3 middle, double first, double away, int count, double half, Vec3 at) {
        double x = at.x - middle.x, z = at.z - middle.z;
        for (int i = 0; i < count; i++) {
            double angle = first + Math.TAU * i / count, along = x * Math.cos(angle) + z * Math.sin(angle), across = Math.abs(z * Math.cos(angle) - x * Math.sin(angle));
            if (along > away && across <= half) { return true; }
        }
        return false;
    }

    /** A star that bursts over everything except what is behind the rocks around it. */
    void nova(Vec3 at, double radius, double first, double away, int count, double half, int delay, float damage) {
        Vec3 spot = ground(at);
        cue(Shape.NOVA, spot, new Vec3(first, away, count), radius, half, delay, 26);
        after(delay, () -> {
            boom(spot, radius);
            sound(SoundEvents.GENERIC_EXPLODE.value(), spot, 3, .6F);
            for (LivingEntity hit : around(spot, radius)) { if (!sheltered(spot, first, away, count, half, hit.position())) { strike(hit, damage, spot); } }
        });
    }

    /** How far from the middle the moons of an orbit are, from 0 to 1 of its life. */
    public static double orbit(double inner, double reach, double part) { return inner + (reach - inner) * part; }

    /** Moons that turn around a point, further and further away. */
    void orbits(Vec3 at, double inner, double reach, int count, double first, double turn, int delay, int life, float damage) {
        Vec3 spot = ground(at);
        cue(Shape.ORBIT, spot, new Vec3(first, turn, count), reach, inner, delay, life);
        run(delay + life, age -> {
            if (age < delay) { return true; }
            double away = orbit(inner, reach, (age - delay) / (double) life);
            for (LivingEntity hit : around(spot, reach + 1)) {
                if (hit.getY() > spot.y + 2) { continue; }
                for (int moon = 0; moon < count; moon++) {
                    double angle = first + turn * (age - delay) + Math.TAU * moon / count;
                    if (flat(hit.position(), spot.add(Math.cos(angle) * away, 0, Math.sin(angle) * away)) < MOON + hit.getBbWidth() * .4) { strike(hit, damage, spot); break; }
                }
            }
            return true;
        });
    }

    /** A door that stays open for a while and lets one bolt through. */
    void gate(Vec3 at, Vec3 towards, int delay, double speed, float damage, LivingEntity target) {
        Vec3 way = towards.subtract(at).normalize();
        cue(Shape.GATE, at, way, 1.5, 0, 0, delay + 12);
        after(delay, () -> {
            bolt(at, way, speed, .015, 60, .7F, damage, 0, target);
            sound(voice(), at, 1.2F, 1.3F);
        });
    }

    /** A ring that runs along the ground; whoever jumps or stands higher lets it pass. */
    void wave(Vec3 at, double reach, int delay, float damage) {
        Vec3 spot = ground(at);
        int life = (int) Math.ceil(reach / WAVE_SPEED);
        cue(Shape.WAVE, spot, spot, reach, 0, delay, life);
        Set<Integer> struck = new HashSet<>();
        run(delay + life, age -> {
            if (age < delay) { return true; }
            if (age == delay) { boom(spot, 3); }
            double front = (age - delay + 1) * WAVE_SPEED;
            for (LivingEntity hit : around(spot, front + 1)) {
                double height = hit.getY() - spot.y;
                if (Math.abs(flat(hit.position(), spot) - front) < .75 && height < WAVE_HEIGHT && height > -WAVE_DEPTH && struck.add(hit.getId())) { strike(hit, damage, spot); }
            }
            return true;
        });
    }

    /** Ground that keeps hurting. */
    void zone(Vec3 at, double radius, int delay, int life, float damage) {
        Vec3 spot = ground(at);
        cue(Shape.ZONE, spot, spot, radius, 0, delay, life);
        run(delay + life, age -> {
            if (age >= delay && (age - delay) % ZONE_BEAT == 0) {
                for (LivingEntity hit : around(spot, radius)) { if (hit.getY() < spot.y + 1.2) { strike(hit, damage, spot); } }
            }
            return true;
        });
    }

    /** Clock hands that turn over the floor around a fixed point. */
    void hands(Vec3 at, double length, int count, double first, double turn, int delay, int life, float damage) {
        Vec3 spot = ground(at);
        cue(Shape.HANDS, spot, new Vec3(first, turn, count), length, 0, delay, life);
        run(delay + life, age -> {
            if (age < delay) { return true; }
            for (LivingEntity hit : around(spot, length)) {
                if (hit.getY() > spot.y + HAND_HEIGHT) { continue; }
                Vec3 offset = hit.position().subtract(spot);
                for (int hand = 0; hand < count; hand++) {
                    double angle = first + turn * (age - delay) + Math.TAU * hand / count;
                    double along = offset.x * Math.cos(angle) + offset.z * Math.sin(angle);
                    double across = Math.abs(offset.z * Math.cos(angle) - offset.x * Math.sin(angle));
                    if (along > .4 && across < HAND_WIDTH + hit.getBbWidth() * .5) { strike(hit, damage, spot); break; }
                }
            }
            return true;
        });
    }

    /** A blow with the weapon itself, in front of the caster. */
    void sweep(Vec3 aim, double reach, float damage) {
        Vec3 origin = caster.position();
        cue(Shape.SWEEP, origin.add(0, 1.1, 0), aim, reach, 0, 0, 8);
        sound(SoundEvents.PLAYER_ATTACK_SWEEP, origin, 1.2F, .8F);
        for (LivingEntity hit : around(origin, reach + .4)) {
            Vec3 way = hit.position().subtract(origin).multiply(1, 0, 1);
            if ((way.lengthSqr() < 1 || way.normalize().dot(aim) > .3) && caster.hasLineOfSight(hit)) { strike(hit, damage, origin); }
        }
    }

    /** Drags foes to a point, stronger the closer they are. */
    void pull(Vec3 at, double radius, int life, double force) {
        Vec3 spot = ground(at);
        cue(Shape.PULL, spot, spot, radius, 0, 0, life);
        run(life, age -> {
            for (LivingEntity hit : around(spot, radius)) {
                Vec3 way = spot.subtract(hit.position()).multiply(1, 0, 1);
                double distance = way.length();
                if (distance < .6) { continue; }
                hit.setDeltaMovement(hit.getDeltaMovement().add(way.scale(force * (1.3 - distance / radius * .6) / distance)));
                hit.hurtMarked = true;
            }
            return true;
        });
    }

    void bolt(Vec3 from, Vec3 way, double speed, double turn, int life, float size, float damage, float blast, LivingEntity target) {
        level.addFreshEntity(new DuelBoltEntity(this, from, way.normalize().scale(speed), turn, life, size, damage, blast, target));
    }

    /** An open hand of bolts around an aim. */
    void fan(Vec3 from, Vec3 aim, int count, double spread, double speed, double turn, float damage, LivingEntity target) {
        for (int i = 0; i < count; i++) {
            bolt(from, aim.yRot((float) ((i - (count - 1) * .5) * spread)), speed, turn, 70, .45F, damage, 0, target);
        }
        sound(voice(), from, 1.2F, 1.2F);
    }

    void shatter(Vec3 at, double radius) {
        cue(Shape.SHATTER, at, at, radius, 0, 0, 16);
        sound(SoundEvents.GLASS_BREAK, at, 1.4F, .7F);
    }

    /** Which colours the client paints it with. */
    int ink() { return steel ? DuelCue.STEEL : style == null ? DuelCue.RUPTURE : style.ordinal(); }

    void cue(Shape shape, Vec3 at, Vec3 end, double radius, double inner, int delay, int life) {
        if (caster instanceof ScribeEntity) { life += switch (shape) { case CIRCLE, LINE, DONUT, HALF, WEDGE -> DuelCue.LINGER; default -> 0; }; }
        new DuelCue(shape, caster.getId(), ink(), at, end, (float) radius, (float) inner, delay, life).send(level);
    }

    // ---------- blows ----------

    boolean isFoe(LivingEntity living) { return foe.test(living); }

    boolean strike(LivingEntity victim, float damage, Vec3 from) {
        if (!foe.test(victim)) { return false; }
        var source = caster instanceof Player ? level.damageSources().indirectMagic(caster, caster) : level.damageSources().mobAttack(caster);
        if (!victim.hurt(source, damage * power)) { return false; }
        touch(victim, from);
        if (caster instanceof ScribeEntity scribe) { scribe.gloat(); }
        return true;
    }

    /** What the magic of each grimoire leaves on its victim. */
    private void touch(LivingEntity victim, Vec3 from) {
        Vec3 away = victim.position().subtract(from).multiply(1, 0, 1).normalize();
        if (steel) { shove(victim, away.scale(.8).add(0, .2, 0)); return; }
        if (style == null) { shove(victim, away.scale(.35).add(0, .15, 0)); return; }
        switch (style) {
            case IGNAR -> victim.igniteForSeconds(3);
            case CEFIRA -> shove(victim, away.scale(.75).add(0, .32, 0));
            case TECTUS -> slow(victim, 30, 1);
            case NEREA -> { shove(victim, away.scale(.6).add(0, .12, 0)); slow(victim, 30, 0); }
            case VOLKAR -> effect(victim, MobEffects.WEAKNESS, 50, 0);
            case SYLVARA -> effect(victim, MobEffects.POISON, 60, 0);
            case HIELA -> {
                slow(victim, 40, 1);
                if (victim.canFreeze()) { victim.setTicksFrozen(Math.min(victim.getTicksRequiredToFreeze() + 40, victim.getTicksFrozen() + 90)); }
            }
            // The wolf keeps it for its last phase: nobody could see such a long fight otherwise.
            case UMBRA -> { if (!(caster instanceof BeastEntity beast) || beast.phase() == beast.beast.tier.phases) { effect(victim, MobEffects.DARKNESS, 60, 0); } }
            case ASTRAEL -> effect(victim, MobEffects.LEVITATION, 10, 1);
            case EON -> { slow(victim, 30, 0); effect(victim, MobEffects.DIG_SLOWDOWN, 60, 1); }
            case MAGNA -> { shove(victim, new Vec3(0, -.9, 0)); slow(victim, 30, 1); }
        }
    }

    void shove(LivingEntity victim, Vec3 push) {
        double hold = 1 - victim.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE) * .7;
        victim.setDeltaMovement(victim.getDeltaMovement().add(push.scale(hold)));
        victim.hurtMarked = true;
    }

    private void slow(LivingEntity victim, int ticks, int power) { effect(victim, MobEffects.MOVEMENT_SLOWDOWN, ticks, power); }

    void effect(LivingEntity victim, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> type, int ticks, int power) {
        victim.addEffect(new MobEffectInstance(type, ticks, power), caster);
    }

    // ---------- space and time ----------

    boolean valid() {
        return caster.isAlive() && !caster.isRemoved() && caster.level() == level && SpellEffects.canAttack(caster)
                && !(caster instanceof Duelist duelist && duelist.act() == Act.DEFEAT);
    }

    void run(int ticks, IntPredicate step) {
        int now = breath;
        MagicRuntime.scheduleWorld(level, ticks, age -> now == breath && valid() && step.test(age), () -> {});
    }

    /** Forgets every stroke that was on its way. */
    void hush() { breath++; }

    void after(int delay, Runnable blow) {
        run(delay + 1, age -> {
            if (age < delay) { return true; }
            blow.run();
            return false;
        });
    }

    List<LivingEntity> around(Vec3 spot, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(spot, spot).inflate(radius + 1, 4, radius + 1),
                living -> foe.test(living) && flat(living.position(), spot) <= radius + living.getBbWidth() * .4);
    }

    static double flat(Vec3 a, Vec3 b) { return Math.hypot(a.x - b.x, a.z - b.z); }

    /** The floor at or below a point, or a step above it on a slope. */
    Vec3 ground(Vec3 at) {
        for (double rise : new double[]{1.2, 2.4, 4}) {
            Vec3 top = at.add(0, rise, 0);
            if (!level.getBlockState(BlockPos.containing(top)).getCollisionShape(level, BlockPos.containing(top)).isEmpty()) { continue; }
            var floor = level.clip(new ClipContext(top, at.add(0, -10, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
            return floor.getType() == HitResult.Type.MISS ? at : floor.getLocation();
        }
        return at;
    }

    /** Where this body fits, on its feet, at or near a point; null when it does not. */
    Vec3 standing(Entity body, Vec3 at) {
        for (int rise : new int[]{0, 1, -1, 2, -2, 3, -3}) {
            Vec3 floor = ground(at.add(0, rise, 0)).add(0, .01, 0);
            var pos = BlockPos.containing(floor);
            if (Math.abs(floor.y - at.y) > 5 || !level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                    || !level.getFluidState(pos).isEmpty() && body instanceof GuardianEntity guardian && guardian.kind() != Guardian.NEREA) { continue; }
            if (level.noCollision(body, body.getBoundingBox().move(floor.subtract(body.position())))
                    && !level.noCollision(body, body.getBoundingBox().move(floor.subtract(body.position())).move(0, -.6, 0))) { return floor; }
        }
        return null;
    }

    /** Appears somewhere else, if there is room. */
    boolean blink(Entity body, Vec3 at) {
        Vec3 spot = standing(body, at);
        if (spot == null) { return false; }
        cue(Shape.BLINK, body.position(), spot, 1, 0, 0, 14);
        body.teleportTo(spot.x, spot.y, spot.z);
        body.resetFallDistance();
        sound(blinkSound(), spot, 1.2F, .9F);
        return true;
    }

    // ---------- sound ----------

    void sound(SoundEvent sound, Vec3 at, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, caster instanceof Player ? SoundSource.PLAYERS : SoundSource.HOSTILE, volume, pitch * (.94F + level.random.nextFloat() * .12F));
    }

    private void boom(Vec3 at, double radius) { sound(landing(), at, (float) Math.min(2, .9 + radius * .12), (float) Math.max(.6, 1.15 - radius * .05)); }

    SoundEvent landing() {
        if (steel) { return SoundEvents.TRIDENT_HIT_GROUND; }
        if (style == null) { return SoundEvents.WARDEN_ATTACK_IMPACT; }
        return switch (style) {
            case IGNAR -> SoundEvents.FIRECHARGE_USE;
            case CEFIRA -> SoundEvents.WIND_CHARGE_BURST.value();
            case TECTUS -> SoundEvents.MACE_SMASH_GROUND_HEAVY;
            case NEREA -> SoundEvents.PLAYER_SPLASH_HIGH_SPEED;
            case VOLKAR -> SoundEvents.TRIDENT_THUNDER.value();
            case SYLVARA -> SoundEvents.AZALEA_LEAVES_BREAK;
            case HIELA -> SoundEvents.PLAYER_HURT_FREEZE;
            case UMBRA -> SoundEvents.SCULK_CATALYST_BLOOM;
            case ASTRAEL -> SoundEvents.ENDER_EYE_DEATH;
            case EON -> SoundEvents.BELL_BLOCK;
            case MAGNA -> SoundEvents.MACE_SMASH_AIR;
        };
    }

    /** The sound of its magic leaving the hand. */
    SoundEvent voice() {
        if (steel) { return SoundEvents.BREEZE_SHOOT; }
        if (style == null) { return SoundEvents.ILLUSIONER_CAST_SPELL; }
        return switch (style) {
            case IGNAR -> SoundEvents.BLAZE_SHOOT;
            case CEFIRA -> SoundEvents.BREEZE_SHOOT;
            case TECTUS -> SoundEvents.DEEPSLATE_BREAK;
            case NEREA -> SoundEvents.TRIDENT_RIPTIDE_1.value();
            case VOLKAR -> SoundEvents.TRIDENT_THROW.value();
            case SYLVARA -> SoundEvents.SWEET_BERRY_BUSH_BREAK;
            case HIELA -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case UMBRA -> SoundEvents.SOUL_ESCAPE.value();
            case ASTRAEL -> SoundEvents.ENDER_EYE_LAUNCH;
            case EON -> SoundEvents.NOTE_BLOCK_CHIME.value();
            case MAGNA -> SoundEvents.SHULKER_SHOOT;
        };
    }

    private SoundEvent blinkSound() {
        if (style == null) { return SoundEvents.ENDERMAN_TELEPORT; }
        return switch (style) {
            case CEFIRA -> SoundEvents.BREEZE_JUMP;
            case VOLKAR -> SoundEvents.TRIDENT_RIPTIDE_3.value();
            case UMBRA -> SoundEvents.SOUL_ESCAPE.value();
            default -> SoundEvents.ENDERMAN_TELEPORT;
        };
    }
}
