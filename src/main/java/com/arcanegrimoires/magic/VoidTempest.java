package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ArcaneVisuals.WindEffect;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class VoidTempest {
    public static final int CENTERED = 60, ORBIT = 100, DURATION = CENTERED + ORBIT, COLLAPSE = 8;
    static final int LIMIT = 30, RADIUS = 16;
    private static final ResourceKey<DamageType> WIND = ResourceKey.create(Registries.DAMAGE_TYPE,
            ArcaneGrimoires.id("tempest"));
    private final Cast c;
    private final DamageSource wind;
    private final List<Debris> debris = new ArrayList<>();
    private final Set<Long> columns = new HashSet<>();
    private final Map<LivingEntity,Vec3> previous = new HashMap<>();
    private Vec3 drift = Vec3.ZERO;
    private Vec3 heading = Vec3.ZERO, center, lastPlayer;
    private boolean released;

    private VoidTempest(Cast c) {
        this.c = c;
        center = lastPlayer = c.player.position();
        wind = new DamageSource(c.level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                .getHolderOrThrow(WIND), c.player, c.player);
    }

    static void start(Cast c) {
        if (SpellEffects.remainingWard(c.player, SpellEffects.Ward.TEMPEST)>0) {
            c.fail("message.arcane_grimoires.tempest.active");
            return;
        }
        VoidTempest storm = new VoidTempest(c);
        c.focusVisual(c.player.position());
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(), c.player.position(), 1.5F, .55F);
        // Catch point-blank shots that can cross the eye between two world ticks.
        SpellEffects.ward(c.player, SpellEffects.Ward.TEMPEST, DURATION, (source, amount) -> {
            if (SpellEffects.remainingWard(c.player, SpellEffects.Ward.TEMPEST) <= ORBIT) return true;
            if (source.getDirectEntity() instanceof Projectile shot && c.hostileProjectile(shot)) {
                storm.deflect(shot);
                return false;
            }
            return !source.is(DamageTypeTags.IS_PROJECTILE);
        });
        storm.tick(0);
        c.schedule(DURATION, t -> storm.tick(t + 1), storm::finish, false);
    }

    private void deflect(Projectile shot) {
        Vec3 away = shot.position().subtract(center.add(0,c.player.getBbHeight()*.5,0)).normalize();
        if (away.lengthSqr() < .01) away = shot.getDeltaMovement().reverse().normalize();
        SpellMotion.reflect(c, shot, away.add(0,.23,0), 1.35);
        ArcaneVisuals.wind(c.player, WindEffect.DEFLECT, shot.position(), away);
    }

    static Vec3 steer(Vec3 drift, Vec3 look) {
        return drift.lerp(look.multiply(1,0,1).scale(.17), .23);
    }

    // Shared by gameplay and rendering. Only the initial bearing is locked, never the player.
    public static Vec3 orbitOffset(Vec3 heading, double age) {
        double elapsed = Math.clamp(age-CENTERED,0,ORBIT);
        double t = Math.min(1,elapsed/10);
        double reach = 10*t*t*(3-2*t);
        double angle = elapsed*Math.TAU/ORBIT;
        double x = Math.cos(angle), z = Math.sin(angle);
        return new Vec3(heading.x*x-heading.z*z,0,heading.z*x+heading.x*z).scale(reach);
    }

    private boolean foe(LivingEntity entity) {
        return (entity instanceof Mob || entity instanceof Player p && !p.isCreative())
                && c.enemy(entity) && !c.allied(entity);
    }

    private boolean tick(int age) {
        if (c.player.isSpectator()) return false;
        if (age == CENTERED) heading = Vec3.directionFromRotation(0,c.player.getYRot()).normalize();
        Vec3 playerPos = c.player.position();
        Vec3 offsetNow = orbitOffset(heading,age);
        Vec3 eye = center = playerPos.add(offsetNow);
        Vec3 movement = playerPos.subtract(lastPlayer);
        lastPlayer = playerPos;
        // Advance the local whirl with its moving center without copying teleport impulses.
        Vec3 carry = age < CENTERED ? Vec3.ZERO : orbitOffset(heading,age+1).subtract(offsetNow)
                .add(movement.lengthSqr() <= 1 ? movement : Vec3.ZERO);
        boolean collapse = age >= DURATION - COLLAPSE;
        if (age == DURATION) {
            for (var target : previous.keySet()) {
                if (!foe(target) || target.distanceToSqr(eye) > c.radiusSquared(RADIUS)) continue;
                Vec3 out = target.position().subtract(eye).multiply(1,0,1).normalize();
                c.move(target, out.scale(.23).add(0,1.85,0));
            }
            released = true;
            c.sound(SoundEvents.WIND_CHARGE_BURST.value(), eye, 1.8F, .6F);
            c.particles(ParticleTypes.GUST,eye.add(0,1,0),24,2,.4);
            return false;
        }

        if (age == DURATION - COLLAPSE || !collapse && age%10 == 0)
            ArcaneVisuals.wind(c.player,collapse ? WindEffect.TEMPEST_COLLAPSE : WindEffect.TEMPEST,eye,
                    new Vec3(heading.x,age,heading.z));
        if (age < CENTERED && !c.player.isPassenger() && !SpellEffects.frozenBeforeAction(c.player)) {
            drift = steer(drift, c.player.getLookAngle());
            c.move(c.player,drift.add(0,c.player.getDeltaMovement().y,0));
        }
        Vec3 chest = eye.add(0,c.player.getBbHeight()*.5,0);
        for (var shot : c.projectiles(chest,5)) {
            Vec3 offset = shot.position().subtract(chest);
            if (offset.lengthSqr() <= 25 && offset.dot(shot.getDeltaMovement()) < 0) deflect(shot);
        }

        var inside = c.level.getEntitiesOfClass(LivingEntity.class, new AABB(eye,eye).inflate(c.radius(RADIUS)),
                e -> e.distanceToSqr(eye) <= c.radiusSquared(RADIUS) && foe(e));
        for (LivingEntity target : inside) {
            Vec3 delta = eye.subtract(target.position());
            Vec3 inward = delta.multiply(1,0,1).normalize();
            if (inward.lengthSqr()<.01) inward = new Vec3(1,0,0);
            Vec3 tangent = new Vec3(-inward.z,0,inward.x);
            double distance = delta.horizontalDistance();
            double pull = Math.clamp((distance - (collapse ? 1.4 : 3.4))*.38,-.42,collapse ? 1.4 : .84);
            double height = collapse ? 2.4 : 4.4 + 1.6*Math.sin(age*.103 + target.getId());
            double lift = Math.clamp((delta.y + height)*.25,-.58,.51);
            Vec3 velocity = inward.scale(pull).add(tangent.scale(collapse ? .12 : .58)).add(0,lift,0);
            c.move(target,distance <= 6 ? velocity.add(carry) : velocity);
            if (age%18 == 0) c.piercingDamage(target,8,wind);
        }

        debris.removeIf(d -> d.block.isRemoved() || d.block.level()!=c.level);
        // Count all lifted columns, even if a block already settled against a hillside.
        if (!collapse && age%3 == 0 && columns.size()<LIMIT && c.player.mayBuild()) liftBlock(eye,age);
        for (Debris piece : debris) piece.orbit(eye,carry,age,inside);
        previous.clear();
        for (var entity : inside) previous.put(entity,entity.position());
        return true;
    }

    static boolean protectedBlock(BlockState state) {
        return state.isAir() || state.hasBlockEntity() || !state.getFluidState().isEmpty()
                || state.is(Blocks.BEDROCK) || state.is(Blocks.OBSIDIAN) || state.is(Blocks.CRYING_OBSIDIAN)
                || state.is(Blocks.NETHER_PORTAL) || state.is(Blocks.END_PORTAL) || state.is(Blocks.END_GATEWAY)
                || state.is(Blocks.END_PORTAL_FRAME) || state.is(BlockTags.PORTALS) || state.is(BlockTags.DRAGON_IMMUNE)
                || state.is(BlockTags.WITHER_IMMUNE);
    }

    private void liftBlock(Vec3 center, int age) {
        for (int i=0;i<5;i++) {
            double angle = age*2.4 + i*1.9;
            double r = 3 + c.level.random.nextDouble()*4;
            BlockPos top = BlockPos.containing(center.add(r*Math.cos(angle),3,r*Math.sin(angle)));
            long column = top.atY(0).asLong();
            if (columns.contains(column) || !c.level.hasChunkAt(top) || !c.level.getWorldBorder().isWithinBounds(top)) continue;
            BlockPos pos = top;
            while (pos.getY() >= top.getY()-8 && c.level.getBlockState(pos).canBeReplaced()
                    && !c.level.getBlockState(pos).hasBlockEntity()) pos = pos.below();
            if (pos.getY()<top.getY()-8 || !c.level.isInWorldBounds(pos)) continue;
            BlockState state = c.level.getBlockState(pos);
            BlockState above = c.level.getBlockState(pos.above());
            if (protectedBlock(state) || c.level.getBlockEntity(pos)!=null || state.getDestroySpeed(c.level,pos)<0
                    || !state.isCollisionShapeFullBlock(c.level,pos)
                    || !(above.isAir() || above.is(Blocks.SHORT_GRASS) || above.is(Blocks.SNOW))
                    || TerrainLeases.of(c.level).contains(pos,state) || !c.level.mayInteract(c.player,pos)
                    || !PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(c.level,c.player,pos,state,null)
                    || c.level.getBlockState(pos)!=state) continue;
            FallingBlockEntity block = FallingBlockEntity.fall(c.level,pos,state);
            columns.add(column);
            debris.add(new Debris(block,age,angle));
            c.particles(new BlockParticleOption(ParticleTypes.BLOCK,state), Vec3.atCenterOf(pos),12,.8,.23);
            return;
        }
    }

    // Sweep relative to the victim, so a fast block cannot skip across a narrow hitbox.
    static boolean crossing(AABB box, Vec3 from, Vec3 to) {
        return box.contains(from) || box.contains(to) || box.clip(from,to).isPresent();
    }

    static boolean impact(Set<Integer> touching, int id, AABB box, Vec3 from, Vec3 to) {
        boolean hit = !touching.contains(id) && crossing(box,from,to);
        if (box.contains(to)) touching.add(id);
        else touching.remove(id);
        return hit;
    }

    private final class Debris {
        final FallingBlockEntity block;
        final int born;
        final double phase;
        final Set<Integer> touching = new HashSet<>();
        Vec3 last;

        Debris(FallingBlockEntity block, int born, double phase) {
            this.block = block;
            this.born = born;
            this.phase = phase;
            last = block.getBoundingBox().getCenter();
        }

        void orbit(Vec3 eye, Vec3 carry, int age, List<LivingEntity> foes) {
            Vec3 now = block.getBoundingBox().getCenter();
            for (var target : foes) {
                if (!target.isAlive()) continue;
                AABB box = target.getBoundingBox().inflate(block.getBbWidth()*.5);
                Vec3 from = last.add(target.position().subtract(previous.getOrDefault(target,target.position())));
                int id = target.getId();
                if (impact(touching,id,box,from,now)) {
                    c.piercingDamage(target,5,wind);
                    c.particles(new BlockParticleOption(ParticleTypes.BLOCK,block.getBlockState()),now,8,.38,.16);
                }
            }
            last = now;
            int t = age - born;
            double tighten = Math.clamp((age+1.0-DURATION+COLLAPSE)/COLLAPSE,0,1);
            double angle = phase + t*(.17+.032*Math.sin(phase));
            double height = 5.5 + 3.65*Math.sin(t*.087 + phase);
            double radius = (2.35 + height*.36)*(1-.47*tighten);
            Vec3 goal = eye.add(radius*Math.cos(angle),height*(1-.36*tighten),radius*Math.sin(angle));
            Vec3 offset = goal.subtract(block.position());
            Vec3 velocity = t<2 ? new Vec3(0,.78,0) : offset.scale(Math.min(1,1.42/Math.max(.01,offset.length())));
            // Cancel gravity for this tick only. An unloaded or saved block can never remain weightless.
            block.setDeltaMovement(velocity.add(t < 2 ? Vec3.ZERO : carry).add(0,block.getGravity(),0));
            block.hurtMarked = true;
        }
    }

    private void finish() {
        for (var piece : debris) {
            var block = piece.block;
            if (block.isRemoved() || block.level()!=c.level) continue;
            Vec3 radial = block.position().subtract(center).multiply(1,0,1).normalize();
            block.setDeltaMovement(released ? radial.scale(.12).add(0,1.05+.18*Math.sin(piece.phase),0) : Vec3.ZERO);
            block.hurtMarked = true;
        }
        if (!released && c.validCaster()) SpellEffects.clearWard(c.player,SpellEffects.Ward.TEMPEST);
        if (c.validCaster()) ArcaneVisuals.wind(c.player,released ? WindEffect.TEMPEST_RELEASE : WindEffect.TEMPEST_END,
                center, Vec3.ZERO);
    }
}
