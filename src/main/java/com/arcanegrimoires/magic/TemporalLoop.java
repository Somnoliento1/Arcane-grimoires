package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import com.arcanegrimoires.net.ArcaneVisuals.LoopStage;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class TemporalLoop {
    public static final int DURATION = 160;
    public static final double TORSO_HEIGHT = .55;
    public static final int MAX_TARGETS = 5;
    public static final double CAST_RADIUS = 10;
    public static final double SAFE_RADIUS = 1.5;
    /** This is only where damage/heat saturate, never a limit on the chain's length. */
    public static final double MAX_INTENSITY_DISTANCE = 28.5;
    public static final float HEAL_FRACTION = .35F;
    private static final double VIEW_RADIUS = 56;
    private static final int TICKET_RADIUS = 2;
    private static final TicketType<Long> CHAIN_TICKET =
            TicketType.create("arcane_temporal_chain", Long::compare, DURATION + 40);
    /** Temporary protection, not permanent Mob persistence; each overlapping chain owns its own entry. */
    private static final Map<ServerLevel,Map<UUID,Map<Long,Long>>> ACTIVE = new java.util.WeakHashMap<>();
    private static final List<Vec3> NEARBY = nearby();
    private static long nextAnchor;

    private final long id = ++nextAnchor;
    private LivingEntity target;
    private final UUID targetUuid;
    private final int castPlayerId;
    private final Vec3 anchor;
    private final ChunkPos anchorChunk;
    private ChunkPos targetChunk;
    private final float yaw;
    private final float pitch;
    private final float headYaw;
    private final float bodyYaw;
    private final Set<ServerPlayer> viewers = new HashSet<>();
    private Vec3 endpoint;
    private float pendingDrain;

    private TemporalLoop(Cast cast, LivingEntity target) {
        this.target = target;
        targetUuid = target.getUUID();
        castPlayerId = cast.player.getId();
        anchor = target.position();
        anchorChunk = new ChunkPos(BlockPos.containing(anchor));
        yaw = target.getYRot();
        pitch = target.getXRot();
        headYaw = target.getYHeadRot();
        bodyYaw = target.yBodyRot;
        endpoint = torso();
    }

    static void cast(Cast cast) {
        var anchors = new ArrayList<TemporalLoop>();
        cast.enemies(cast.player.position(), CAST_RADIUS).stream()
                .filter(target -> eligible(cast, target))
                .sorted(Comparator.comparingDouble((LivingEntity target) -> target.distanceToSqr(cast.player))
                        .thenComparingInt(LivingEntity::getId))
                .limit(MAX_TARGETS).forEach(target -> anchors.add(new TemporalLoop(cast, target)));
        if (anchors.isEmpty()) {
            cast.fail("message.arcane_grimoires.chains.target");
            return;
        }
        cast.sound(SoundEvents.CHAIN_PLACE, cast.player.position(), .72F, 1.18F);
        // Marking only records the original position; no damage, motion, or knockback at tick 0.
        anchors.forEach(loop -> {
            loop.keepAnchorLoaded(cast);
            loop.keepTargetLoaded(cast);
            loop.refreshViewers(cast, 0);
        });
        MagicRuntime.scheduleWorld(cast.level, DURATION, age -> {
            anchors.removeIf(loop -> loop.advance(cast, age + 1));
            return !anchors.isEmpty();
        });
    }

    private static boolean eligible(Cast cast, LivingEntity target) {
        return cast.player.isAlive() && !cast.player.hasDisconnected() && cast.player.level() == cast.level
                && target.isAlive() && target.level() == cast.level && SpellEffects.canHarm(cast.player, target)
                && !cast.player.isAlliedTo(target) && !target.isAlliedTo(cast.player)
                && (!(target instanceof ServerPlayer player)
                    || !player.hasDisconnected() && !player.isChangingDimension() && !TimeSpells.hasEternalClock(player));
    }

    // The world job's first invocation represents tick 1 of the anchor.
    private boolean advance(Cast cast, int age) {
        if (target.level() != cast.level || target.getRemovalReason() == Entity.RemovalReason.CHANGED_DIMENSION) {
            finish(cast, LoopStage.BREAK);
            return true;
        }
        // A moving tether holds only the current target chunk and the original anchor.
        // Do not interpret a chunk unload as death or as a distance-based break.
        keepTargetLoaded(cast);
        if (target.getRemovalReason() == Entity.RemovalReason.UNLOADED_TO_CHUNK
                || target.getRemovalReason() == Entity.RemovalReason.UNLOADED_WITH_PLAYER) {
            if (cast.level.getEntity(targetUuid) instanceof LivingEntity current && current.isAlive()) {
                target = current;
                keepTargetLoaded(cast);
            } else if (age < DURATION) {
                if (age % 5 == 0) refreshViewers(cast, age);
                return false;
            } else {
                // Offline/removed entities cannot be teleported. A normal living mob is kept loaded.
                finish(cast, LoopStage.BREAK);
                return true;
            }
        }
        // Preserve the most recent position in this dimension for the break animation.
        endpoint = torso();
        double distanceSquared = target.distanceToSqr(anchor);
        if (!target.isAlive()) {
            finish(cast, LoopStage.BREAK);
            return true;
        }
        // Returning to the safe circle cancels any not-yet-applied drain, so neither damage
        // nor its vanilla hit impulse can occur while the marked entity remains inside it.
        // Keep the PvP and ally protection rules for damage even if they change during the link.
        // Caster death/disconnect does not sever an already-created anchor.
        float rate = eligible(cast, target) ? damagePerSecond(distanceSquared) : 0F;
        if (rate == 0) { pendingDrain = 0; }
        else { pendingDrain += rate / 20F; }
        // Sample distance every tick, and apply only positive drain in half-second pulses.
        // All 160 ticks fit exactly into 16 pulses without bypassing vanilla damage cooldown.
        if (pendingDrain > 0 && drainPulse(age)) {
            float health = target.getHealth();
            if (Cast.spellHit(cast.player, cast.book.id, target, cast.level.damageSources().indirectMagic(cast.player, cast.player), cast.scaledDamage(pendingDrain))) {
                // No healing for blocked or deferred damage, nor damage above the remaining health.
                cast.player.heal(Math.max(0, health - target.getHealth()) * HEAL_FRACTION);
            }
            pendingDrain = 0;
            if (!target.isAlive() || target.level() != cast.level) {
                finish(cast, LoopStage.BREAK);
                return true;
            }
        }
        if (age < DURATION) {
            if (age % 5 == 0) { refreshViewers(cast, age); }
            return false;
        }
        Vec3 destination = destination(cast);
        target.stopRiding();
        target.ejectPassengers();
        if (target instanceof ServerPlayer player) {
            player.connection.teleport(destination.x, destination.y, destination.z, yaw, pitch);
        } else {
            target.teleportTo(cast.level, destination.x, destination.y, destination.z, Set.of(), yaw, pitch);
        }
        target.setYHeadRot(headYaw);
        target.setYBodyRot(bodyYaw);
        target.setDeltaMovement(Vec3.ZERO);
        target.resetFallDistance();
        target.hurtMarked = true;
        finish(cast, LoopStage.RETURN);
        return true;
    }

    public static float damagePerSecond(double distanceSquared) {
        return distanceSquared <= SAFE_RADIUS * SAFE_RADIUS ? 0F : 1F + 5F * tension(distanceSquared);
    }

    public static float tension(double distanceSquared) {
        return (float) Math.max(0, Math.min(1,
                (Math.sqrt(Math.max(0, distanceSquared)) - SAFE_RADIUS) / (MAX_INTENSITY_DISTANCE - SAFE_RADIUS)));
    }

    static boolean drainPulse(int age) {
        return age > 0 && age <= DURATION && age % 10 == 0;
    }

    private Vec3 destination(Cast cast) {
        if (safe(cast, anchor)) { return anchor; }
        for (var offset : NEARBY) {
            Vec3 at = anchor.add(offset);
            if (safe(cast, at)) { return at; }
        }
        // If construction changed the ground during the spell, prefer a nearby free
        // position; never drop the return because the original chunk was far away.
        for (int dy = 2; dy <= 8; dy++) {
            Vec3 at = anchor.add(0, dy, 0);
            if (safe(cast, at)) return at;
        }
        // The anchor is still the promised destination. Do not destroy terrain.
        return anchor;
    }

    private void keepAnchorLoaded(Cast cast) {
        cast.level.getChunkSource().addRegionTicket(CHAIN_TICKET,anchorChunk,TICKET_RADIUS,id);
        ACTIVE.computeIfAbsent(cast.level,ignored->new HashMap<>())
                .computeIfAbsent(targetUuid,ignored->new HashMap<>()).put(id,cast.level.getGameTime()+DURATION);
    }

    private void keepTargetLoaded(Cast cast) {
        ChunkPos current=new ChunkPos(target.blockPosition());
        if(current.equals(targetChunk))return;
        var chunks=cast.level.getChunkSource();
        if(!current.equals(anchorChunk))chunks.addRegionTicket(CHAIN_TICKET,current,TICKET_RADIUS,id);
        if(targetChunk!=null&&!targetChunk.equals(anchorChunk))
            chunks.removeRegionTicket(CHAIN_TICKET,targetChunk,TICKET_RADIUS,id);
        targetChunk=current;
    }

    private void releaseTickets(Cast cast){
        var chunks=cast.level.getChunkSource();
        if(targetChunk!=null&&!targetChunk.equals(anchorChunk))
            chunks.removeRegionTicket(CHAIN_TICKET,targetChunk,TICKET_RADIUS,id);
        chunks.removeRegionTicket(CHAIN_TICKET,anchorChunk,TICKET_RADIUS,id);
        var level=ACTIVE.get(cast.level);
        if(level!=null){
            var marks=level.get(targetUuid);
            if(marks!=null){
                marks.remove(id);
                if(marks.isEmpty())level.remove(targetUuid);
            }
            if(level.isEmpty())ACTIVE.remove(cast.level);
        }
    }

    public static boolean preventsDespawn(Entity entity) {
        if(!(entity.level() instanceof ServerLevel level))return false;
        var targets=ACTIVE.get(level);
        var marks=targets==null?null:targets.get(entity.getUUID());
        if(marks==null)return false;
        // Include tick 160 until the end-of-world job executes the guaranteed return.
        return marks.values().stream().anyMatch(end->end>=level.getGameTime());
    }

    static void stop(ServerLevel level){ACTIVE.remove(level);}

    private boolean safe(Cast cast, Vec3 at) {
        var box = target.getBoundingBox().move(at.subtract(target.position()));
        return box.minY >= cast.level.getMinBuildHeight() && box.maxY <= cast.level.getMaxBuildHeight()
                && cast.level.getWorldBorder().isWithinBounds(box)
                && cast.level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ),
                        BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                && cast.canPlace(target, at);
    }

    private static List<Vec3> nearby() {
        var offsets = new ArrayList<Vec3>();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    if (dx != 0 || dy != 0 || dz != 0) { offsets.add(new Vec3(dx * .5, dy, dz * .5)); }
                }
            }
        }
        offsets.sort(Comparator.comparingDouble(Vec3::lengthSqr).thenComparingDouble(offset -> Math.abs(offset.y))
                .thenComparingDouble(offset -> -offset.y));
        return List.copyOf(offsets);
    }

    private void refreshViewers(Cast cast, int age) {
        var cue = cue(LoopStage.ANCHOR, age);
        // A viewer next to either end, or along the extended chain, should see the
        // current position even when the target is no longer tracked from the anchor.
        for(var viewer:cast.level.players()){
            if(viewer==cast.player||distanceToSegmentSquared(viewer.position(),anchor,endpoint)<=VIEW_RADIUS*VIEW_RADIUS)
                viewers.add(viewer);
        }
        for(var viewer:viewers){
            if (!viewer.hasDisconnected() && viewer.level() == cast.level) { ArcaneVisuals.temporalLoop(viewer, cue); }
        }
    }

    public static double distanceToSegmentSquared(Vec3 point,Vec3 start,Vec3 end){
        Vec3 delta=end.subtract(start);
        double length=delta.lengthSqr();
        double t=length<1e-9?0:Math.max(0,Math.min(1,point.subtract(start).dot(delta)/length));
        return point.distanceToSqr(start.add(delta.scale(t)));
    }

    private void finish(Cast cast, LoopStage stage) {
        releaseTickets(cast);
        viewers.addAll(PlayerLookup.around(cast.level, anchor, VIEW_RADIUS));
        var cue = cue(stage, 0);
        for (var viewer : viewers) {
            if (!viewer.hasDisconnected() && viewer.level() == cast.level) { ArcaneVisuals.temporalLoop(viewer, cue); }
        }
        if (stage == LoopStage.RETURN) {
            cast.sound(SoundEvents.CHAIN_PLACE, anchor, .95F, 1.37F);
            cast.sound(SoundEvents.ANVIL_LAND, anchor, .24F, 1.82F);
        } else {
            cast.sound(SoundEvents.CHAIN_BREAK, anchor, .85F, 1.28F);
        }
    }

    private ArcaneVisuals.LoopAnchor cue(LoopStage stage, int age) {
        return new ArcaneVisuals.LoopAnchor(id, target.getId(), castPlayerId, stage, age, anchor, endpoint);
    }

    private Vec3 torso() {
        return target.position().add(0, target.getBbHeight() * TORSO_HEIGHT, 0);
    }
}
