package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.StoneCue;
import com.arcanegrimoires.net.StoneCue.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;
import java.util.List;

public final class EarthSpells {
    private static final BlockParticleOption SHARDS = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TUFF.defaultBlockState());

    private EarthSpells() {}

    static final int LIFT_TICKS = 6;
    static final double SHALE_SPEED = 1.32;
    static final float SHARD_DAMAGE = 9;
    static final double SHARD_RADIUS = 4;

    public static void shale(Cast c) {
        Vec3 start = c.player.position().add(c.forward.scale(0.85));
        BlockState stone = Pillars.rock(c.level, BlockPos.containing(c.ground(start)).below());
        long id = c.visualSequence;
        c.particles(new BlockParticleOption(ParticleTypes.BLOCK, stone), start, 26, 0.36, 0.105);
        c.sound(SoundEvents.DEEPSLATE_BREAK, start, 1, 0.8F);
        Vec3 raised = start.add(0, 0.95, 0);
        StoneCue.send(c, Kind.ROCK, id, start, raised, stone, -1, 0);
        c.later(LIFT_TICKS, age -> {
            if (age < LIFT_TICKS - 1) { return true; }
            Vec3 heading = c.aimFrom(raised, 24);
            c.projectile(raised, heading, SHALE_SPEED, 24, 0.43, false, hit -> {
                c.damage(hit, 10);
                MagicRuntime.pin(c.player, hit, 15);
                c.push(hit, c.look.scale(0.63).add(0, 0.27, 0));
            }, pos -> c.particles(new BlockParticleOption(ParticleTypes.BLOCK, stone), pos, 6, 0.2, 0.02), (step, from, to, impact) -> {
                StoneCue.send(c, Kind.ROCK, id, from, to, stone, step, impact ? 1 : 0);
                if (!impact) { return; }
                Pillars.dust(c.level, stone, to, 24, .3);
                c.sound(SoundEvents.DEEPSLATE_BREAK, to, 1, 1);
                var pillar = Pillars.struck(c.player, to, heading);
                if (pillar != null) { Pillars.detonate(c, pillar, SHARD_DAMAGE, SHARD_RADIUS); }
            });
            return false;
        });
    }

    public static void leap(Cast c) {
        if (!c.player.onGround()) {
            c.fail("message.arcane_grimoires.ground");
            return;
        }
        c.move(c.player, c.forward.scale(0.27).add(0, 0.92, 0));
        c.sound(SoundEvents.STONE_BREAK, c.player.position(), 0.8F, 0.7F);
        c.later(90, age -> {
            if (age < 5 || !c.player.onGround()) {
                c.player.resetFallDistance();
                return true;
            }
            Vec3 center = c.player.position();
            c.sound(SoundEvents.GENERIC_EXPLODE.value(), center, 0.64F, 0.64F);
            for (int ray = 0; ray < 9; ray++) {
                double angle = ray * Math.PI * 2 / 9;
                for (int i = 1; i <= 7; i++) {
                    c.particles(SHARDS, center.add(Math.cos(angle) * i * 0.7, 0.1, Math.sin(angle) * i * 0.7), 6, 0.2, 0.08);
                }
            }
            c.enemies(center, 7).forEach(hit -> {
                c.damage(hit, 5);
                hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 90, 2));
            });
            return false;
        });
    }

    public static void skin(Cast c) {
        c.buff(new MobEffectInstance(MobEffects.ABSORPTION, 200, 3));
        c.buff(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1));
        MagicRuntime.granite(c.player, 200);
        c.sound(SoundEvents.STONE_PLACE, c.player.position(), 0.9F, 0.62F);
        c.later(200, age -> {
            if (age % 6 == 0) {
                Vec3 chest = c.player.position().add(0, 1.18, 0);
                c.ring(chest, 0.69, 10, age * 0.05F);
                c.particles(SHARDS, chest, 9, 0.29, 0.01);
            }
            return true;
        });
    }

    static final int SPIKES = 8, SPIKE_INTERVAL = 3, WALL_TICKS = 120;
    static final float SPIKE_DAMAGE = 8;
    static final double SPIKE_STRIDE = 1.35;
    static final int[] WALL_HEIGHTS = {2, 3, 3, 3, 2};

    /** Sneaking raises a wall in front of the caster instead of the line of spikes. */
    public static void spikes(Cast c) {
        if (c.player.isShiftKeyDown()) {
            wall(c);
            return;
        }
        Vec3 first = footing(c, c.player.position(), 1.8);
        if (first == null) {
            c.fail("message.arcane_grimoires.stone.ground");
            return;
        }
        Vec3[] tip = {first};
        var impaled = new HashSet<Integer>();
        c.later(SPIKES * SPIKE_INTERVAL, age -> {
            if (age % SPIKE_INTERVAL != 0) { return true; }
            int index = age / SPIKE_INTERVAL;
            Vec3 center = index == 0 ? first : footing(c, tip[0], SPIKE_STRIDE);
            if (center != null) {
                tip[0] = center;
                BlockState stone = Pillars.rock(c.level, BlockPos.containing(center).below());
                StoneCue.send(c, Kind.SPIKE, c.visualSequence, center, c.forward, stone, index, 0);
                Pillars.dust(c.level, stone, center.add(0, .3, 0), 14, .32);
                c.sound(SoundEvents.POINTED_DRIPSTONE_LAND, center, 0.7F, 0.75F);
                c.enemies(center.add(0, 0.75, 0), 1.7).forEach(hit -> {
                    if (!impaled.add(hit.getId())) { return; }
                    c.damage(hit, SPIKE_DAMAGE);
                    c.push(hit, new Vec3(0, 0.44, 0));
                });
            }
            // A wall or a cliff ends the line early. The pillar crowns its last spike either way.
            if (center != null && index < SPIKES - 1) { return true; }
            BlockPos base = BlockPos.containing(tip[0]);
            Pillars.raise(c, base);
            return false;
        });
    }

    /** Next step of a line that runs along the ground, or null at a wall or a cliff. */
    private static Vec3 footing(Cast c, Vec3 from, double stride) {
        Vec3 ahead = from.add(c.forward.scale(stride)).add(0, 1.3, 0);
        if (c.clip(from.add(0, 1.3, 0), ahead).distanceToSqr(ahead) > 1.0E-4) { return null; }
        var floor = c.level.clip(new ClipContext(ahead, ahead.add(0, -4.3, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
        return floor.getType() == HitResult.Type.MISS ? null : floor.getLocation().add(0, 0.05, 0);
    }

    private static void wall(Cast c) {
        Direction front = c.player.getDirection(), side = front.getClockWise();
        BlockPos middle = c.player.blockPosition().relative(front, 3);
        var feet = new BlockPos[WALL_HEIGHTS.length];
        boolean any = false;
        for (int lane = 0; lane < feet.length && c.player.mayBuild(); lane++) {
            BlockPos column = middle.relative(side, lane - 2);
            for (int dy = 1; dy >= -2 && feet[lane] == null; dy--) {
                BlockPos foot = column.above(dy);
                if (Pillars.vacant(c, foot) && c.level.getBlockState(foot.below()).isCollisionShapeFullBlock(c.level, foot.below())) {
                    feet[lane] = foot;
                    any = true;
                }
            }
        }
        if (!any) {
            c.fail("message.arcane_grimoires.stone.space");
            return;
        }
        c.sound(SoundEvents.DEEPSLATE_BREAK, Vec3.atCenterOf(middle), 1.4F, 0.55F);
        var blocked = new boolean[feet.length];
        @SuppressWarnings("unchecked") List<BlockState>[] grounds = new List[feet.length];
        for (int lane = 0; lane < feet.length; lane++) {
            if (feet[lane] != null) { grounds[lane] = Pillars.column(c.level, feet[lane].below(), WALL_HEIGHTS[lane]).stream().map(Pillars::firm).toList(); }
        }
        c.later(WALL_HEIGHTS.length + 3, age -> {
            for (int lane = 0; lane < feet.length; lane++) {
                // The middle comes up first and the edges follow.
                int layer = age - Math.abs(lane - 2);
                if (feet[lane] == null || blocked[lane] || layer < 0 || layer >= WALL_HEIGHTS[lane]) { continue; }
                BlockPos pos = feet[lane].above(layer);
                BlockState stone = grounds[lane].get(layer);
                boolean occupied = !c.level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                        new net.minecraft.world.phys.AABB(pos), e -> !e.isSpectator()).isEmpty();
                if (occupied || !Pillars.vacant(c, pos)) {
                    blocked[lane] = true;
                    continue;
                }
                MagicRuntime.temporaryBlock(c.level, pos, stone, WALL_TICKS - age);
                Pillars.dust(c.level, stone, Vec3.atCenterOf(pos), 10, .42);
                if (lane == 2) { c.sound(SoundEvents.STONE_PLACE, Vec3.atCenterOf(pos), 1, 0.6F); }
            }
            return true;
        });
    }

    public static void prison(Cast c) {
        var target = c.target(22);
        if (target == null) {
            c.fail("message.arcane_grimoires.prison.target");
            return;
        }
        BlockPos center = target.blockPosition();
        MagicRuntime.pin(c.player, target, 100);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) + Math.abs(dz) == 0) { continue; }
                for (int y = 0; y < 3; y++) {
                    BlockPos position = center.offset(dx, y, dz);
                    MagicRuntime.temporaryBlock(c.level, position, Blocks.BARRIER.defaultBlockState(), 100);
                }
            }
        }
        c.sound(SoundEvents.GENERIC_EXPLODE.value(), Vec3.atCenterOf(center), 0.7F, 0.52F);
        c.later(100, age -> {
            if (age % 5 == 0) {
                for (int y = 0; y < 3; y++) {
                    c.ring(Vec3.atBottomCenterOf(center).add(0, y + 0.12, 0), 1.03, 24, 0.24F);
                    for (int side = -1; side <= 1; side += 2) {
                        for (int edge = -1; edge <= 1; edge++) {
                            c.particles(SHARDS, Vec3.atCenterOf(center).add(side, y, edge), 9, 0.39, 0.008);
                            c.particles(SHARDS, Vec3.atCenterOf(center).add(edge, y, side), 9, 0.39, 0.008);
                        }
                    }
                }
            }
            return true;
        });
    }

    public static void golem(Cast c) {
        Vec3 at = c.ground(c.player.position().add(c.forward.scale(3.2)));
        var golem = EntityType.IRON_GOLEM.create(c.level);
        if (golem == null) {
            c.fail("message.arcane_grimoires.colossus.failed");
            return;
        }
        golem.moveTo(at);
        SpellEffects.ownSummon(c.player, golem);
        if (!c.level.noCollision(golem) || !c.level.addFreshEntity(golem)) {
            c.fail("message.arcane_grimoires.colossus.space");
            return;
        }
        golem.setPlayerCreated(true);
        golem.setCustomName(net.minecraft.network.chat.Component.translatable("message.arcane_grimoires.colossus.name"));
        c.particles(SHARDS, at.add(0, 0.9, 0), 85, 0.65, 0.17);
        c.sound(SoundEvents.IRON_GOLEM_REPAIR, at, 1, 0.71F);
        MagicRuntime.schedule(c.player, 600, age -> {
            if (!golem.isAlive()) { return false; }
            if (age % 10 == 0) {
                var targets = c.enemies(c.player.position(), 17);
                golem.setTarget(targets.stream().min(java.util.Comparator.comparingDouble(golem::distanceToSqr)).orElse(null));
                if (golem.getTarget() == null && golem.distanceToSqr(c.player) > 16) {
                    golem.getNavigation().moveTo(c.player, 1);
                }
                c.fx(golem.position().add(0, 1.1, 0), 6);
            }
            return true;
        }, golem::discard);
    }

    public static void hammer(Cast c) {
        StoneHammer.start(c);
    }

    public static void fault(Cast c) {
        Vec3 start = c.player.position().add(c.forward.scale(1.1));
        c.sound(SoundEvents.GENERIC_EXPLODE.value(), start, 1.45F, 0.52F);
        c.later(79, age -> {
            if (age < 30) {
                Vec3 center = c.ground(start.add(c.forward.scale(age)));
                MagicRuntime.fracture(c.level, BlockPos.containing(center).below(), 140);
                for (int side = -1; side <= 1; side++) {
                    Vec3 point = center.add(c.right.scale(side * 0.76));
                    c.particles(SHARDS, point, 18, 0.42, 0.31);
                    c.particles(ParticleTypes.LAVA, point, 8, 0.2, 0.07);
                    c.particles(ParticleTypes.LARGE_SMOKE, point, 5, 0.23, 0.032);
                }
                c.enemies(center, 2.8).forEach(hit -> {
                    c.magicDamage(hit, 20);
                    c.ignite(hit, 6);
                    c.push(hit, new Vec3(0, 0.58, 0));
                });
            } else if (age % 8 == 0) {
                for (int step = 0; step < 30; step += 2) {
                    Vec3 point = c.ground(start.add(c.forward.scale(step)));
                    c.particles(ParticleTypes.LAVA, point, 3, 0.26, 0.008);
                    c.particles(ParticleTypes.SMOKE, point, 4, 0.35, 0.025);
                }
            }
            return true;
        });
    }
}
