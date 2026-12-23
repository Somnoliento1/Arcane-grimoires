package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Server-owned timeline for the summoned vegetation and healing pulses. */
public final class EdenGarden {
    public static final int SEED_PLANE_END = 22;
    public static final int GROWTH_PLANE_END = 72;
    public static final int RETURN_CAMERA = 82;
    public static final int INVOCATION = 95;
    public static final int COMBAT = 400;
    public static final int WITHER = 10;
    public static final int TREE_WITHER = 30;
    public static final int END_COMBAT = INVOCATION + COMBAT;
    public static final int DURATION = END_COMBAT + TREE_WITHER;
    public static final double RADIUS = 38;
    public static final double VISUAL_RANGE = 160;
    private static final double GIANT_RADIUS = 26;
    private static final double MIN_RADIUS = 12;
    private static final double MAX_RADIUS = 35;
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
            planPlant(CarnivorousPlantEntity.Size.SMALL, cluster, flank - .26, 30.2, 77 + i * 2, giant.plant());
            planPlant(CarnivorousPlantEntity.Size.SMALL, cluster, flank + .26, 30.2, 81 + i * 2, giant.plant());
        }
        for (int i = 0; i < 8; i++) {
            planPlant(CarnivorousPlantEntity.Size.MEDIUM, center, side + (i + .5) * Math.TAU / 8,
                    i % 2 == 0 ? 19.7 : 22.1, 73 + i, null);
        }
        for (int i = 0; i < 5; i++) {
            planFlora(EdenFlora.Kind.TREE, i, side + .54 + i * Math.TAU / 5, 29.7, 73 + i * 2);
        }
        for (int i = 0; i < 8; i++) {
            planFlora(EdenFlora.Kind.BUSH, i % 4, side + .21 + i * Math.TAU / 8,
                    i % 2 == 0 ? 15.2 : 31.2, 74 + i);
        }
    }

    public static void cast(Cast cast) {
        Vec3 center = cast.ground(cast.aimGround(27));
        if (!supported(cast, center)) {
            cast.fail("Apuntá a un suelo firme para invocar el Jardín del Edén Perdido.");
            return;
        }
        cast.focusVisual(center, cast.forward);
        cancel(cast.player);
        var garden = new EdenGarden(cast, center);
        GARDENS.put(cast.player, garden);
        EdenTrunkCollision.open(cast.level, cast.player.getId(), center, cast.visualSequence);
        garden.sync(0);
        cast.sound(SoundEvents.AMETHYST_BLOCK_CHIME, cast.player.position(), .9F, 1.25F);
        MagicRuntime.schedule(cast.player, DURATION, ignored -> garden.tick(), garden::close, false);
    }

    public static boolean invoking(ServerPlayer player) {
        var garden = GARDENS.get(player);
        return garden != null && player.serverLevel() == garden.cast.level && garden.age() < INVOCATION;
    }

    public static void cancel(ServerPlayer player) {
        var garden = GARDENS.get(player);
        if (garden != null) garden.close();
    }

    private int age() {
        return (int) (cast.level.getGameTime() - cast.visualSequence);
    }

    private void sync(int age) {
        ArcaneVisuals.eden(cast, center, age, palette, sites, roots);
    }

    private boolean tick() {
        if (GARDENS.get(cast.player) != this) return false;
        int age = age();
        if (age >= DURATION) return false;
        if (age >= 24 && age < END_COMBAT) escape.tick(age);
        if (age == 11) cast.sound(SoundEvents.AZALEA_PLACE, center, 1.15F, .81F);
        if (age == 29 || age == 43) cast.sound(SoundEvents.WOOD_STEP, center, 1.17F, age == 29 ? .66F : .54F);
        if (age >= GROWTH_PLANE_END && age < INVOCATION) {
            for (Planting planting : plan) if (planting.tick() == age) spawn(planting);
        }
        roots.removeIf(root -> age >= root.start() + EdenFlora.ROOT_DURATION);
        boolean triggered = age >= INVOCATION && age < END_COMBAT && tendFlora(age);
        if (age >= INVOCATION && age < END_COMBAT && (age - INVOCATION) % 20 == 0) {
            cast.allies(center, RADIUS).forEach(ally -> ally.heal(4));
        }
        if (triggered || age % 20 == 0 || age == INVOCATION || age == END_COMBAT) sync(age);
        return true;
    }

    private boolean tendFlora(int age) {
        List<LivingEntity> enemies = cast.enemies(center, RADIUS).stream().filter(target -> !cast.player.isAlliedTo(target)).toList();
        if (enemies.isEmpty()) return false;
        boolean triggered = false;
        for (LivingEntity enemy : enemies) {
            if (sites.stream().anyMatch(site -> site.kind() == EdenFlora.Kind.TREE
                    && site.position().distanceToSqr(enemy.position()) <= EdenFlora.SPORE_RADIUS * EdenFlora.SPORE_RADIUS)) {
                enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 1, true, false, true), cast.player);
            }
        }
        for (var bush : sites) {
            if (bush.kind() != EdenFlora.Kind.BUSH || age < bushReady.getOrDefault(bush, 0)) continue;
            var target = enemies.stream().filter(enemy -> enemy.position().distanceToSqr(bush.position())
                            <= EdenFlora.SNARE_RADIUS * EdenFlora.SNARE_RADIUS)
                    .filter(enemy -> roots.stream().noneMatch(root -> root.targetId() == enemy.getId()))
                    .min(Comparator.comparingDouble(enemy -> enemy.position().distanceToSqr(bush.position()))).orElse(null);
            if (target == null) continue;
            MagicRuntime.pin(cast.player, target, EdenFlora.ROOT_DURATION);
            bushReady.put(bush, age + EdenFlora.ROOT_COOLDOWN);
            roots.add(new EdenFlora.Roots(bush.position(), target.position(), target.getId(), age));
            cast.sound(SoundEvents.VINE_BREAK, bush.position(), .72F, .82F);
            triggered = true;
        }
        return triggered;
    }

    private Planting planPlant(CarnivorousPlantEntity.Size size, Vec3 cluster, double angle, double radius, int tick,
                               CarnivorousPlantEntity parent) {
        var plant = ArcaneEntities.CARNIVOROUS_PLANT.create(cast.level);
        if (plant == null) return null;
        plant.configure(cast.player, size, center, cast.visualSequence);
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
        plant.configure(cast.player, planting.size(), center, cast.visualSequence);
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
        if (!supported(cast, feet) || Math.abs(feet.y - center.y) > 5
                || distance < inner * inner || distance > MAX_RADIUS * MAX_RADIUS) return false;
        return occupied.stream().noneMatch(other -> other.point().subtract(feet).horizontalDistanceSqr()
                < Math.pow(other.radius() + space + .35, 2));
    }

    private Vec3 at(Vec3 anchor, double angle, double radius) {
        return cast.ground(anchor.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius));
    }

    private static int offset(int attempt) {
        return ((attempt + 1) / 2) * (attempt % 2 == 0 ? -1 : 1);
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
