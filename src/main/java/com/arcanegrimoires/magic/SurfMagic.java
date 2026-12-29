package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneEntities;
import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import java.util.*;

public final class SurfMagic {
    public static final int SLOT = 1, HOLD = 14, DURATION = 90;
    private static final net.minecraft.resources.ResourceLocation STEP = ArcaneGrimoires.id("surf_step");
    private static final Map<ServerPlayer, Hold> HOLDS = new IdentityHashMap<>();
    private static final Map<ServerPlayer, Dash> DASHES = new IdentityHashMap<>();
    private static final Set<LivingEntity> MAGE_DASHES = Collections.newSetFromMap(new IdentityHashMap<>());
    private record Hold(long start, net.minecraft.server.level.ServerLevel level, int active) {}
    private SurfMagic() {}
    public static boolean isSpell(AbstractGrimoire book, int slot) {
        return book != null && book.id.equals("abyssal_tides") && slot == SLOT;
    }
    private static boolean usable(ServerPlayer player) {
        var data = GrimoireHolder.of(player);
        return player.isAlive() && !player.hasDisconnected() && !player.isSpectator() && !player.isChangingDimension()
                && data.assigned() && !data.binding && data.level >= 10 && isSpell(data.activeBook(), SLOT)
                && SpellEffects.canAttack(player);
    }
    public static void start(ServerPlayer player) {
        if (usable(player)) HOLDS.putIfAbsent(player, new Hold(player.level().getGameTime(), player.serverLevel(), GrimoireHolder.of(player).active));
    }
    private static boolean valid(ServerPlayer player, Hold hold) {
        return usable(player) && player.level() == hold.level && GrimoireHolder.of(player).active == hold.active;
    }
    public static void release(ServerPlayer player, boolean cast) {
        Hold hold = HOLDS.remove(player);
        if (!cast || hold == null || !valid(player, hold)) return;
        if (player.level().getGameTime() - hold.start >= HOLD) held(player);
        else ArcaneNetwork.cast(player, SLOT);
    }
    public static void tick(ServerPlayer player) {
        Hold hold = HOLDS.get(player);
        if (hold == null) return;
        if (!valid(player, hold)) { HOLDS.remove(player); return; }
        if (player.level().getGameTime() - hold.start >= HOLD) {
            HOLDS.remove(player); held(player);
        }
    }
    private static void held(ServerPlayer player) {
        var registry = SurfBoardRegistry.of(player.serverLevel());
        UUID boardId = registry.remove(player.getUUID());
        if (boardId != null) {
            for (var level : player.server.getAllLevels()) {
                if (level.getEntity(boardId) instanceof SurfBoardEntity board) { board.dissolve(); break; }
            }
            // An unloaded recalled board will dissolve as soon as its chunk loads.
            return;
        }
        ArcaneNetwork.cast(player, SLOT, true);
    }
    public static void cancel(ServerPlayer player) {
        HOLDS.remove(player);
        Dash dash = DASHES.remove(player);
        if (dash != null) dash.finish();
    }
    public static void input(ServerPlayer player, int flags) {
        Dash dash = DASHES.get(player);
        if (dash != null) {
            dash.input = (flags & 4) != 0 ? -.23F : (flags & 8) != 0 ? .23F : 0F;
            dash.inputAge = player.tickCount;
        }
    }
    public static void summon(Cast c) {
        if (c.player.isPassenger() || DASHES.containsKey(c.player)) { c.fail("message.arcane_grimoires.surf.finish"); return; }
        var registry = SurfBoardRegistry.of(c.level);
        if (registry.get(c.player.getUUID()) != null) { c.fail("message.arcane_grimoires.surf.exists"); return; }
        var board = ArcaneEntities.SURF_BOARD.create(c.level);
        if (board == null) { c.fail("message.arcane_grimoires.surf.failed"); return; }
        Vec3 forward = Vec3.directionFromRotation(0,c.player.getYRot());
        for (double radius : new double[]{2.1, 1.45, 2.8, 0.85}) {
            Vec3 ahead = c.player.position().add(forward.scale(radius));
            Vec3 top = ahead.add(0, 1.5, 0);
            var hit = c.level.clip(new ClipContext(top, ahead.add(0,-4,0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY,c.player));
            if (hit.getType() == HitResult.Type.MISS || hit.getDirection() != Direction.UP) continue;
            Vec3 at = hit.getLocation().add(0,.025,0);
            if (!c.canPlace(board, at) || !c.level.getEntities(board, board.getBoundingBox().move(at.subtract(board.position()))).isEmpty()) continue;
            board.moveTo(at.x,at.y,at.z,c.player.getYRot(),0); board.owner(c.player.getUUID());
            if (c.level.addFreshEntity(board)) {
                registry.bind(c.player.getUUID(),board.getUUID());
                c.sound(SoundEvents.AMETHYST_BLOCK_CHIME,at,.8F,1.15F);
                c.sound(SoundEvents.PLAYER_SPLASH,at,.6F,1.3F);
                return;
            }
        }
        c.fail("message.arcane_grimoires.surf.surface");
    }
    public static void dash(Cast c) {
        if (c.player == null) { mageDash(c); return; }
        if (c.player.isPassenger() || DASHES.containsKey(c.player)) { c.fail("message.arcane_grimoires.surf.riding"); return; }
        Dash dash = new Dash(c); DASHES.put(c.player,dash);
        var step = c.player.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) {
            step.removeModifier(STEP);
            double extra = Math.max(0, 1.25 - step.getValue());
            step.addTransientModifier(new AttributeModifier(STEP, extra, AttributeModifier.Operation.ADD_VALUE));
        }
        c.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED,c.player.position(),1.05F,1.05F);
        ArcaneVisuals.surf(c,0,0);
        MagicRuntime.schedule(c.player,DURATION,dash::tick,dash::finish,false);
    }

    public static boolean mageDashing(LivingEntity mage) { return MAGE_DASHES.contains(mage); }

    /** The mob uses the existing wave as a short, controlled evasive burst. */
    private static void mageDash(Cast cast) {
        var mage = (CorruptedMageEntity) cast.caster;
        if (mage.isPassenger() || MAGE_DASHES.contains(mage)) { cast.fail("message.arcane_grimoires.surf.active"); return; }
        Vec3 away = cast.forward.scale(-1);
        Vec3 heading = Vec3.ZERO;
        for (Vec3 direction : List.of(away, cast.right, cast.right.scale(-1))) {
            if (safeMageStep(cast, direction)) { heading = direction; break; }
        }
        if (heading.lengthSqr() < .01) { cast.fail("message.arcane_grimoires.dodge.space"); return; }
        Vec3 travel = heading;
        float yaw = (float) Math.toDegrees(Math.atan2(-travel.x, travel.z));
        mage.setYRot(yaw);
        mage.setYBodyRot(yaw);
        mage.getNavigation().stop();
        MAGE_DASHES.add(mage);
        Set<UUID> struck = new HashSet<>();
        cast.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED,mage.position(),1.05F,1.05F);
        ArcaneVisuals.surf(cast,0,0);
        cast.schedule(12, age -> {
            if (!safeMageStep(cast,travel)) return false;
            mage.getNavigation().stop();
            mage.setYRot(yaw);
            mage.setYBodyRot(yaw);
            Vec3 at=mage.position();
            double surface=SurfSurface.waterline(cast.level,at,mage,6,3);
            cast.move(mage,travel.scale(.86).add(0,SurfSurface.dashRise(mage,surface),0));
            mage.clearFire();
            mage.resetFallDistance();
            for(var enemy:cast.level.getEntitiesOfClass(LivingEntity.class,mage.getBoundingBox().expandTowards(travel.scale(1.15)).inflate(.8),cast::enemy)) {
                if (cast.clip(mage.getEyePosition(),enemy.getBoundingBox().getCenter()).distanceToSqr(enemy.getBoundingBox().getCenter())>.01) continue;
                if(struck.add(enemy.getUUID())) { cast.magicDamage(enemy,4); cast.push(enemy,travel.scale(.76).add(0,.18,0)); }
            }
            cast.particles(ParticleTypes.SPLASH,at.add(travel.scale(.8)),14,.6,.14);
            cast.particles(ParticleTypes.BUBBLE_POP,at,7,.5,.08);
            if(age%3==0)ArcaneVisuals.surf(cast,age+1,0);
            return true;
        },()->{
            MAGE_DASHES.remove(mage);
            if(cast.validCaster())cast.move(mage,mage.getDeltaMovement().multiply(.25,1,.25));
            ArcaneVisuals.surf(cast,-1,0);
        },false);
    }

    private static boolean safeMageStep(Cast cast, Vec3 direction) {
        var mage=cast.caster;
        Vec3 next=mage.position().add(direction.scale(.95));
        if (!cast.level.hasChunkAt(BlockPos.containing(next)) || !cast.level.noBlockCollision(mage,mage.getBoundingBox().move(direction.scale(.95)))) return false;
        return Double.isFinite(SurfSurface.waterline(cast.level,next,mage,3,3))
                || cast.level.clip(new ClipContext(next.add(0,.1,0),next.add(0,-1.5,0),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,mage)).getType()==HitResult.Type.BLOCK;
    }
    private static final class Dash {
        final Cast c; final Set<UUID> hit = new HashSet<>();
        Vec3 previous; float yaw, bank, input; int inputAge = -100; boolean finished;
        Dash(Cast c) { this.c=c; previous=c.player.position(); yaw=c.player.getYRot(); }
        boolean tick(int age) {
            if (finished || !usable(c.player) || c.player.level()!=c.level || c.player.isPassenger()) return false;
            Vec3 at = c.player.position(), heading = Vec3.directionFromRotation(0,c.player.getYRot());
            // A one-block stair may set horizontalCollision before the step resolves.
            // Test the player's upper space, rather than treating every low obstacle as a wall.
            AABB forwardBox=c.player.getBoundingBox().move(heading.scale(1.02));
            boolean blocked=!c.level.noBlockCollision(c.player,forwardBox);
            boolean tooHigh=!c.level.noBlockCollision(c.player,forwardBox.move(0,1.25,0));
            // In multiplayer the client may report positions without setting the
            // server's horizontalCollision flag. Check the swept space directly.
            if (age > 1 && (blocked || c.player.horizontalCollision) && tooHigh) {
                c.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED,at,.85F,.85F);
                foam(at.add(heading.scale(.5)),22); return false;
            }
            float turn = Mth.wrapDegrees(c.player.getYRot()-yaw); yaw=c.player.getYRot();
            bank=Mth.lerp(.25F,bank,Mth.clamp(-turn*.04F+(c.player.tickCount-inputAge<8?input:0),-.30F,.30F));
            double waterline=SurfSurface.waterline(c.level,at,c.player,6,3);
            double rise=SurfSurface.dashRise(c.player,waterline);
            if (Double.isFinite(waterline)) c.player.resetFallDistance();
            c.move(c.player,heading.scale(.94).add(0,rise,0)); c.player.clearFire();
            Vec3 base = Double.isFinite(waterline)?new Vec3(at.x,waterline,at.z):at;
            Vec3 edge = base.add(heading.scale(1.15)); 
            AABB swept = new AABB(previous,edge).inflate(1.25,.75,1.25).expandTowards(0,1.4,0);
            for (LivingEntity target : c.level.getEntitiesOfClass(LivingEntity.class,swept,c::enemy)) {
                if (target.isAlliedTo(c.player) || c.player.isAlliedTo(target) || hit.contains(target.getUUID())) continue;
                Vec3 targetCenter = target.getBoundingBox().getCenter();
                if (c.level.clip(new ClipContext(at.add(0,.75,0),targetCenter,ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,c.player)).getType() == HitResult.Type.BLOCK) continue;
                hit.add(target.getUUID());
                target.clearFire(); c.magicDamage(target,4); c.push(target,heading.scale(.76).add(0,.18,0));
                foam(target.position().add(0,.35,0),20);
                c.sound(SoundEvents.PLAYER_SPLASH_HIGH_SPEED,target.position(),.8F,1.15F);
            }
            Vec3 side = new Vec3(-heading.z,0,heading.x);
            for (int i=-1;i<=1;i++) {
                BlockPos pos=BlockPos.containing(edge.add(side.scale(i)));
                for (BlockPos p : new BlockPos[]{pos,pos.above()}) {
                    if (!c.level.hasChunkAt(p) || !c.level.getWorldBorder().isWithinBounds(p)) continue;
                    var state=c.level.getBlockState(p);
                    Block block=state.getBlock();
                    if (block instanceof BaseFireBlock) { c.level.removeBlock(p,false); continue; }
                    if (!state.hasBlockEntity() && (block instanceof TorchBlock || block instanceof WallTorchBlock ||
                            block instanceof CropBlock || state.is(BlockTags.CROPS) || state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS)
                            || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN) || state.is(Blocks.SNOW)
                            || state.is(BlockTags.WOOL_CARPETS))) c.level.destroyBlock(p,true,c.player);
                }
            }
            Vec3 trail = base.subtract(heading.scale(2));
            TerrainLeases.of(c.level).surfWater(c.level,BlockPos.containing(trail),70);
            if (age%2==0) {
                foam(edge.add(0,.53,0),14);
                c.particles(ParticleTypes.BUBBLE_POP, base.subtract(heading.scale(.65)), 7,.6,.08);
            }
            if (age%3==0) ArcaneVisuals.surf(c,age,bank);
            previous=at;
            return true;
        }
        void foam(Vec3 at,int count) {
            c.particles(ParticleTypes.SPLASH,at,count,.66,.14);
            c.particles(ParticleTypes.CLOUD,at,Math.max(4,count/2),.59,.045);
        }
        void finish() {
            if (finished) return; finished=true;
            DASHES.remove(c.player,this);
            var step=c.player.getAttribute(Attributes.STEP_HEIGHT);
            if (step!=null) step.removeModifier(STEP);
            if(c.player.isAlive() && c.player.level()==c.level && !c.player.isPassenger()) {
                Vec3 velocity=c.player.getDeltaMovement();
                c.move(c.player,new Vec3(velocity.x*.3,Math.min(.10,velocity.y),velocity.z*.3));
                c.player.resetFallDistance();
            }
            ArcaneVisuals.surf(c,-1,0);
        }
    }
}



