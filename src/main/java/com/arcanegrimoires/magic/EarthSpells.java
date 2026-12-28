package com.arcanegrimoires.magic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class EarthSpells {
    private static final BlockParticleOption SHARDS = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.TUFF.defaultBlockState());

    private EarthSpells() {}

    public static void shale(Cast c) {
        Vec3 start = c.player.position().add(c.forward.scale(0.85));
        c.particles(SHARDS, start, 26, 0.36, 0.105);
        c.sound(SoundEvents.DEEPSLATE_BREAK, start, 1, 0.8F);
        c.later(6, age -> {
            Vec3 rock = start.add(0, 0.19 * age, 0);
            c.particles(SHARDS, rock, 15, 0.25, 0.015);
            if (age == 5) {
                c.projectile(rock, c.aimFrom(rock, 24), 1.32, 24, 0.43, false, hit -> {
                    c.damage(hit, 10);
                    MagicRuntime.pin(c.player, hit, 15);
                    c.push(hit, c.look.scale(0.63).add(0, 0.27, 0));
                }, pos -> c.particles(SHARDS, pos, 12, 0.29, 0.037));
            }
            return true;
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

    public static void spikes(Cast c) {
        Vec3 feet = c.player.position();
        c.later(36, age -> {
            if (age % 3 == 0) {
                Vec3 center = c.ground(feet.add(c.forward.scale(1.8 + age * 0.45)));
                for (int dy = 0; dy < 7; dy++) {
                    c.particles(SHARDS, center.add(0, dy * 0.33, 0), 7 - dy, 0.27, 0.084);
                }
                c.sound(SoundEvents.POINTED_DRIPSTONE_LAND, center, 0.7F, 0.75F);
                c.enemies(center.add(0, 0.75, 0), 1.7).forEach(hit -> {
                    c.damage(hit, 11);
                    c.push(hit, new Vec3(0, 0.44, 0));
                });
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
        Vec3 center = c.aimGround(29);
        c.ring(center, 4.5, 39, 0);
        c.later(24, age -> {
            double height = 15 * (1 - (age / 23.0) * (age / 23.0));
            Vec3 head = center.add(0, height, 0);
            for (int i = -4; i <= 4; i++) {
                c.particles(SHARDS, head.add(c.right.scale(i * 0.48)), 10, 0.28, 0.02);
            }
            for (int y = 1; y <= 8; y++) {
                c.particles(SHARDS, head.add(0, y * 0.39, 0), 5, 0.12, 0.01);
            }
            if (age == 23) {
                c.sound(SoundEvents.GENERIC_EXPLODE.value(), center, 1.5F, 0.56F);
                c.particles(SHARDS, center, 100, 1.7, 0.18);
                c.ring(center, 5, 48, 0);
                c.enemies(center, 5).forEach(hit -> {
                    c.damage(hit, 25);
                    c.push(hit, new Vec3(0, 0.5, 0));
                });
            }
            return true;
        });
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
