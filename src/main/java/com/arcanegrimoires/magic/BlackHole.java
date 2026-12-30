package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneSounds;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class BlackHole {
    public static final int IGNITE = 56;
    public static final int[] RINGS = new int[]{6, 18, 30, 42};
    public static final int FORM_START = 68;
    public static final int DEVOUR_START = 92;
    public static final int DEVOUR_END = 176;
    public static final int COLLAPSE_START = 216;
    public static final int COLLAPSE_END = 230;
    public static final int BANG = 236;
    public static final int DURATION = 278;
    public static final int CAMERA_ORBIT = 40;
    public static final int CAMERA_BEHIND = 68;
    public static final int CAMERA_RETURN = 106;
    public static final int CAMERA_END = 122;
    public static final double RADIUS = 20.0;
    public static final double PULL_RADIUS = 28.0;
    public static final double BANG_RADIUS = 25.0;
    public static final double VISUAL_RANGE = 128.0;
    private static final double REACH = 48.0;
    private static final double MIN_DISTANCE = 24.0;
    private static final double HOVER = 3.0;
    private final Cast cast;
    private final ServerLevel level;
    private final Vec3 center;
    private final long[] cells;
    private final double[] distances;
    private int consumed;

    private BlackHole(Cast cast, Vec3 center) {
        this.cast = cast;
        this.level = cast.level;
        this.center = center;
        int span = (int)Math.ceil(20.0) + 1;
        BlockPos origin = BlockPos.containing(center);
        int capacity = 0;
        long[] packed = new long[(2 * span + 1) * (2 * span + 1) * (2 * span + 1)];
        double[] keys = new double[packed.length];

        for (int x = -span; x <= span; x++) {
            for (int y = -span; y <= span; y++) {
                for (int z = -span; z <= span; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    double distance = distance(center, pos);
                    if (!(distance > 20.0) && this.level.isInWorldBounds(pos)) {
                        packed[capacity] = pos.asLong();
                        keys[capacity++] = distance;
                    }
                }
            }
        }

        Integer[] order = new Integer[capacity];

        for (int i = 0; i < capacity; i++) {
            order[i] = i;
        }

        Arrays.sort(order, (a, b) -> Double.compare(keys[a], keys[b]));
        this.cells = new long[capacity];
        this.distances = new double[capacity];

        for (int i = 0; i < capacity; i++) {
            this.cells[i] = packed[order[i]];
            this.distances[i] = keys[order[i]];
        }
    }

    public static double distance(Vec3 center, BlockPos pos) {
        double x = pos.getX() + 0.5 - center.x;
        double y = pos.getY() + 0.5 - center.y;
        double z = pos.getZ() + 0.5 - center.z;
        return Math.sqrt(x * x + y * y + z * z);
    }

    public static double front(double age) {
        if (age <= DEVOUR_START) {
            return 0.0;
        } else {
            double x = Math.min(1.0, (age - DEVOUR_START) / 84.0);
            return 20.0 * Math.pow(x, 0.62);
        }
    }

    public static double tornAt(double distance) {
        return DEVOUR_START + Math.pow(Math.min(1.0, distance / 20.0), 1.6129032258064517) * 84.0;
    }

    public static double fallTicks(double distance) {
        return 16.0 + distance * 1.1;
    }

    public static double horizon(double age) {
        if (age < FORM_START) {
            return 0.0;
        } else if (age < DEVOUR_START) {
            double t = (age - FORM_START) / 24.0;
            return 2.2 * (1.0 - Math.pow(1.0 - t, 3.0));
        } else if (age < COLLAPSE_START) {
            double t = (age - DEVOUR_START) / 124.0;
            return 2.2 + 2.3 * t * t * (3.0 - 2.0 * t);
        } else if (age < COLLAPSE_END) {
            double t = (age - COLLAPSE_START) / 14.0;
            return 4.5 * (1.0 - t * t * t);
        } else {
            return 0.0;
        }
    }

    public static void cast(Cast cast) {
        Vec3 center = placement(cast);
        BlackHole hole = new BlackHole(cast, center);
        cast.focusVisual(center);
        hole.sound(SoundEvents.BEACON_POWER_SELECT, cast.player.position(), 1.6F, 0.5F);
        hole.sound(SoundEvents.PORTAL_TRIGGER, cast.player.position(), 0.7F, 1.3F);
        hole.sync(0);
        MagicRuntime.scheduleWorld(cast.level, DURATION, hole::tick);
    }

    private static Vec3 placement(Cast cast) {
        Vec3 point = cast.aimPoint(REACH);
        double distance = point.distanceTo(cast.eye);
        Vec3 center = distance < REACH - 0.01 && distance >= MIN_DISTANCE
            ? point.add(0.0, HOVER, 0.0)
            : cast.eye.add(cast.look.scale(Math.max(distance, MIN_DISTANCE)));
        Vec3 offset = center.subtract(cast.player.position());
        if (offset.length() < MIN_DISTANCE) {
            Vec3 away = offset.lengthSqr() < 1.0E-4 ? cast.forward : offset.normalize();
            center = cast.player.position().add(away.scale(MIN_DISTANCE));
        }

        return center;
    }

    private boolean tick(int age) {
        if (age < IGNITE) {
            return this.charge(age);
        } else {
            if (age == IGNITE) {
                if (this.cast.player.isAlive() && !this.cast.player.hasDisconnected()) {
                    ArcaneNetwork.flash(this.cast.player, 15, 0x8886B4);
                }

                this.sound(SoundEvents.BEACON_ACTIVATE, this.center, 3.0F, 0.5F);
                this.sound(SoundEvents.END_PORTAL_SPAWN, this.center, 2.2F, 0.5F);
            }

            if (age == FORM_START) {
                this.sound(SoundEvents.WARDEN_SONIC_CHARGE, this.center, 3.0F, 0.5F);
                this.shared(ArcaneSounds.BANG_OPEN, this.center, 5.0F, 0.9F);
            }

            if (age == DEVOUR_START) {
                this.sound(SoundEvents.END_PORTAL_SPAWN, this.center, 3.0F, 0.62F);
            }

            if (age >= DEVOUR_START && age <= DEVOUR_END + 1) {
                this.devour(front(age));
            }

            if (age >= FORM_START && age < COLLAPSE_END) {
                this.attract(age);
            }

            if (age == COLLAPSE_START) {
                this.shared(ArcaneSounds.BANG_COLLAPSE, this.center, 5.0F, 1.0F);
                this.sound(SoundEvents.WARDEN_SONIC_CHARGE, this.center, 3.0F, 0.8F);
            }

            if (age == BANG) {
                this.bang();
            }

            if (age % 20 == 0 || age == IGNITE || age == DEVOUR_START || age == COLLAPSE_START || age == BANG) {
                this.sync(age);
            }

            if (age + 1 >= DURATION) {
                this.sync(DURATION);
            }

            return true;
        }
    }

    private boolean charge(int age) {
        ServerPlayer player = this.cast.player;
        if (player.isAlive() && !player.hasDisconnected() && player.level() == this.level) {
            Vec3 hands = player.position().add(0.0, 3.0, 0.0);

            for (int ring = 0; ring < RINGS.length; ring++) {
                if (age == RINGS[ring]) {
                    this.sound(SoundEvents.AMETHYST_BLOCK_RESONATE, hands, 2.2F, 0.5F + ring * 0.17F);
                    this.shared(ArcaneSounds.BANG_RING, hands, 1.6F, 0.6F + ring * 0.13F);
                    this.sound(SoundEvents.BEACON_POWER_SELECT, hands, 1.2F, 0.7F + ring * 0.2F);
                }
            }

            if (age == 53) {
                this.sound(SoundEvents.WARDEN_SONIC_BOOM, hands, 3.0F, 0.62F);
                this.shared(ArcaneSounds.BANG_SURGE, hands, 2.4F, 0.9F);
            }

            if (age % 20 == 0) {
                this.sync(age);
            }

            return true;
        } else {
            this.sync(DURATION);
            return false;
        }
    }

    private void devour(double front) {
        TerrainLeases leases = TerrainLeases.of(this.level);

        while (this.consumed < this.cells.length && this.distances[this.consumed] <= front) {
            BlockPos pos = BlockPos.of(this.cells[this.consumed++]);
            if (this.level.hasChunkAt(pos)) {
                BlockState state = this.level.getBlockState(pos);
                if (!state.isAir() && !immune(this.level, pos, state)) {
                    leases.discard(this.level, pos);
                    this.level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    public static boolean immune(BlockGetter level, BlockPos pos, BlockState state) {
        return state.is(Blocks.BEDROCK)
            || state.is(Blocks.END_PORTAL)
            || state.is(Blocks.END_PORTAL_FRAME)
            || state.is(Blocks.END_GATEWAY)
            || state.getDestroySpeed(level, pos) < 0.0F;
    }

    private void attract(int age) {
        double horizon = horizon(age);
        double strength = age < DEVOUR_START ? (age - FORM_START) / 24.0 : 1.0;
        if (age >= COLLAPSE_START) {
            strength = 1.6;
        }

        AABB box = new AABB(this.center, this.center).inflate(cast.radius(PULL_RADIUS));

        for (LivingEntity target : this.level.getEntitiesOfClass(LivingEntity.class, box, this.cast::enemy)) {
            Vec3 toward = this.center.subtract(target.getBoundingBox().getCenter());
            double distance = toward.length();
            if (!(distance > cast.radius(PULL_RADIUS)) && !(distance < 0.001)) {
                Vec3 inward = toward.scale(1.0 / distance);
                Vec3 tangent = inward.cross(new Vec3(0.0, 1.0, 0.0));
                double pull = strength * Math.min(0.24, 0.95 / (distance + 1.5));
                this.cast.push(target, inward.scale(pull).add(tangent.scale(pull * 0.35)).add(0.0, 0.035 * strength, 0.0));
                target.resetFallDistance();
                if (age % 10 == 0 && distance < cast.radius(horizon + 2.0)) {
                    this.cast.magicDamage(target, Math.min(60.0F, Math.max(10.0F, target.getMaxHealth() * 0.12F)));
                }
            }
        }

        for (Entity loose : this.level.getEntities((Entity)null, box, BlackHole::loose)) {
            Vec3 toward = this.center.subtract(loose.position());
            double distance = toward.length();
            if (!(distance > cast.radius(PULL_RADIUS))) {
                if (distance < horizon + 1.0) {
                    loose.discard();
                } else {
                    loose.setNoGravity(true);
                    loose.setDeltaMovement(loose.getDeltaMovement().scale(0.85).add(toward.normalize().scale(Math.min(0.6, 2.4 / distance))));
                    loose.hurtMarked = true;
                }
            }
        }
    }

    private static boolean loose(Entity entity) {
        return entity instanceof ItemEntity || entity instanceof ExperienceOrb || entity instanceof FallingBlockEntity;
    }

    private void bang() {
        for (LivingEntity target : this.cast.enemies(this.center, BANG_RADIUS)) {
            this.cast.magicDamage(target, 44.0F);
            Vec3 outward = target.position().subtract(this.center);
            outward = outward.lengthSqr() < 1.0E-4 ? this.cast.forward : outward.normalize();
            this.cast.push(target, outward.scale(2.2).add(0.0, 0.8, 0.0));
        }

        for (Entity loose : this.level.getEntities((Entity)null, new AABB(this.center, this.center).inflate(cast.radius(PULL_RADIUS)), BlackHole::loose)) {
            loose.setNoGravity(false);
        }

        this.sound(SoundEvents.LIGHTNING_BOLT_THUNDER, this.center, 5.0F, 0.62F);

        for (ServerPlayer viewer : this.level.players()) {
            if (viewer.position().distanceToSqr(this.center) < 1600.0) {
                viewer.resetFallDistance();
            }
        }
    }

    private void sound(SoundEvent sound, Vec3 at, float volume, float pitch) {
        this.level.playSound(this.cast.player, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** The caster hears these too, over the theme. */
    private void shared(SoundEvent sound, Vec3 at, float volume, float pitch) {
        this.level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    private void sync(int age) {
        ArcaneVisuals.blackHole(this.cast, this.center, age);
    }
}
