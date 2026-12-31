package com.arcanegrimoires.magic;

import com.arcanegrimoires.coliseum.ColossusPartEntity;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * La Cosecha: a root takes each enemy to the foot of the Sacred Tree and its ripe fruits fall on them, one after the other.
 * Everything is decided at the beginning, so the clients draw the same roots and the same falls on their own.
 */
public final class EdenHarvest {
    /** Ticks since it begins: the claws close, the roots pull, everyone is there, and the first fruit falls. */
    public static final int GRIP = 7, PULL = 10, GATHERED = 30, FIRST = 40, EVERY = 4;
    /** Ticks that a fruit takes to fall, that the enemies are held after the last one, and that the scene goes on while the tree dries. */
    public static final int FALL = 13, LET = 6, FAREWELL = 50;
    private static final int MOST = 24, STEPS = 72;
    private static final double FOOT = 12.5, BLAST = 5;
    private static final float DAMAGE = 5, CURE = 4;

    /** @param from where the root found it @param slot where it ends up, at the foot of the tree */
    public record Grip(int entity, Vec3 from, Vec3 slot) {}
    /** @param start age of the garden when it began @param drops where each fruit falls */
    public record Plan(int start, List<Grip> grips, List<Vec3> drops) {
        public int impact(int fruit) { return start + FIRST + fruit * EVERY; }
        /** The age in which the tree begins to wither. */
        public int over() { return impact(drops.size() - 1) + LET; }
        /** Whether there is somebody to see it happen to: otherwise the caster keeps the view. */
        public boolean scene() { return !grips.isEmpty(); }
    }

