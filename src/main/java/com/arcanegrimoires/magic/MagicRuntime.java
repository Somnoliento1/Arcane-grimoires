package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ArcaneVisuals.WindEffect;

import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.ritual.Rituals;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntPredicate;

public final class MagicRuntime {
    private enum Mark { PRESSURE_ARMOR, PINNED, GRANITE }

    private record Job(ServerPlayer owner, long start, int duration, IntPredicate step, Runnable finish, boolean pauseWhenFrozen) {}

    private static final class WorldMagic {
        final List<Job> jobs = new ArrayList<>();
        final Map<UUID, Map<Mark, Long>> marks = new HashMap<>();
        final Map<UUID, WindSpells.Steps> windSteps = new HashMap<>();
        final Map<UUID, Long> lastCast = new HashMap<>();
    }

    private static final Map<ServerLevel, WorldMagic> WORLDS = new IdentityHashMap<>();

    private MagicRuntime() {}

    private static WorldMagic world(ServerLevel level) {
        return WORLDS.computeIfAbsent(level, ignored -> new WorldMagic());
    }

    public static void schedule(ServerPlayer player, int ticks, IntPredicate job) {
        schedule(player, ticks, job, () -> {});
    }

    public static void schedule(ServerPlayer player, int ticks, IntPredicate job, Runnable finish) {
        schedule(player, ticks, job, finish, true);
    }

    static void schedule(ServerPlayer player, int ticks, IntPredicate job, Runnable finish, boolean pauseWhenFrozen) {
        var level = player.serverLevel();
        world(level).jobs.add(new Job(player, level.getGameTime() + 1, ticks, job, finish, pauseWhenFrozen));
    }

    static void scheduleWorld(ServerLevel level, int ticks, IntPredicate job) {
        scheduleWorld(level, ticks, job, () -> {});
    }

    public static void scheduleWorld(ServerLevel level, int ticks, IntPredicate job, Runnable finish) {
        world(level).jobs.add(new Job(null, level.getGameTime() + 1, ticks, job, finish, false));
    }

    public static boolean beginCast(ServerPlayer player) {
        var level = player.serverLevel();
        long now = level.getGameTime();
        Long last = world(level).lastCast.putIfAbsent(player.getUUID(), now);
        if (last != null && now - last < 4) {
            return false;
        }
        world(level).lastCast.put(player.getUUID(), now);
        return true;
    }

    public static void tickWorld(ServerLevel level) {
        Chronostasis.tick(level);
        WaterShell.tickWorld(level);
        MistCurtain.tick(level);
        Pillars.tick(level);
        SpellEffects.tick(level);
        ElementalCombos.tick(level);
        StaticCharge.tick(level);
        TerrainLeases.of(level).restoreDue(level, false);
        var effects = WORLDS.get(level);
        if (effects == null) {
            return;
        }
        long now = level.getGameTime();
        effects.windSteps.entrySet().removeIf(entry -> {
            var player = level.getPlayerByUUID(entry.getKey());
            return player == null || !player.isAlive() || !entry.getValue().keepSafe(player, now);
        });
        List<Job> due = new ArrayList<>(effects.jobs);
        effects.jobs.clear();
        for (Job job : due) {
            long age = now - job.start;
            if (job.pauseWhenFrozen && !job.owner.isRemoved() && job.owner.level() == level
                    && SpellEffects.has(job.owner, SpellEffects.Mark.FROZEN)) {
                effects.jobs.add(new Job(job.owner, job.start + 1, job.duration, job.step, job.finish, true));
                continue;
            }
            if (age >= job.duration || job.owner != null
                    && (job.owner.hasDisconnected() || !job.owner.isAlive() || job.owner.level() != level)) {
                job.finish.run();
                continue;
            }
            if (age < 0 || job.step.test((int) age)) {
                effects.jobs.add(job);
            } else {
                job.finish.run();
            }
        }

        if (now % 20 == 0) {
            effects.marks.values().removeIf(marks -> {
                marks.values().removeIf(end -> end <= now);
                return marks.isEmpty();
            });
            effects.lastCast.values().removeIf(last -> now - last > 100);
        }
    }

