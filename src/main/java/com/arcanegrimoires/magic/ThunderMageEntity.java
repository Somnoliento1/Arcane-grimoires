package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.CrimsonCue;
import com.arcanegrimoires.net.MageCue;
import com.arcanegrimoires.net.MageCue.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Relámpago Carmesí: fragile and never where he was. He leaves a discharge behind and shoots from the other side. */
public final class ThunderMageEntity extends ElementalMageEntity {
    public static final int BOLT = 0, STORM = 1, BLINK = 2;
    public static final float BOLT_DAMAGE = 8, STORM_DAMAGE = 6, BLINK_DAMAGE = 4;
    public static final double BOLT_RANGE = 24, STORM_RADIUS = 1.7, BLINK_RADIUS = 2.8;
    static final List<Technique> TECHNIQUES = List.of(new Technique("bolt", 32, 50),
            new Technique("storm", 50, 130),
            new Technique("blink", 16, 70));
    /** Ticks of the clips, the same as in blender/mages.py. */
    private static final int AIM = 5, LOCK = 13, SHOT = 18, VANISH = 5;
    private static final int[] CALLS = {10, 20, 30};
    private static final int BOLT_FALL = 17;
    private Vec3 mark = Vec3.ZERO;

    public ThunderMageEntity(EntityType<? extends ThunderMageEntity> type, Level level) {
        super(type, level, "crimson_lightning", TECHNIQUES);
    }

    public static AttributeSupplier.Builder createAttributes() { return attributes(38, .32); }

    /** Thunderstorms take him, by day too, to the places where the first corrupted mage lives. */
    public static boolean spawnWithStorm(EntityType<ThunderMageEntity> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        if (natural(reason)) {
            boolean storm = level.getLevel().isThundering();
            if (!storm && !level.getBiome(pos).is(biomes("thunder_mage"))) { return false; }
            if (storm) { return level.getLevel().dimension() == Level.OVERWORLD && Monster.checkMonsterSpawnRules(type, level, reason, pos, random); }
        }
        return spawnAtNight(type, level, reason, pos, random);
    }

    @Override protected double near() { return 7; }
    @Override protected double far() { return 20; }
    @Override protected int locked(int technique) { return technique == BOLT ? LOCK : technique == STORM ? 40 : 0; }

    @Override
    protected double eagerness(int technique, LivingEntity target, double distance) {
        return switch (technique) {
            case BLINK -> distance < 5.5 ? 10 : hurtTime > 0 ? 7 : -1;
            case STORM -> distance > 3 ? 6 : -1;
            default -> distance > 3 ? 5 : 2;
        };
    }

    @Override
    protected void act(ServerLevel level, int technique, int tick) {
        switch (technique) {
            case BOLT -> {
                if (tick == AIM) { playSound(SoundEvents.TRIDENT_THUNDER.value(), .35F, 1.9F); }
                if (tick >= AIM && tick <= LOCK) {
                    mark = victim.getBoundingBox().getCenter();
                    if (tick % 2 == 1) { MageCue.show(this, Kind.AIM, 0, Vec3.ZERO, mark, SHOT - tick); }
                }
                if (tick == SHOT) { discharge(); }
            }
            case STORM -> { for (int call : CALLS) { if (tick == call) { call(level); } } }
            default -> { if (tick == VANISH) { blink(level); } }
        }
    }