    /** From 0, where it was, to 1, at the foot of the tree. */
    public static double pulled(double ticks) {
        double t = Mth.clamp((ticks - PULL) / (GATHERED - PULL), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** On the way to the tree, around it: from 0, where the enemy was, to 1. The height is a straight line. */
    public static Vec3 along(Vec3 center, Vec3 from, Vec3 slot, double way) {
        Vec3 a = from.subtract(center), b = slot.subtract(center);
        double first = Math.atan2(a.z, a.x), turn = Math.toRadians(Mth.wrapDegrees(Math.toDegrees(Math.atan2(b.z, b.x) - first)));
        double angle = first + turn * way, far = Mth.lerp(way, a.horizontalDistance(), b.horizontalDistance());
        return center.add(Math.cos(angle) * far, Mth.lerp(way, a.y, b.y), Math.sin(angle) * far);
    }

    private record Drag(LivingEntity enemy, List<Vec3> path) {}

    private final Cast cast;
    private final Vec3 center;
    final Plan plan;
    private final List<Drag> drags = new ArrayList<>();

    EdenHarvest(Cast cast, Vec3 center, double reach, int start, int fruits) {
        this.cast = cast;
        this.center = center;
        var enemies = new ArrayList<>(cast.level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(center, center).inflate(reach),
                enemy -> !(enemy instanceof ArmorStand) && cast.enemy(enemy) && !cast.player.isAlliedTo(enemy) && enemy.position().distanceToSqr(center) <= reach * reach));
        enemies.sort(Comparator.comparingDouble(enemy -> enemy.distanceToSqr(center)));
        var all = Weight.once(enemies);
        var free = all.stream().filter(enemy -> !Weight.rooted(enemy) && !Weight.carried(enemy) && !BubblePrison.active(enemy)).limit(MOST).toList();
        // All of them to the same side of the trunk: the one from where most of them come.
        Vec3 side = Vec3.ZERO;
        for (var enemy : free) side = side.add(enemy.position().subtract(center).multiply(1, 0, 1).normalize());
        if (side.lengthSqr() < .05) side = cast.player.position().subtract(center).multiply(1, 0, 1);
        if (side.lengthSqr() < .05) side = cast.forward.scale(-1);
        double middle = Math.atan2(side.z, side.x);
        var order = new ArrayList<>(free);
        order.sort(Comparator.comparingDouble(enemy -> Mth.wrapDegrees(Math.toDegrees(Math.atan2(enemy.getZ() - center.z, enemy.getX() - center.x) - middle))));
        double wide = 1.6;
        for (var enemy : free) wide = Math.max(wide, enemy.getBbWidth() + .7);
        int row = Math.max(1, Math.min(order.size(), (int) (FOOT * 1.3 / wide) + 1));
        var grips = new ArrayList<Grip>();
        var aims = new ArrayList<Vec3>();
        for (int i = 0; i < order.size(); i++) {
            var enemy = order.get(i);
            int line = i / row, inLine = Math.min(row, order.size() - line * row);
            double far = FOOT + line * wide, angle = middle + (i % row - (inLine - 1) / 2.0) * wide / far;
            var path = path(enemy, EdenGarden.soil(cast, center.add(Math.cos(angle) * far, 0, Math.sin(angle) * far)));
            enemy.stopRiding();
            enemy.ejectPassengers();
            drags.add(new Drag(enemy, path));
            grips.add(new Grip(enemy.getId(), enemy.position(), path.getLast()));
            aims.add(path.getLast());
        }
        // Whoever cannot be moved gets its fruits where it stands.
        for (var enemy : all) if (aims.size() < MOST && !free.contains(enemy)) {
            aims.add(enemy.position());
            grips.add(new Grip(enemy.getId(), enemy.position(), enemy.position()));
        }
        var drops = new ArrayList<Vec3>();
        for (int i = 0; i < fruits; i++) {
            double angle = middle + (i - (fruits - 1) / 2.0) * .42;
            // From one end of the line to the other, so that they are spread among everyone.
            drops.add(aims.isEmpty() ? cast.ground(center.add(Math.cos(angle) * FOOT, 0, Math.sin(angle) * FOOT))
                    : aims.get(fruits == 1 ? aims.size() / 2 : Math.round(i * (aims.size() - 1) / (float) (fruits - 1))));
        }
        plan = new Plan(start, List.copyOf(grips), List.copyOf(drops));
        for (var drag : drags) MagicRuntime.pin(cast.player, drag.enemy(), plan.over() - start);
        cast.sound(SoundEvents.WARDEN_DIG, center, 1.8F, .8F);
        cast.sound(SoundEvents.EVOKER_PREPARE_ATTACK, cast.player.position(), 1, .8F);
    }

    /** Along the ground, over whatever is in the way. Where there is no way, it stays on this side. */
    private List<Vec3> path(LivingEntity enemy, Vec3 slot) {
        var path = new ArrayList<Vec3>(STEPS + 1);
        Vec3 from = enemy.position(), at = from;
        path.add(at);
        // The root holds them over the caves and the wells.
        double lowest = Math.min(from.y, slot.y) - 3;
        for (int i = 1; i <= STEPS; i++) {
            Vec3 to = along(center, from, slot, i / (double) STEPS);
            Vec3 next = null;
            for (double rise = 0; rise <= 7 && next == null; rise += .5) {
                Vec3 up = new Vec3(to.x, at.y + rise, to.z);
                if (fits(enemy, up)) next = up;
            }
            if (next == null) break;
            for (int down = 0; down < 40; down++) {
                Vec3 lower = next.add(0, -.25, 0);
                if (lower.y < lowest || !fits(enemy, lower)) break;
                next = lower;
            }
            at = next;
            path.add(at);
        }
        return path;
    }

    private boolean fits(LivingEntity enemy, Vec3 at) {
        return cast.canPlace(enemy, at) && !EdenTrunkCollision.blocked(cast.level, enemy.getBoundingBox().move(at.subtract(enemy.position())));
    }

    void tick(int age) {
        int now = age - plan.start();
        double pulled = pulled(now);
        for (var drag : drags) {
            var enemy = drag.enemy();
            if (!enemy.isAlive() || enemy.level() != cast.level || Weight.carried(enemy)) continue;
            double at = pulled * (drag.path().size() - 1);
            int k = Math.min((int) at, Math.max(0, drag.path().size() - 2));
            put(enemy, drag.path().size() == 1 ? drag.path().getFirst() : drag.path().get(k).lerp(drag.path().get(k + 1), at - k));
            if (now > PULL && now < GATHERED && now % 3 == 0) dust(enemy.position());
        }
        if (now > PULL && now < GATHERED && now % 4 == 0) cast.sound(SoundEvents.ROOTED_DIRT_BREAK, plan.drops().getFirst(), 1.6F, .6F + now * .01F);
        if (now == FIRST - FALL - 2) cast.sound(SoundEvents.CAVE_VINES_BREAK, plan.drops().getFirst().add(0, 12, 0), 2, .7F);
        for (int i = 0; i < plan.drops().size(); i++) if (age == plan.impact(i)) burst(i);
    }

    private void burst(int fruit) {
        Vec3 at = plan.drops().get(fruit);
        boolean last = fruit == plan.drops().size() - 1;
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), at, 1.3F, 1.25F + fruit * .05F);
        cast.sound(SoundEvents.AMETHYST_CLUSTER_BREAK, at, 1.5F, .7F + fruit * .08F);
        cast.level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 1, at.z, 3, 1.6, .7, 1.6, 0);
        cast.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.HONEYCOMB_BLOCK.defaultBlockState()), at.x, at.y + .8, at.z, 60, 1.2, .6, 1.2, .3);
        boolean fed = false;
        var enemies = cast.enemies(at, BLAST);
        // They come faster than the time in which nobody can be hurt again. The colossus counts it for all its parts together.
        for (var enemy : enemies) (enemy instanceof ColossusPartEntity part && part.owner() != null ? part.owner() : enemy).invulnerableTime = 0;
        for (var enemy : enemies) {
            if (cast.player.isAlliedTo(enemy)) continue;
            fed = true;
            cast.blastDamage(enemy, DAMAGE);
            if (last && !Weight.rooted(enemy)) {
                Vec3 away = enemy.position().subtract(center).multiply(1, 0, 1).normalize();
                cast.push(enemy, away.scale(.55).add(0, .3, 0));
            }
        }
        // What nobody is left to receive heals the friends of the garden.
        if (!fed) cast.allies(center, EdenGarden.RADIUS).forEach(ally -> ally.heal((CURE) * cast.bondPower));
    }

    private void dust(Vec3 at) {
        var ground = cast.level.getBlockState(net.minecraft.core.BlockPos.containing(at.add(0, -.3, 0)));
        if (!ground.isAir()) cast.level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + .1, at.z, 5, .4, .1, .4, .1);
    }

    static void put(LivingEntity entity, Vec3 at) {
        if (entity instanceof ServerPlayer player) player.connection.teleport(at.x, at.y, at.z, player.getYRot(), player.getXRot());
        else entity.setPos(at.x, at.y, at.z);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.resetFallDistance();
    }
}