    public static void temporaryBlock(ServerLevel level, BlockPos pos, BlockState state, int duration) {
        lease(level, pos, state, duration, false);
    }

    public static boolean isSurfTrail(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.is(net.minecraft.world.level.block.Blocks.WATER) &&
                TerrainLeases.of(level).contains(pos,state);
    }

    public static boolean allowBlockBreak(ServerLevel level, BlockPos pos, BlockState current) {
        var leases = TerrainLeases.of(level);
        return !leases.breakThawingWall(level, pos, current) && !leases.contains(pos, current);
    }

    public static void frost(ServerLevel level, BlockPos pos, int duration) {
        if (level.hasChunkAt(pos)) {
            BlockState current = level.getBlockState(pos);
            if (current.isAir() || current.is(Blocks.WATER) && current.getFluidState().isSource()) {
                lease(level, pos, Blocks.PACKED_ICE.defaultBlockState(), duration, true);
            }
        }
    }

    public static void slice(ServerLevel level, BlockPos pos, int duration) {
        if (level.hasChunkAt(pos)) {
            BlockState current = level.getBlockState(pos);
            if (current.is(BlockTags.BASE_STONE_OVERWORLD) || current.is(BlockTags.DIRT)
                    || current.is(BlockTags.SAND) || current.is(BlockTags.LOGS)) {
                lease(level, pos, Blocks.AIR.defaultBlockState(), duration, true);
            }
        }
    }

    private static void lease(ServerLevel level, BlockPos pos, BlockState state, int duration, boolean replace) {
        TerrainLeases.of(level).replace(level, pos, state, duration, replace);
    }

    public static void stop(MinecraftServer server) {
        server.getAllLevels().forEach(Chronostasis::stop);
        server.getAllLevels().forEach(TemporalLoop::stop);
        server.getAllLevels().forEach(BubblePrison::stop);
        server.getAllLevels().forEach(RaisedGround::stop);
        server.getAllLevels().forEach(Plunge::stop);
        server.getAllLevels().forEach(GravityCollapse::stop);
        server.getAllLevels().forEach(Imbue::stop);
        server.getAllLevels().forEach(WaterShell::stop);
        server.getAllLevels().forEach(MistCurtain::stop);
        server.getAllLevels().forEach(level -> TerrainLeases.of(level).restoreDue(level, true));
        WORLDS.forEach((level, effects) -> {
            if (level.getServer() == server) {
                effects.jobs.forEach(job -> job.finish.run());
            }
        });
        WORLDS.keySet().removeIf(level -> level.getServer() == server);
        RealityRift.stop();
        SpellEffects.stop(server);
        Pillars.stop(server);
        ElementalCombos.stop(server);
        StaticCharge.stop(server);
    }

    public static void clearPlayerEffects(ServerPlayer player) {
        ThornBeast.clear(player);
        EdenGarden.cancel(player);
        RealityRift.clear(player);
        WaterShell.clear(player);
        MistCurtain.clearOwner(player);
        SurfMagic.cancel(player);
        LeviathanDeluge.cancelInvocation(player);
        SteelSpells.stop(player);
        StoneOrbit.stop(player);
        GravityWell.stop(player);
        Imbue.stop(player);
        GravityCollapse.stop(player);
        StoneHammer.stop(player);
        TectonicPrison.stop(player);
        TerracottaColossus.dismiss(player);
        Pillars.clear(player);
        LightningSpells.stop(player);
        StaticCharge.clear(player);
        SpellEffects.clear(player);
        ElementalCombos.clear(player);
        WORLDS.values().forEach(data -> {
            data.marks.remove(player.getUUID());
            data.windSteps.remove(player.getUUID());
        });
    }

    private static void mark(LivingEntity entity, Mark mark, int duration) {
        if (entity.level() instanceof ServerLevel level) {
            world(level).marks.computeIfAbsent(entity.getUUID(), ignored -> new java.util.EnumMap<>(Mark.class))
                    .put(mark, level.getGameTime() + duration);
        }
    }

