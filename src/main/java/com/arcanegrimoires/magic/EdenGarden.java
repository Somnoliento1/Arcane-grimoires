package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Jardín del Edén Perdido. The plants hunt whoever enters, every bite and every snare ripens a fruit on the Sacred Tree, and
 * repeating the key gathers the harvest ({@link EdenHarvest}). The server owns the whole timeline.
 */
public final class EdenGarden {
    public static final int SEED_PLANE_END = 22;
    public static final int GROWTH_PLANE_END = 72;
    public static final int RETURN_CAMERA = 82;
    public static final int INVOCATION = 95;
    public static final int COMBAT = 400;
    public static final int WITHER = 10;
    public static final int TREE_WITHER = 46;
    public static final int END_COMBAT = INVOCATION + COMBAT;
    /** Fruits that the tree can hold, and the most that the whole garden can last with the harvest at the very end. */
    public static final int FRUITS = 6;
    public static final int LONGEST = END_COMBAT + EdenHarvest.FIRST + EdenHarvest.EVERY * FRUITS + EdenHarvest.LET + TREE_WITHER;
    /** Ticks that the last leaves take to reach the ground. */
    public static final int LITTER = 20;
    public static final double RADIUS = 54;
    public static final double VISUAL_RANGE = 190;
    /** The harvest can be gathered this many ticks after the invocation, and a fruit needs this long before the next one. */
    private static final int HARVEST_READY = 60, RIPENING = 26;
    /** Fruits that are already ripe when all the nodes of the trial were right. */
    private static final int PERFECT_START = 2;
    /** Plants that go after the same enemy, and ticks between two looks at who has none. */
    private static final int PACK = 2, HUNT = 10;
    private static final double GIANT_RADIUS = 32;
    private static final double MIN_RADIUS = 13;
    private static final double MAX_RADIUS = 50;
    private static final Map<ServerPlayer, EdenGarden> GARDENS = new IdentityHashMap<>();

    private final Cast cast;
    private final Vec3 center;
    private final ThornWoodSpecies.Blend palette;
    private final EdenEscape escape;
    private final List<Reservation> occupied = new ArrayList<>();
    private final List<Planting> plan = new ArrayList<>();
    private final List<CarnivorousPlantEntity> plants = new ArrayList<>();
    private final List<EdenFlora.Site> sites = new ArrayList<>();
    private final List<EdenFlora.Roots> roots = new ArrayList<>();
    private final Map<EdenFlora.Site, Integer> bushReady = new java.util.HashMap<>();
    /** The age in which each fruit began to ripen. */
    private final List<Integer> fruits = new ArrayList<>();
    /** Where everyone was the last time that the plants looked, to come out ahead of whoever runs. */
    private final Map<LivingEntity, Vec3> seen = new IdentityHashMap<>();
    private EdenHarvest harvest;
    private int wither = -1;

    private record Reservation(Vec3 point, double radius) {}
    private record Planting(CarnivorousPlantEntity plant, CarnivorousPlantEntity.Size size, Vec3 point, int tick,
                            CarnivorousPlantEntity parent) {}

    private EdenGarden(Cast cast, Vec3 center) {
        this.cast = cast;
        this.center = center;
        this.palette = ThornWoodSpecies.detectBlend(cast.level, cast.player.position());
        this.escape = new EdenEscape(cast, center);
        double side = Math.atan2(cast.forward.z, cast.forward.x) + Math.PI / 2;
        // Reserve the large guardians and their companion shoots before filling the remaining rings.
        for (int i = 0; i < 2; i++) {
            double flank = side + i * Math.PI;
            Planting giant = planPlant(CarnivorousPlantEntity.Size.GIANT, center, flank, GIANT_RADIUS, GROWTH_PLANE_END + i * 2, null);
            if (giant == null) continue;
            Vec3 expected = center.add(Math.cos(flank) * GIANT_RADIUS, 0, Math.sin(flank) * GIANT_RADIUS);
            Vec3 cluster = center.add(giant.point().subtract(expected));
            planPlant(CarnivorousPlantEntity.Size.SMALL, cluster, flank - .22, 36.5, 77 + i * 2, giant.plant());
            planPlant(CarnivorousPlantEntity.Size.SMALL, cluster, flank + .22, 36.5, 81 + i * 2, giant.plant());
        }
        for (int i = 0; i < 8; i++) {
            planPlant(CarnivorousPlantEntity.Size.MEDIUM, center, side + (i + .5) * Math.TAU / 8,
                    i % 2 == 0 ? 21 : 41, 73 + i, null);
        }
        for (int i = 0; i < 8; i++) {
            planFlora(EdenFlora.Kind.TREE, i % 5, side + .40 + i * Math.TAU / 8, i % 2 == 0 ? 29.7 : 44, 73 + i);
        }
        for (int i = 0; i < 12; i++) {
            planFlora(EdenFlora.Kind.BUSH, i % 4, side + .21 + i * Math.TAU / 12,
                    i % 3 == 0 ? 16.5 : i % 3 == 1 ? 27 : 38, 74 + i / 2);
        }
    }

