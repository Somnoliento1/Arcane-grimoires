package com.arcanegrimoires.mob;

import com.arcanegrimoires.magic.SpellEffects;
import com.arcanegrimoires.mob.HornedYetiEntity.Move;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** The leaping slam, the horn charge and the grab. One goal, so they exclude each other and the plain sweep. */
final class HornedYetiMoves extends Goal {
    /** Ticks the renderer takes to blend into a new clip. */
    private static final int BLEND = 2;
    private static final int REST = 50;

    private static final int LEAP_WINDUP = 12;
    private static final double LEAP_SPEED = .95;
    private static final int LEAP_LIMIT = 80;
    private static final int SLAM_TICKS = 26;
    private static final double SLAM_RADIUS = 6;

    private static final int CHARGE_WINDUP = 22;
    private static final int CHARGE_LOCK = 16;
    private static final int CHARGE_TICKS = 34;
    /** Matches the foot speed of the charge clip. */
    private static final double CHARGE_SPEED = .45;
    private static final int SKID_TICKS = 20;
    private static final int CRASH_TICKS = 50;

    private static final int GRAB_FIRST_TICK = 11;
    private static final int GRAB_LAST_TICK = 14;
    private static final double GRAB_REACH = 4.7;
    private static final int RELEASE_TICK = 34 + BLEND;
    private static final int THROW_TICKS = 50;
    private static final int MISS_TICKS = 14;
    /** Damage that makes the yeti drop whoever it holds. */
    private static final float DROP_DAMAGE = 15;

    private final HornedYetiEntity yeti;
    private final Set<LivingEntity> struck = new HashSet<>();
    private int nextMove, nextLeap, nextCharge, nextGrab;
    private Move chosen = Move.NONE;
    private LivingEntity target;
    private int tick;
    private float facing;
    private Vec3 course = Vec3.ZERO;
    private int airTicks;
    private boolean landed;
    private float painWhileHolding;

