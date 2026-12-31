package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ArcaneVisuals.IceEffect;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public final class IceSpells {
    private IceSpells() {}

    public static void bridge(Cast c) {
        FrostSculpture.start(c);
    }

    public static void mirror(Cast c) {
        SpellEffects.ward(c.player, SpellEffects.Ward.ICE_MIRROR, 150, (source, amount) -> {
            if (source.getEntity() == null) { return true; }
            Vec3 ray = source.getEntity().position().subtract(c.player.position()).normalize();
            if (ray.dot(Vec3.directionFromRotation(0, c.player.getYRot())) < 0.27) { return true; }
            if (source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile projectile) {
                SpellMotion.reflect(c, projectile, projectile.getDeltaMovement().scale(-1), 1.35);
            } else if (source.getEntity() instanceof net.minecraft.world.entity.LivingEntity enemy && c.enemy(enemy)) {
                c.later(1, age -> {
                    if (!c.enemy(enemy)) return false;
                    if (source.getDirectEntity()==enemy && !SpellEffects.frozenBeforeAction(enemy)) {
                        // Frozen mobs skip movement ticks. Resolve the shove against walls first.
                        Vec3 away = ray.multiply(1,0,1).normalize();
                        enemy.move(net.minecraft.world.entity.MoverType.SELF,away.scale(.85));
                        if (enemy instanceof net.minecraft.server.level.ServerPlayer player)
                            player.connection.teleport(player.getX(),player.getY(),player.getZ(),player.getYRot(),player.getXRot());
                    }
                    chill(c, enemy, 48, true);
                    if (source.getDirectEntity() != enemy) { c.magicDamage(enemy, amount); }
                    return false;
                });
            }
            Vec3 normal = Vec3.directionFromRotation(0,c.player.getYRot());
            Vec3 face = c.player.getEyePosition().add(normal.scale(.93)).add(0,-.4,0);
            ArcaneVisuals.ice(c.player,IceEffect.FLASH,face,normal);
            c.particles(ParticleTypes.SNOWFLAKE,face,18,.76,.24);
            c.sound(SoundEvents.GLASS_HIT, c.player.position(), 0.9F, 1.48F);
            return false;
        });
        ArcaneVisuals.ice(c.player,IceEffect.MIRROR,c.player.position(),Vec3.ZERO);
        c.later(150, age -> {
            if (age%10==9 && age<149)
                ArcaneVisuals.ice(c.player,IceEffect.MIRROR,c.player.position(),new Vec3(0,age+1,0));
            return true;
        });
    }

    static void chill(Cast c, net.minecraft.world.entity.LivingEntity hit, int ticks, boolean freeze) {
        if (hit instanceof net.minecraft.server.level.ServerPlayer p &&
                com.arcanegrimoires.data.GrimoireHolder.of(p).fullBond("eternal_winter")) return;
        hit.setTicksFrozen(Math.max(hit.getTicksFrozen(), 140));
        c.effect(hit, MobEffects.MOVEMENT_SLOWDOWN, ticks, freeze ? 6 : 2);
        if (freeze) { SpellEffects.mark(hit, SpellEffects.Mark.FROZEN, Math.max(1,Math.round(ticks*c.bondPower))); }
        ElementalCombos.touch(c, hit);
    }

    public static final int NOVA_RADIUS = 9, WAVE_TICKS = 21;
    static final int FREEZE_TICKS = 80, THAW_TICKS = 100;

    public static void nova(Cast c) {
        Vec3 center = c.player.position();
        var targets = c.enemies(center,NOVA_RADIUS);
        for (var hit : targets) {
            chill(c,hit,FREEZE_TICKS,true);
            ArcaneVisuals.iceShell(c,hit.getId(),FREEZE_TICKS);
        }
        ArcaneVisuals.ice(c.player,IceEffect.NOVA,center,Vec3.ZERO);
        c.sound(SoundEvents.GLASS_BREAK,center,1.04F,.73F);
        // Bucket each column once. The wave never defers the initial freeze.
        var rings = new java.util.ArrayList<java.util.List<BlockPos>>();
        for (int i=0;i<WAVE_TICKS;i++) rings.add(new java.util.ArrayList<>());
        BlockPos origin = BlockPos.containing(center);
        for (int x=-NOVA_RADIUS;x<=NOVA_RADIUS;x++) {
            for (int z=-NOVA_RADIUS;z<=NOVA_RADIUS;z++) {
                BlockPos pos = origin.offset(x,0,z);
                int ring = waveTick(Math.hypot(pos.getX()+.5-center.x,pos.getZ()+.5-center.z));
                if (ring>=0) rings.get(ring).add(pos);
            }
        }
        MagicRuntime.scheduleWorld(c.level,FREEZE_TICKS-1,age -> {
            if (age<WAVE_TICKS && c.validCaster() && c.player.mayBuild()) {
                for (var column : rings.get(age)) frostColumn(c,column,age);
            }
            // Refresh for observers entering tracking range mid-freeze.
            if ((age+1)%20==0) {
                for (var hit : targets) {
                    if (hit.isAlive() && hit.level()==c.level && SpellEffects.has(hit,SpellEffects.Mark.FROZEN))
                        ArcaneVisuals.iceShell(c,hit.getId(),FREEZE_TICKS-age-1);
                }
            }
            return true;
        });
    }

    static int waveTick(double distance) {
        return distance>NOVA_RADIUS ? -1 : Math.max(0,(int)Math.ceil(distance*WAVE_TICKS/NOVA_RADIUS)-1);
    }

    private static void frostColumn(Cast c, BlockPos column, int age) {
        var level = c.level;
        if (!level.hasChunkAt(column) || !level.getWorldBorder().isWithinBounds(column)) return;
        for (int dy=1;dy>=-3;dy--) {
            BlockPos pos = column.above(dy);
            var state = level.getBlockState(pos);
            if (state.isAir() || state.is(Blocks.SNOW)) continue;
            var above = level.getBlockState(pos.above());
            if (!above.isAir() && !above.is(Blocks.SNOW)) continue;
            var leases = TerrainLeases.of(level);
            if (VoidTempest.protectedBlock(state) || level.getBlockEntity(pos)!=null
                    || state.getDestroySpeed(level,pos)<0 || !state.isCollisionShapeFullBlock(level,pos)
                    || leases.contains(pos,state) || !level.mayInteract(c.player,pos)
                    || !net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.BEFORE.invoker()
                            .beforeBlockBreak(level,c.player,pos,state,null) || level.getBlockState(pos)!=state) return;
            leases.replace(level,pos,Blocks.BLUE_ICE.defaultBlockState(),THAW_TICKS,true);
            if (age<5 || !leases.contains(pos,Blocks.BLUE_ICE.defaultBlockState())
                    || level.random.nextInt(12)!=0) return;
            int height = level.random.nextInt(3)==0 ? 2 : 1;
            for (int y=1;y<=height;y++) {
                BlockPos spike = pos.above(y);
                if (!level.getBlockState(spike).isAir() || !level.mayInteract(c.player,spike)
                        || !level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
                                new net.minecraft.world.phys.AABB(spike)).isEmpty()) break;
                leases.replace(level,spike,Blocks.PACKED_ICE.defaultBlockState(),THAW_TICKS,false);
                if (!leases.contains(spike,Blocks.PACKED_ICE.defaultBlockState())) break;
            }
            return;
        }
    }

    public static void blizzard(Cast c) {
        Blizzard.start(c);
    }

    public static void crown(Cast c) {
        IceCrown.start(c);
    }

    public static void sarcophagus(Cast c) {
        GlacialSarcophagus.start(c);
    }

    public static void iceAge(Cast c) {
        IceAge.start(c);
    }
}
