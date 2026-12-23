package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;


public final class SolarPillar {
    public static final int CHARGE_TICKS = 300;
    public static final int COLLAPSE_TICK = 370;
    public static final int DURATION = 380;
    public static final int RINGS = 6;
    public static final int FIRST_SEAL = 40;
    public static final int SEAL_INTERVAL = 44;
    public static final double BEAM_HEIGHT = 23;
    public static final double BEAM_RADIUS = 2.5;
    private static final SpellCrater.Shape CRATER = new SpellCrater.Shape(15, 8, .25F, false, false);
    private static final double REACH = 36;
    private static final AttributeModifier CHANNEL_SLOW = new AttributeModifier(ArcaneGrimoires.id("solar_channel"),
            -.55, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    private final Cast cast;
    private final BlockPos ground;
    private final Vec3 center;
    private int age;

    private SolarPillar(Cast cast, BlockHitResult impact) {
        this.cast = cast;
        ground = impact.getBlockPos();
        center = new Vec3(ground.getX() + .5, impact.getLocation().y + .035, ground.getZ() + .5);
    }

    public static boolean channeling(ServerPlayer player) {
        return player.getAttribute(Attributes.MOVEMENT_SPEED).hasModifier(CHANNEL_SLOW.id());
    }

    static void cast(Cast cast) {
        BlockHitResult impact = findGround(cast);
        if (impact.getType() != HitResult.Type.BLOCK) {
            cast.fail("Apuntá a una superficie para invocar Pilar Solar.");
            return;
        }
        var pillar = new SolarPillar(cast, impact);
        cast.focusVisual(pillar.center);
        cast.player.getAttribute(Attributes.MOVEMENT_SPEED).addTransientModifier(CHANNEL_SLOW);
        cast.sound(SoundEvents.BEACON_ACTIVATE, pillar.center, .9F, .69F);
        pillar.sync(0);
        MagicRuntime.schedule(cast.player, DURATION, pillar::tick, pillar::finish, false);
    }

    private static BlockHitResult findGround(Cast c) {
        var aim = clip(c, c.eye, c.eye.add(c.look.scale(REACH)));
        var enemy = c.aimedEnemy(c.eye, aim.getLocation(), .68);
        if (enemy != null) { return c.floorBelow(enemy, 32); }
        if (aim.getType() == HitResult.Type.BLOCK && aim.getDirection() == Direction.UP) { return aim; }
        Vec3 sample = aim.getLocation();
        if (aim.getType() == HitResult.Type.BLOCK && aim.getDirection().getAxis().isHorizontal()) {
            sample = sample.add(Vec3.atLowerCornerOf(aim.getDirection().getNormal()).scale(.02));
        }
        return clip(c, sample.add(0, .08, 0), sample.add(0, -32, 0));
    }

    private static BlockHitResult clip(Cast c, Vec3 from, Vec3 to) {
        return c.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
    }

    private boolean tick(int scheduledAge) {
        if (cast.player.isSpectator()) { return false; }
        age = scheduledAge + 1;
        int seal = age - FIRST_SEAL;
        if (seal >= 0 && seal < SEAL_INTERVAL * RINGS && seal % SEAL_INTERVAL == 0) {
            int ring = seal / SEAL_INTERVAL;
            cast.sound(SoundEvents.AMETHYST_BLOCK_CHIME, center.add(0, ringHeight(ring), 0), .82F, .8F + ring * .125F);
        }
        if (age == CHARGE_TICKS) {
            restoreSpeed();
            cast.sound(SoundEvents.BEACON_POWER_SELECT, center, 1.1F, .57F);
            cast.sound(SoundEvents.BLAZE_SHOOT, center, 1.3F, .67F);
        }
        if (age >= CHARGE_TICKS && age < COLLAPSE_TICK && (age - CHARGE_TICKS) % 10 == 0) { burnTargets(); }
        if (age == COLLAPSE_TICK) {
            cast.sound(SoundEvents.GENERIC_EXPLODE.value(), center, 3.1F, .65F);
            SpellCrater.excavate(cast.level, ground, CRATER);
        }
        if (age % 20 == 0 || age == COLLAPSE_TICK) { sync(age); }
        return age < DURATION;
    }

    private void burnTargets() {
        var bounds = new AABB(center.x - BEAM_RADIUS, center.y - .15, center.z - BEAM_RADIUS,
                center.x + BEAM_RADIUS, center.y + BEAM_HEIGHT, center.z + BEAM_RADIUS);
        for (var target : cast.level.getEntitiesOfClass(LivingEntity.class, bounds, cast::enemy)) {
            var hitbox = target.getBoundingBox();
            double x = Math.clamp(center.x, hitbox.minX, hitbox.maxX) - center.x;
            double z = Math.clamp(center.z, hitbox.minZ, hitbox.maxZ) - center.z;
            if (x*x + z*z <= BEAM_RADIUS * BEAM_RADIUS) {
                cast.magicDamage(target, 9);
                cast.ignite(target, 6);
            }
        }
    }

    private void sync(int elapsed) { ArcaneVisuals.solarState(cast, center, elapsed); }

    private void finish() {
        if (age < CHARGE_TICKS) { restoreSpeed(); }
        if (age < DURATION) { sync(-1); }
    }

    private void restoreSpeed() {
        cast.player.getAttribute(Attributes.MOVEMENT_SPEED).removeModifier(CHANNEL_SLOW.id());
    }

    public static double ringHeight(int ring) { return 20.0 - ring * 3.25; }

    static boolean cavity(int x, int depth, int z) {
        return CRATER.contains(x, depth, z);
    }
}