    HornedYetiMoves(HornedYetiEntity yeti) {
        this.yeti = yeti;
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public boolean canUse() {
        LivingEntity candidate = yeti.getTarget();
        if (candidate == null || !candidate.isAlive() || yeti.tickCount < nextMove || yeti.isSweeping() || !yeti.onGround()
                || yeti.isInWater() || !SpellEffects.canAttack(yeti) || !yeti.getSensing().hasLineOfSight(candidate)) return false;
        double distance = yeti.position().subtract(candidate.position()).horizontalDistance();
        double rise = candidate.getY() - yeti.getY();
        chosen = Move.NONE;
        int options = 0;
        if (yeti.tickCount >= nextGrab && distance < GRAB_REACH && Math.abs(rise) < 2 && canHold(candidate)
                && yeti.getRandom().nextInt(++options) == 0) chosen = Move.GRAB;
        if (yeti.tickCount >= nextLeap && distance > 5 && distance < 15 && rise > -6 && rise < 3.5
                && yeti.getRandom().nextInt(++options) == 0) chosen = Move.LEAP;
        if (yeti.tickCount >= nextCharge && distance > 6 && distance < 18 && Math.abs(rise) < 1.5
                && yeti.getRandom().nextInt(++options) == 0) chosen = Move.CHARGE_START;
        if (chosen == Move.NONE || yeti.getRandom().nextInt(6) != 0) return false;
        target = candidate;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        return yeti.move() != Move.NONE && SpellEffects.canAttack(yeti);
    }

    @Override
    public void start() {
        yeti.getNavigation().stop();
        facing = yeti.yBodyRot;
        painWhileHolding = 0;
        struck.clear();
        switch (chosen) {
            case GRAB -> yeti.playSound(SoundEvents.POLAR_BEAR_WARNING, 1.6F, .75F);
            case LEAP -> yeti.playSound(SoundEvents.RAVAGER_ROAR, 1.4F, .8F);
            default -> yeti.playSound(SoundEvents.RAVAGER_ROAR, 1.6F, .6F);
        }
        enter(chosen);
    }

    @Override
    public void stop() {
        yeti.ejectPassengers();
        yeti.setMove(Move.NONE);
        int now = yeti.tickCount;
        nextMove = now + REST;
        switch (chosen) {
            case GRAB -> nextGrab = now + 200;
            case LEAP -> nextLeap = now + 140;
            default -> nextCharge = now + 180;
        }
        target = null;
        struck.clear();
    }

    private void enter(Move move) {
        yeti.setMove(move);
        tick = 0;
    }

    @Override
    public void tick() {
        tick++;
        switch (yeti.move()) {
            case LEAP -> leap();
            case SLAM -> slam();
            case CHARGE_START -> chargeStart();
            case CHARGE -> charge();
            case SKID -> {
                double glide = CHARGE_SPEED * Math.max(0, 1 - tick / 7.0);
                if (yeti.overDrop(yeti.position().add(course.scale(2)))) drive(Vec3.ZERO);
                else if (glide > 0) drive(course.scale(glide));
                finishAfter(SKID_TICKS);
            }
            case CRASH -> finishAfter(CRASH_TICKS);
            case GRAB -> grab();
            case THROW -> hold();
            case MISS -> finishAfter(MISS_TICKS);
            case NONE -> { }
        }
        yeti.setYRot(facing);
        yeti.setYBodyRot(facing);
        yeti.setYHeadRot(facing);
    }

    private void finishAfter(int ticks) {
        if (tick >= ticks) yeti.setMove(Move.NONE);
    }

    private void face(float maxTurn) {
        Vec3 way = target.position().subtract(yeti.position());
        facing = Mth.approachDegrees(facing, (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90, maxTurn);
    }

    private Vec3 front() {
        return Vec3.directionFromRotation(0, facing);
    }

    private void drive(Vec3 velocity) {
        yeti.setDeltaMovement(velocity.x, yeti.getDeltaMovement().y, velocity.z);
    }

    private boolean strike(LivingEntity hit, float damage) {
        return hit.hurt(yeti.damageSources().mobAttack(yeti), damage);
    }

    private static void launch(LivingEntity hit, Vec3 velocity) {
        hit.setDeltaMovement(velocity);
        hit.hasImpulse = true;
        // Also tells a player's own client, which otherwise decides its movement.
        hit.hurtMarked = true;
    }

    // ---- Leaping slam

    private void leap() {
        if (tick < LEAP_WINDUP) {
            face(12);
            return;
        }
        if (tick == LEAP_WINDUP) {
            Vec3 way = target.position().subtract(yeti.position());
            airTicks = airTime(way.y);
            // Land with the fists on the target rather than the belly.
            double distance = Mth.clamp(way.horizontalDistance() - 2, 1, 14);
            Vec3 heading = way.multiply(1, 0, 1).normalize();
            while (distance > 1 && yeti.overDrop(yeti.position().add(heading.scale(distance + 1.5)))) distance--;
            course = heading.scale(distance / airTicks);
            facing = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90;
            yeti.setDeltaMovement(course.x, LEAP_SPEED, course.z);
            yeti.hasImpulse = true;
            yeti.playSound(SoundEvents.GOAT_LONG_JUMP, 2, .5F);
            burst(1.5, 24);
            landed = false;
            return;
        }
        drive(course);
        yeti.resetFallDistance();
        int flown = tick - LEAP_WINDUP;
        // Swing down early enough that the blended clip reaches the ground with the body.
        boolean down = flown > 2 && yeti.onGround();
        if (down || flown >= airTicks - 3 - BLEND || flown > LEAP_LIMIT) {
            enter(Move.SLAM);
            if (down) impact();
        }
    }

    private static int airTime(double rise) {
        double y = 0, speed = LEAP_SPEED;
        int ticks = 0;
        while (ticks < LEAP_LIMIT) {
            y += speed;
            speed = (speed - .08) * .98;
            ticks++;
            if (speed < 0 && y <= rise) break;
        }
        return ticks;
    }

    private void slam() {
        if (landed) {
            finishAfter(SLAM_TICKS);
            return;
        }
        yeti.resetFallDistance();
        if (yeti.onGround() || yeti.isInWater()) impact();
        else if (tick > LEAP_LIMIT) yeti.setMove(Move.NONE);
        else drive(course);
    }

    private void impact() {
        landed = true;
        // Count the recovery from the landing, not from the start of the swing.
        tick = 0;
        drive(Vec3.ZERO);
        yeti.playSound(SoundEvents.GENERIC_EXPLODE.value(), 1.6F, .7F);
        yeti.playSound(SoundEvents.RAVAGER_STEP, 2, .5F);
        burst(SLAM_RADIUS * .6, 70);
        burst(SLAM_RADIUS, 90);
        Vec3 centre = yeti.position().add(front().scale(1.5));
        for (LivingEntity hit : yeti.victims(yeti.getBoundingBox().inflate(SLAM_RADIUS, 1, SLAM_RADIUS), target)) {
            Vec3 away = hit.position().subtract(centre).multiply(1, 0, 1);
            double distance = away.length();
            // The shockwave runs along the ground: jumping over it works.
            if (distance > SLAM_RADIUS || hit.getY() - yeti.getY() > 1 || !yeti.hasLineOfSight(hit)) continue;
            double force = 1 - distance / SLAM_RADIUS * .6;
            if (strike(hit, (float) (18 * force))) launch(hit, away.normalize().scale(.9 * force).add(0, .55 * force + .1, 0));
        }
    }

    private void burst(double radius, int count) {
        if (!(yeti.level() instanceof ServerLevel level)) return;
        BlockPos below = yeti.getOnPos();
        BlockState ground = level.getBlockState(below);
        for (int i = 0; i < count; i++) {
            double angle = Mth.TWO_PI * i / count;
            double x = yeti.getX() + Math.cos(angle) * radius, z = yeti.getZ() + Math.sin(angle) * radius;
            if (!ground.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground),
                    x, yeti.getY() + .15, z, 2, .3, .1, .3, .15);
            if (i % 5 == 0) level.sendParticles(ParticleTypes.POOF, x, yeti.getY() + .2, z, 1, .2, .1, .2, .03);
        }
    }

    // ---- Horn charge

    private void chargeStart() {
        // The course locks before the run starts, which leaves time to step aside.
        if (tick <= CHARGE_LOCK) face(14);
        if (tick == 7 || tick == 14) yeti.playSound(SoundEvents.RAVAGER_STEP, 1.2F, .9F);
        if (tick < CHARGE_WINDUP) return;
        course = front();
        yeti.playSound(SoundEvents.RAVAGER_ATTACK, 1.6F, .7F);
        enter(Move.CHARGE);
    }

    private void charge() {
        if (tick > 2 && yeti.horizontalCollision) {
            yeti.playSound(SoundEvents.RAVAGER_STUNNED, 1.8F, .7F);
            yeti.playSound(SoundEvents.GOAT_RAM_IMPACT, 2, .5F);
            burst(1.8, 24);
            // Bounce off the wall.
            drive(course.scale(-.35));
            enter(Move.CRASH);
            return;
        }
        if (yeti.overDrop(yeti.position().add(course.scale(3)))) {
            drive(Vec3.ZERO);
            enter(Move.SKID);
            return;
        }
        drive(course.scale(CHARGE_SPEED));
        yeti.resetFallDistance();
        if (tick % 5 == 0) {
            yeti.playSound(SoundEvents.RAVAGER_STEP, 1.4F, .7F);
            burst(1.2, 8);
        }
        for (LivingEntity hit : yeti.victims(yeti.getBoundingBox().inflate(.3, 0, .3).move(course.scale(1.4)), target)) {
            if (!struck.add(hit) || !strike(hit, 16)) continue;
            yeti.playSound(SoundEvents.GOAT_RAM_IMPACT, 2, .7F);
            Vec3 aside = hit.position().subtract(yeti.position()).multiply(1, 0, 1).normalize();
            launch(hit, course.scale(1.3).add(aside.scale(.4)).add(0, .65, 0));
        }
        boolean passed = target.position().subtract(yeti.position()).dot(course) < -3;
        if (tick >= CHARGE_TICKS || passed || struck.contains(target)) enter(Move.SKID);
    }

    // ---- Grab and throw

    private boolean canHold(LivingEntity candidate) {
        return candidate.getBbWidth() <= 1 && candidate.getBbHeight() <= 2.3F && !candidate.isPassenger() && !candidate.isVehicle();
    }

    private void grab() {
        if (tick < GRAB_FIRST_TICK) {
            face(10);
            return;
        }
        Vec3 way = target.position().subtract(yeti.position());
        double distance = way.horizontalDistance();
        boolean inHand = distance < GRAB_REACH && Math.abs(way.y) < 2.5
                && way.multiply(1, 0, 1).normalize().dot(front()) > .6;
        if (inHand && target.isAlive() && canHold(target) && yeti.hasLineOfSight(target) && strike(target, 4)
                && target.isAlive() && target.startRiding(yeti, true)) {
            yeti.playSound(SoundEvents.PLAYER_ATTACK_STRONG, 1.4F, .6F);
            enter(Move.THROW);
        } else if (tick >= GRAB_LAST_TICK) {
            enter(Move.MISS);
        }
    }

    void hurtWhileActing(float damage) {
        if (yeti.move() == Move.THROW && yeti.isVehicle()) painWhileHolding += damage;
    }

    /** The game never lets a rider aim at its own mount, so each swing of a held player counts as a hit. */
    private void struggle(Player player) {
        if (player.swingTime == 1) yeti.hurt(yeti.damageSources().playerAttack(player),
                (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE));
    }

    private void hold() {
        if (tick < RELEASE_TICK) {
            if (target instanceof Player player && yeti.hasPassenger(player)) struggle(player);
            if (!yeti.hasPassenger(target) || painWhileHolding >= DROP_DAMAGE) {
                yeti.ejectPassengers();
                yeti.playSound(SoundEvents.POLAR_BEAR_HURT, 1.6F, .6F);
                enter(Move.MISS);
                return;
            }
            // Replaces the "press shift to dismount" hint, which would be false here.
            if (tick == 3 && target instanceof Player player) player.displayClientMessage(
                    Component.translatable("message.arcane_grimoires.yeti_grab"), true);
            if (tick == 12) yeti.playSound(SoundEvents.RAVAGER_ROAR, 1.6F, .7F);
            return;
        }
        if (tick == RELEASE_TICK) {
            LivingEntity thrown = target;
            thrown.stopRiding();
            yeti.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.6F, .5F);
            strike(thrown, 8);
        }
        // One tick later: a player's client discards any push it receives while it still counts as held.
        if (tick == RELEASE_TICK + 1) launch(target, front().scale(1.7).add(0, .6, 0));
        finishAfter(THROW_TICKS);
    }
}