    public static void cast(Cast cast) {
        Vec3 center = soil(cast, cast.aimGround(27));
        if (!supported(cast, center)) {
            cast.fail("message.arcane_grimoires.garden.ground");
            return;
        }
        cast.focusVisual(center, cast.forward);
        cancel(cast.player);
        var garden = new EdenGarden(cast, center);
        GARDENS.put(cast.player, garden);
        EdenTrunkCollision.open(cast.level, cast.player.getId(), center, cast.visualSequence);
        garden.sync(0);
        cast.sound(SoundEvents.AMETHYST_BLOCK_CHIME, cast.player.position(), .9F, 1.25F);
        MagicRuntime.schedule(cast.player, LONGEST + LITTER + 2, ignored -> garden.tick(), garden::close, false);
    }

    public static boolean invoking(ServerPlayer player) {
        var garden = GARDENS.get(player);
        return garden != null && player.serverLevel() == garden.cast.level && (garden.age() < INVOCATION || garden.watching());
    }

    /** Whether the caster is seeing the harvest from outside. */
    private boolean watching() {
        return harvest != null && harvest.plan.scene() && age() < harvest.plan.over() + EdenHarvest.FAREWELL;
    }

    /** Repeating the key while the garden stands. @return whether the press was for the garden */
    public static boolean press(ServerPlayer player, AbstractGrimoire book, int slot) {
        if (slot != ChannelTrial.SLOT || !"thornwood".equals(book.id)) return false;
        var garden = GARDENS.get(player);
        if (garden == null || garden.wither >= 0) return false;
        int age = garden.age();
        if (garden.harvest != null || age < INVOCATION) return true;
        if (garden.fruits.isEmpty()) ArcaneNetwork.tell(player, "message.arcane_grimoires.garden.barren");
        else if (age < INVOCATION + HARVEST_READY) ArcaneNetwork.tell(player, "message.arcane_grimoires.garden.green");
        else garden.reap(age);
        return true;
    }

    /** A plant of this caster bit somebody. */
    static void bitten(ServerPlayer player) {
        var garden = GARDENS.get(player);
        if (garden != null) garden.ripen(garden.age());
    }

    private void ripen(int age) {
        if (harvest != null || wither >= 0 || fruits.size() >= FRUITS || !fruits.isEmpty() && age - fruits.getLast() < RIPENING) return;
        fruits.add(age);
        int count = fruits.size();
        cast.sound(SoundEvents.AMETHYST_BLOCK_RESONATE, cast.player.position(), .8F, .8F + count * .1F);
        if (count == FRUITS) cast.sound(SoundEvents.PLAYER_LEVELUP, cast.player.position(), .6F, 1.4F);
        ArcaneNetwork.tell(cast.player, count == FRUITS ? "message.arcane_grimoires.garden.full" : "message.arcane_grimoires.garden.fruit", count, FRUITS);
        sync(age);
    }

    private void reap(int age) {
        roots.clear();
        harvest = new EdenHarvest(cast, center, cast.radius(RADIUS), age, fruits.size());
        plants.forEach(CarnivorousPlantEntity::retire);
        sync(age);
    }

