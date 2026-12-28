package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class Blizzard {
    public static final int TICKS = 70, RANGE = 24, HALF_WIDTH = 4;
    static final int INTERVAL = 12, MELT = 120;
    private final Cast cast;
    private final Vec3 origin;
    private final Map<UUID,Integer> nextHit = new HashMap<>();
    private final Set<Long> sampled = new HashSet<>();

    private Blizzard(Cast c) {
        cast = c;
        origin = c.player.position();
    }

    static void start(Cast c) {
        var storm = new Blizzard(c);
        ArcaneVisuals.ice(c.player,ArcaneVisuals.IceEffect.BLIZZARD,storm.origin,c.forward);
        c.sound(SoundEvents.WIND_CHARGE_BURST.value(),storm.origin,1,.68F);
        c.schedule(TICKS,storm::advance,()->{},false);
    }

    public static double distance(double age) {
        return RANGE * Math.clamp(age/TICKS,0,1);
    }

    private boolean advance(int age) {
        double travel = distance(age+1);
        Vec3 center = origin.add(cast.forward.scale(travel));
        var bounds = new AABB(center,center).inflate(5,3,5);
        for (var e : cast.level.getEntitiesOfClass(LivingEntity.class,bounds)) {
            if (!(e instanceof Mob || e instanceof ServerPlayer p && !p.isCreative())
                    || !cast.enemy(e) || cast.allied(e)) continue;
            Vec3 offset = e.position().subtract(center);
            double along = offset.dot(cast.forward);
            if (Math.abs(along)>1.3 || Math.abs(offset.dot(cast.right))>HALF_WIDTH
                    || offset.y < -1.6 || offset.y > 2.9) continue;

            Integer next = nextHit.get(e.getUUID());
            if (next==null || age>=next) {
                cast.magicDamage(e,4);
                nextHit.put(e.getUUID(),age+INTERVAL);
                if (!e.isAlive()) continue;
                if (next==null) {
                    // Vanilla renders the frost vignette and thaws two freeze ticks per tick.
                    e.setTicksFrozen(Math.max(140,e.getTicksFrozen()));
                    if (e instanceof ServerPlayer player) {
                        cast.effect(player,MobEffects.MOVEMENT_SLOWDOWN,TICKS,1);
                        ArcaneVisuals.rime(player);
                    } else {
                        cast.effect(e,MobEffects.MOVEMENT_SLOWDOWN,80,2);
                        SpellEffects.mark(e,SpellEffects.Mark.DAZED,80);
                    }
                } else if (e instanceof Mob) {
                    e.setTicksFrozen(Math.max(140,e.getTicksFrozen()));
                }
            }
            if (e instanceof Mob mob) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
            double push = Math.clamp((double)RANGE/TICKS - along*.36,.12,.72);
            cast.move(e,cast.forward.scale(push).add(0,e.horizontalCollision && e.onGround() ? .42 : e.getDeltaMovement().y,0));
        }
        if (cast.player.mayBuild()) scatter(center,travel);
        return true;
    }

    private void scatter(Vec3 center,double travel) {
        // Test cell centers in the strip swept this tick, including diagonal casts.
        BlockPos base = BlockPos.containing(center);
        for (int x=-4;x<=4;x++) for (int z=-4;z<=4;z++) {
            BlockPos column = base.offset(x,0,z);
            Vec3 offset = Vec3.atBottomCenterOf(column).subtract(origin);
            double depth = offset.dot(cast.forward);
            // Half-open edges prevent a ninth column when standing at a block center.
            double lateral = offset.dot(cast.right);
            if (depth<=0 || depth>travel || lateral < -HALF_WIDTH || lateral >= HALF_WIDTH
                    || !sampled.add(column.asLong()) || cast.level.random.nextInt(8)>=3
                    || !cast.level.hasChunkAt(column) || !cast.level.getWorldBorder().isWithinBounds(column)) continue;
            for (int dy=2;dy>=-2;dy--) {
                BlockPos pos = column.above(dy);
                if (!cast.level.getBlockState(pos).isAir()) break;
                if (cast.level.getBlockState(pos.below()).isAir()) continue;
                var snow = Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,1+cast.level.random.nextInt(2));
                if (snow.canSurvive(cast.level,pos) && cast.level.mayInteract(cast.player,pos))
                    TerrainLeases.of(cast.level).replace(cast.level,pos,snow,MELT,false);
                break;
            }
        }
    }
}