    private void discharge() {
        var cast = cast();
        Vec3 hand = beside(1, .25, 1.6), way = mark.subtract(hand).normalize();
        Vec3 end = cast.clip(hand, hand.add(way.scale(BOLT_RANGE)));
        for (var hit : cast.hits(hand, end, .4)) {
            if (cast.damage(hit, BOLT_DAMAGE)) { cast.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, 25, 1); }
        }
        MageCue.show(this, Kind.DISCHARGE, 0, hand, end, 0);
        cast.sound(SoundEvents.TRIDENT_THUNDER.value(), hand, 1.2F, 1.5F);
        cast.sound(SoundEvents.FIREWORK_ROCKET_BLAST, end, .8F, 1.4F);
    }

    /** The first bolt falls where his victim is; the others, where it is running to. */
    private void call(ServerLevel level) {
        var cast = cast();
        Vec3 ground = cast.ground(ahead(BOLT_FALL * .45));
        MageCue.show(level, ground, new CrimsonCue(CrimsonCue.Kind.BOLT, getId(), cast.visualSequence, ground, Vec3.ZERO,
                (int) (STORM_RADIUS * 100), BOLT_FALL, CrimsonCue.STORM_BOLT));
        cast.sound(SoundEvents.AMETHYST_BLOCK_RESONATE, ground, 1.2F, 1.6F);
        MagicRuntime.scheduleWorld(level, BOLT_FALL, age -> {
            if (age < BOLT_FALL - 1) { return true; }
            for (var hit : cast.enemies(ground, STORM_RADIUS)) { cast.damage(hit, STORM_DAMAGE); }
            cast.sound(SoundEvents.LIGHTNING_BOLT_IMPACT, ground, 1, 1.3F);
            return false;
        });
    }

    private void blink(ServerLevel level) {
        var cast = cast();
        Vec3 from = position(), to = refuge(level, cast);
        for (var hit : cast.enemies(from.add(0, .8, 0), BLINK_RADIUS)) {
            Vec3 out = hit.position().subtract(from).multiply(1, 0, 1);
            if (cast.damage(hit, BLINK_DAMAGE)) { cast.push(hit, (out.lengthSqr() < .01 ? facing() : out.normalize()).scale(.45)); }
        }
        cast.sound(SoundEvents.TRIDENT_THUNDER.value(), from, .8F, 1.8F);
        if (to == null) { return; }
        teleportTo(to.x, to.y, to.z);
        Vec3 back = victim.position().subtract(to);
        float yaw = (float) Math.toDegrees(Math.atan2(-back.x, back.z));
        setYRot(yaw);
        setYBodyRot(yaw);
        setYHeadRot(yaw);
        MageCue.show(level, from, new CrimsonCue(CrimsonCue.Kind.BLINK, getId(), cast.visualSequence, from, to, 0, 0, 0));
        cast.sound(SoundEvents.ENDERMAN_TELEPORT, to, .7F, 1.7F);
    }

    /** Free ground around his victim, far enough and with a clear shot. */
    private Vec3 refuge(ServerLevel level, Cast cast) {
        Vec3 center = victim.position();
        double angle = Math.atan2(getZ() - center.z, getX() - center.x);
        for (int i = 0; i < 24; i++) {
            double turn = angle + (random.nextBoolean() ? 1 : -1) * Mth.nextDouble(random, .7, 2.6), far = Mth.nextDouble(random, 8, 12);
            Vec3 over = center.add(Math.cos(turn) * far, 4, Math.sin(turn) * far);
            var floor = level.clip(new ClipContext(over, over.add(0, -9, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
            if (floor.getType() == HitResult.Type.MISS || !level.getFluidState(floor.getBlockPos()).isEmpty()) { continue; }
            Vec3 at = floor.getLocation().add(0, .01, 0), eyes = at.add(0, getEyeHeight(), 0);
            if (floor.isInside() || !cast.canPlace(this, at) || cast.clip(eyes, victim.getEyePosition()).distanceToSqr(victim.getEyePosition()) > .01) { continue; }
            return at;
        }
        return null;
    }

    /** His jumps are not seen as a run: he is simply on the other side. */
    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        if (distanceToSqr(x, y, z) > 16) { moveTo(x, y, z, yaw, pitch); }
        super.lerpTo(x, y, z, yaw, pitch, steps);
    }

    @Override public void thunderHit(ServerLevel level, LightningBolt bolt) {}
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.EVOKER_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource source) { return SoundEvents.EVOKER_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.EVOKER_DEATH; }
    @Override public float getVoicePitch() { return super.getVoicePitch() * .75F; }
}