    private static boolean marked(LivingEntity entity, Mark mark) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return false;
        }
        var effects = WORLDS.get(level);
        var marks = effects == null ? null : effects.marks.get(entity.getUUID());
        return marks != null && marks.getOrDefault(mark, 0L) > level.getGameTime();
    }

    public static void pressureArmor(ServerPlayer player, int duration) { mark(player, Mark.PRESSURE_ARMOR, duration); }
    public static void granite(ServerPlayer player, int duration) { mark(player, Mark.GRANITE, duration); }
    static void grantWindJump(ServerPlayer player) {
        var level = player.serverLevel();
        world(level).windSteps.put(player.getUUID(), new WindSpells.Steps(level.getGameTime()));
    }

    public static void windJump(ServerPlayer player) {
        if (player.onGround() || player.getAbilities().flying || player.isPassenger() || player.isInWater()) return;
        var level = player.serverLevel();
        var effects = WORLDS.get(level);
        var steps = effects == null ? null : effects.windSteps.get(player.getUUID());
        if (steps == null || !steps.spend(level.getGameTime())) return;
        player.setDeltaMovement(WindSpells.jumpVelocity(player.getYRot()));
        player.hurtMarked = true;
        player.resetFallDistance();
        ArcaneVisuals.wind(player, WindEffect.JUMP, player.position(), Vec3.ZERO);
        schedule(player, 6, age -> {
            if (player.onGround() || player.isPassenger() || player.isInWater()) return false;
            if (age % 2 == 0) {
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.GUST, player.xo,
                        player.yo + .18, player.zo, 1, .08, .04, .08, .01);
            }
            return true;
        });
        player.serverLevel().sendParticles(net.minecraft.core.particles.ParticleTypes.GUST, player.getX(),
                player.getY(), player.getZ(), 3, 0.3, 0.03, 0.3, 0.01);
    }

    public static double adjustKnockback(LivingEntity entity, double strength) {
        return marked(entity, Mark.GRANITE) ? strength * 0.12 : strength;
    }

    public static void pin(ServerPlayer owner, LivingEntity target, int duration) {
        if (target.level() instanceof ServerLevel level) {
            world(level).marks.computeIfAbsent(target.getUUID(), ignored -> new java.util.EnumMap<>(Mark.class))
                    .merge(Mark.PINNED, level.getGameTime() + duration, Math::max);
        }
        schedule(owner, duration, age -> {
            if (!SpellEffects.validTarget(owner, target)) {
                return false;
            }
            Vec3 delta = target.getDeltaMovement();
            target.setDeltaMovement(0, Math.min(0, delta.y), 0);
            // A mob that was walking keeps its last step while its goals are stopped, and would creep on.
            target.xxa = target.zza = 0;
            return true;
        });
    }

    /** Only holds the target's actions; whoever restrains it decides where it stands and for how long. */
    static void restrain(LivingEntity target, int duration) {
        if (target.level() instanceof ServerLevel level) {
            world(level).marks.computeIfAbsent(target.getUUID(), ignored -> new java.util.EnumMap<>(Mark.class))
                    .merge(Mark.PINNED, level.getGameTime() + duration, Math::max);
        }
    }

    public static boolean actionsBlocked(LivingEntity entity) {
        return entity instanceof ServerPlayer player && (MalakorDomain.stunned(player) || MalakorDomain.ambushed(player) || com.arcanegrimoires.duel.ScribeClash.holds(player) || Chronostasis.invoking(player) || EdenGarden.invoking(player) || IceAge.channeling(player)
                        || RealityRift.invoking(player) || PlasmaStorm.invoking(player) || Imbue.striking(player) || GravityCollapse.casting(player))
                || SpellEffects.has(entity, SpellEffects.Mark.ROOT_GRIP) || marked(entity, Mark.PINNED) || SpellEffects.frozenBeforeAction(entity)
                || SpellEffects.has(entity, SpellEffects.Mark.MAGMA_STUN) || BubblePrison.suspended(entity)
                // A net roots a player but leaves the hands free.
                || !(entity instanceof net.minecraft.world.entity.player.Player) && SpellEffects.has(entity, SpellEffects.Mark.NETTED);
    }

    public static float adjustDamage(LivingEntity entity, DamageSource source, float amount) {
        amount = SpellEffects.critical(source, amount);
        TwinBlades.recordHit(entity, source, amount);
        if (source.is(DamageTypeTags.IS_PROJECTILE) && marked(entity, Mark.PRESSURE_ARMOR)) {
            if (amount > 0 && entity instanceof ServerPlayer player) {
                Vec3 center = player.getBoundingBox().getCenter();
                Vec3 normal = source.getDirectEntity() == null ? player.getLookAngle()
                        : source.getDirectEntity().position().subtract(center).normalize();
                ArcaneVisuals.wind(player, WindEffect.DEFLECT, center.add(normal.scale(.52)), normal);
            }
            return amount * 0.2F;
        }
        return amount;
    }

    public static float effectiveArmor(DamageSource source, float armor) { return SteelDamage.effectiveArmor(source, armor); }

    public static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
        if (DomainParty.friendly(entity,source.getEntity()) || DomainParty.friendly(entity,source.getDirectEntity())) return false;
        // Resolve the channel cost even if the ultimate just granted cinematic immunity.
        if (source.is(com.arcanegrimoires.net.UltimateChannel.BACKLASH)) return true;
        var direct = source.getDirectEntity();
        var attacker = source.getEntity();
        if (SpellEffects.frozenBeforeAction(direct) || attacker != direct && SpellEffects.frozenBeforeAction(attacker)
                || BubblePrison.suspended(direct) || BubblePrison.suspended(attacker) || TectonicPrison.shields(entity, source)) {
            return false;
        }
        return !(source.is(DamageTypeTags.IS_FALL) && (ThornBeast.leaping(entity)
                        || SpellEffects.has(entity, SpellEffects.Mark.NOVA_FALL)
                        || SpellEffects.has(entity, SpellEffects.Mark.GRAVITY_FALL)
                        || SpellEffects.has(entity, SpellEffects.Mark.FORESIGHT_FALL)
                        || SpellEffects.has(entity, SpellEffects.Mark.LANCE_FALL)
                        || SpellEffects.has(entity, SpellEffects.Mark.DELUGE_FALL)))
                && !(source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile projectile
                        && projectile.getTags().contains(SpellEffects.REDIRECTED_PROJECTILE)
                        && projectile.getOwner() instanceof ServerPlayer caster && !SpellEffects.validTarget(caster, entity))
                && !(entity instanceof ServerPlayer player && (Rituals.locked(player) || Chronostasis.invoking(player)
                        || LeviathanDeluge.cinematic(player) || EdenGarden.invoking(player) || IceAge.channeling(player)
                        || RealityRift.invoking(player) || PlasmaStorm.invoking(player) || Imbue.striking(player) || GravityCollapse.casting(player))
                        && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))
                && !Chronostasis.deferDamage(entity, source, amount)
                && SpellEffects.allowDamage(entity, source, amount);
    }

    public static void afterDeath(LivingEntity entity, DamageSource source) {
        BubblePrison.died(entity);
        StaticCharge.clear(entity);
        RaisedGround.died(entity);
        Plunge.died(entity);
        GravityCollapse.died(entity);
        if (!(source.getEntity() instanceof ServerPlayer player) || !SpellEffects.canHarm(player, entity)) {
            return;
        }
        if (PhoenixMantle.active(player) && entity.isOnFire()) {
            player.heal(4);
        }
        if (!(entity instanceof net.minecraft.world.entity.monster.Enemy || entity instanceof ServerPlayer)) { return; }
        var progression = GrimoireHolder.of(player);
        if (progression.assigned() && !progression.binding) {
            progression.award(4);
            com.arcanegrimoires.charm.Charms.reap(player, entity);
            Cast.felled(player, entity);
            ArcaneNetwork.send(player);
        }
    }
}