    private void dry(int age) {
        wither = age;
        // Whoever is up there with the garden comes down with the leaves.
        for (var ally : cast.allies(center.add(0, EdenTree.HEIGHT / 2.0, 0), EdenTree.HEIGHT)) {
            if (EdenTrunkCollision.carries(ally)) ally.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 300, 0, true, false, true), cast.player);
        }
        EdenTrunkCollision.close(cast.level, cast.player.getId(), cast.visualSequence);
        plants.forEach(CarnivorousPlantEntity::retire);
        cast.sound(SoundEvents.AZALEA_LEAVES_BREAK, center.add(0, 6, 0), 2.4F, .6F);
        cast.sound(SoundEvents.BEACON_DEACTIVATE, center, 1.6F, .7F);
        sync(age);
    }

    public static void cancel(ServerPlayer player) {
        var garden = GARDENS.get(player);
        if (garden != null) garden.close();
    }

    private int age() {
        return (int) (cast.level.getGameTime() - cast.visualSequence);
    }

    private void sync(int age) {
        ArcaneVisuals.eden(cast, center, age, palette, sites, roots, new EdenFlora.Bounty((float) cast.radius(RADIUS), List.copyOf(fruits),
                harvest == null ? null : harvest.plan, wither));
    }

    private boolean tick() {
        if (GARDENS.get(cast.player) != this) return false;
        int age = age();
        if (wither >= 0 && age >= wither + TREE_WITHER + LITTER) return false;
        if (harvest == null && wither < 0 && age >= 24) escape.tick(age);
        if (age == 11) cast.sound(SoundEvents.AZALEA_PLACE, center, 1.15F, .81F);
        if (age == 29 || age == 43) cast.sound(SoundEvents.WOOD_STEP, center, 1.17F, age == 29 ? .66F : .54F);
        if (age >= GROWTH_PLANE_END && age < INVOCATION) {
            for (Planting planting : plan) if (planting.tick() == age) spawn(planting);
        }
        if (age == INVOCATION && cast.channelResult() == ChannelTrial.Result.PERFECT) {
            // They have been ripening since the tree grew.
            for (int i = 0; i < PERFECT_START; i++) fruits.add(age - RIPENING);
        }
        if (harvest != null) {
            if (wither < 0) harvest.tick(age);
            if (wither < 0 && age >= harvest.plan.over()) dry(age);
            else if (age % 20 == 0) sync(age);
            return true;
        }
        if (wither >= 0) return true;
        if (age >= END_COMBAT) {
            if (fruits.isEmpty()) dry(age);
            else reap(age);
            return true;
        }
        roots.removeIf(root -> age >= root.start() + EdenFlora.ROOT_DURATION);
        stopThorns();
        boolean triggered = age >= INVOCATION && tendFlora(age);
        if (age >= INVOCATION && age % HUNT == 0) hunt();
        if (age >= INVOCATION && (age - INVOCATION) % 20 == 0) {
            cast.allies(center, RADIUS).forEach(ally -> ally.heal((4) * cast.bondPower));
        }
        if (triggered || age % 20 == 0 || age == INVOCATION) sync(age);
        return true;
    }

    /** Arrows and thrown things stop at the tree, like anyone else. */
    private void stopThorns() {
        double half = EdenTree.HALF + 4;
        var around = new AABB(center.add(-half, -1, -half), center.add(half, EdenTree.HEIGHT + 4, half));
        for (var shot : cast.level.getEntitiesOfClass(Projectile.class, around, shot -> shot instanceof AbstractArrow || shot instanceof ThrowableProjectile)) {
            Vec3 speed = shot.getDeltaMovement();
            if (speed.lengthSqr() < .04) continue;
            Vec3 hit = EdenTrunkCollision.hit(cast.level, shot.position(), shot.position().add(speed));
            if (hit == null) continue;
            shot.setPos(hit);
            shot.setDeltaMovement(speed.scale(-.08));
            shot.hurtMarked = true;
            cast.sound(SoundEvents.ARROW_HIT, hit, .7F, 1.1F);
        }
    }

    /** Whoever has few plants around gets one of the idle ones, which digs its way there. */
    private void hunt() {
        var enemies = cast.enemies(center, RADIUS);
        enemies.removeIf(enemy -> enemy instanceof ArmorStand || cast.player.isAlliedTo(enemy));
        enemies.sort(Comparator.comparingDouble(enemy -> enemy.distanceToSqr(cast.player)));
        var idle = new ArrayList<>(plants.stream().filter(CarnivorousPlantEntity::idle).toList());
        for (var enemy : enemies) {
            if (idle.isEmpty()) break;
            long near = plants.stream().filter(plant -> plant.after(enemy)).count();
            if (near >= PACK) continue;
            Vec3 step = enemy.position().subtract(seen.getOrDefault(enemy, enemy.position())).multiply(1, 0, 1);
            Vec3 ahead = enemy.position().add(step.lengthSqr() > 36 ? Vec3.ZERO : step);
            idle.sort(Comparator.comparingDouble(plant -> plant.distanceToSqr(enemy)));
            for (var plant : idle) {
                Vec3 lair = lair(plant, enemy, ahead);
                if (lair == null) continue;
                plant.burrow(lair, enemy);
                idle.remove(plant);
                break;
            }
        }
        seen.clear();
        for (var enemy : enemies) seen.put(enemy, enemy.position());
    }

    private Vec3 lair(CarnivorousPlantEntity plant, LivingEntity enemy, Vec3 ahead) {
        double space = plant.getBbWidth() * .5, near = Math.max(space + enemy.getBbWidth() * .5 + .3, plant.reach() * .6);
        double from = Math.atan2(plant.getZ() - ahead.z, plant.getX() - ahead.x);
        for (int attempt = 0; attempt < 10; attempt++) {
            double angle = from + offset(attempt) * Math.TAU / 10;
            Vec3 feet = soil(cast, ahead.add(Math.cos(angle) * near, 0, Math.sin(angle) * near));
            if (!supported(cast, feet) || Math.abs(feet.y - ahead.y) > 4 || !cast.canPlace(plant, feet)
                    || feet.distanceToSqr(center) > cast.radiusSquared(RADIUS)) continue;
            if (EdenTrunkCollision.blocked(cast.level, plant.getBoundingBox().move(feet.subtract(plant.position())))) continue;
            if (plants.stream().anyMatch(other -> other != plant && other.lair().distanceToSqr(feet) < Math.pow((other.getBbWidth() * .5 + space) * .85, 2))) continue;
            return feet;
        }
        return null;
    }

    private boolean tendFlora(int age) {
        List<LivingEntity> enemies = cast.enemies(center, RADIUS).stream().filter(target -> !cast.player.isAlliedTo(target)).toList();
        if (enemies.isEmpty()) return false;
        boolean triggered = false;
        for (LivingEntity enemy : enemies) {
            if (sites.stream().anyMatch(site -> site.kind() == EdenFlora.Kind.TREE
                    && site.position().distanceToSqr(enemy.position()) <= cast.radiusSquared(EdenFlora.SPORE_RADIUS))) {
                enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1, true, false, true), cast.player);
            }
        }
        for (var bush : sites) {
            if (bush.kind() != EdenFlora.Kind.BUSH || age < bushReady.getOrDefault(bush, 0)) continue;
            var target = enemies.stream().filter(enemy -> enemy.position().distanceToSqr(bush.position())
                            <= cast.radiusSquared(EdenFlora.SNARE_RADIUS))
                    .filter(enemy -> roots.stream().noneMatch(root -> root.targetId() == enemy.getId()))
                    .min(Comparator.comparingDouble(enemy -> enemy.position().distanceToSqr(bush.position()))).orElse(null);
            if (target == null) continue;
            MagicRuntime.pin(cast.player, target, EdenFlora.ROOT_DURATION);
            bushReady.put(bush, age + EdenFlora.ROOT_COOLDOWN);
            roots.add(new EdenFlora.Roots(bush.position(), target.position(), target.getId(), age));
            cast.sound(SoundEvents.VINE_BREAK, bush.position(), .72F, .82F);
            ripen(age);
            triggered = true;
        }
        return triggered;
    }

    private Planting planPlant(CarnivorousPlantEntity.Size size, Vec3 cluster, double angle, double radius, int tick,
                               CarnivorousPlantEntity parent) {
        var plant = ArcaneEntities.CARNIVOROUS_PLANT.create(cast.level);
        if (plant == null) return null;
        plant.configure(cast, size, center);
        double space = Math.max(1.45, plant.getBbWidth() * .5 + .40);
        for (int attempt = 0; attempt < 17; attempt++) {
            double turn = angle + offset(attempt) * .075;
            double distance = radius + (attempt >= 9 ? 1.8 : 0);
            Vec3 feet = at(cluster, turn, distance);
            if (!available(feet, space) || !cast.canPlace(plant, feet)) continue;
            occupied.add(new Reservation(feet, space));
            Planting planting = new Planting(plant, size, feet, tick, parent);
            plan.add(planting);
            return planting;
        }
        return null;
    }

    private void spawn(Planting planting) {
        if (planting.parent() != null && !plants.contains(planting.parent())) return;
        if (!supported(cast, planting.point()) || !cast.canPlace(planting.plant(), planting.point())) return;
        var plant = planting.plant();
        plant.configure(cast, planting.size(), center);
        plant.plantAt(planting.point());
        if (cast.level.addFreshEntity(plant)) plants.add(plant);
    }

    private void planFlora(EdenFlora.Kind kind, int variant, double angle, double radius, int tick) {
        double space = kind.footprint(variant);
        for (int attempt = 0; attempt < 60; attempt++) {
            int ring = attempt / 20;
            double turn = angle + offset(attempt % 20) * .115;
            double distance = radius + offset(ring) * (kind == EdenFlora.Kind.TREE ? 3.4 : 4.2);
            Vec3 feet = at(center, turn, distance);
            if (!available(feet, space)) continue;
            double core = kind == EdenFlora.Kind.TREE ? 1.0 : space * .65;
            var bounds = new AABB(feet.add(-core, .05, -core), feet.add(core, kind.height(variant), core));
            if (!cast.level.noBlockCollision(null, bounds)) continue;
            occupied.add(new Reservation(feet, space));
            sites.add(new EdenFlora.Site(kind, feet, variant, tick));
            return;
        }
    }

    private boolean available(Vec3 feet, double space) {
        double distance = feet.subtract(center).horizontalDistanceSqr();
        double inner = Math.max(MIN_RADIUS, 11 + space);
        if (!supported(cast, feet) || Math.abs(feet.y - center.y) > 9
                || distance < inner * inner || distance > MAX_RADIUS * MAX_RADIUS) return false;
        return occupied.stream().noneMatch(other -> other.point().subtract(feet).horizontalDistanceSqr()
                < Math.pow(other.radius() + space + .35, 2));
    }

    private Vec3 at(Vec3 anchor, double angle, double radius) {
        // A garden this wide goes up and down the hills.
        return soil(cast, anchor.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius));
    }

    private static int offset(int attempt) {
        return ((attempt + 1) / 2) * (attempt % 2 == 0 ? -1 : 1);
    }

    /** The earth near that height, under the leaves and out of the hill if it falls inside. */
    static Vec3 soil(Cast cast, Vec3 near) {
        var level = cast.level;
        var pos = BlockPos.containing(near).mutable();
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos)) return near;
        int middle = pos.getY();
        for (int step = 0; step <= 22; step++) {
            // First down from a little above, and then up.
            pos.setY(step <= 13 ? middle + 4 - step : middle + step - 9);
            var state = level.getBlockState(pos);
            if (state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || !state.isFaceSturdy(level, pos, Direction.UP)) continue;
            var above = pos.above();
            var over = level.getBlockState(above);
            if (over.getCollisionShape(level, above).isEmpty() || over.is(BlockTags.LEAVES)) return new Vec3(near.x, above.getY() + .05, near.z);
        }
        return cast.ground(near);
    }

    static boolean supported(Cast cast, Vec3 feet) {
        BlockPos pos = BlockPos.containing(feet);
        var level = cast.level;
        if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos)
                || !level.getFluidState(pos).isEmpty()) return false;
        BlockPos below = BlockPos.containing(feet.add(0, -.09, 0));
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    private void close() {
        if (!GARDENS.remove(cast.player, this)) return;
        EdenTrunkCollision.close(cast.level, cast.player.getId(), cast.visualSequence);
        plants.forEach(CarnivorousPlantEntity::retire);
        sync(-1);
    }
}
