package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.ArcaneVisuals;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRotateHeadPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class Chronostasis {
    public static final int DEPLOY_TICKS = 80;
    public static final int DURATION = TimeSpells.CHRONOSTASIS_TICKS, CRACK_AT = DURATION - 20, SHARD_TICKS = 24;
    public static final int SYNCHRONY_TICKS = 90;
    public static final double RADIUS = 35;
    private static final Map<ServerLevel, List<Chronostasis>> WORLDS = new IdentityHashMap<>();
    private static long nextId;

    private record Debt(float damage, DamageSource source, Vec3 push) {
        private static final Debt EMPTY = new Debt(0, null, Vec3.ZERO);
        Debt add(float amount, DamageSource cause, Vec3 impulse) {
            return new Debt(damage + amount, cause == null ? source : cause, push.add(impulse));
        }
    }

    private record Synchrony(int start, int end, Vec3 origin, Set<ServerPlayer> viewers) {}

    private final Cast cast;
    private final long id = ++nextId;
    private final long start;
    private final Vec3 center, invocationOrigin;
    private final AABB bounds;
    private final Set<Entity> frozen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<LivingEntity, Debt> debts = new HashMap<>();
    private final Map<ServerPlayer, ArcaneVisuals.ChronoPose> immunePoses = new IdentityHashMap<>();
    private final Map<ServerPlayer, Set<ServerPlayer>> heldViews = new IdentityHashMap<>();
    /** Temporary, field-local immunity. It must not grant immunity to other domains or other spells. */
    private final Map<ServerPlayer, Synchrony> synchronies = new IdentityHashMap<>();
    private final Set<ServerPlayer> viewers = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean released;

    private Chronostasis(Cast cast, Vec3 center) {
        this.cast = cast;
        this.center = center;
        invocationOrigin = cast.player.position();
        start = cast.level.getGameTime() + DEPLOY_TICKS;
        bounds = new AABB(center, center).inflate(RADIUS);
    }

    static void cast(Cast cast) {
        Vec3 center = cast.ground(cast.aim(19));
        cast.focusVisual(center);
        var field = new Chronostasis(cast, center);
        WORLDS.computeIfAbsent(cast.level, ignored -> new ArrayList<>()).add(field);
        field.syncZone(-DEPLOY_TICKS, true);
        cast.sound(SoundEvents.BELL_RESONATE, field.invocationOrigin, 1.4F, .57F);
    }

    private int age() { return (int) (cast.level.getGameTime() - start); }
    private boolean active() { return !released && age() >= 0 && age() < DURATION; }
    private boolean inside(Entity entity) { return entity.position().distanceToSqr(center) <= RADIUS * RADIUS; }

    private boolean immune(ServerPlayer player) {
        return player == cast.player || TimeSpells.hasEternalClock(player) || synchronies.containsKey(player);
    }

    static int synchronyEnd(int age) { return Math.min(DURATION, age + SYNCHRONY_TICKS); }

    static boolean allied(ServerPlayer owner, ServerPlayer target) {
        // A real team/party relation, not merely being on a server with PvP disabled.
        return owner != target && (owner.isAlliedTo(target) || target.isAlliedTo(owner));
    }

    static Chronostasis activeOwnedBy(ServerPlayer owner) {
        var fields = WORLDS.get(owner.level());
        if (fields == null) return null;
        return fields.stream().filter(field -> field.active() && field.cast.player == owner)
                .max(java.util.Comparator.comparingLong(field -> field.id)).orElse(null);
    }

    /** Validate without modifying health, mana, cooldowns, marks, or inventory. */
    String synchronyFailure(ServerPlayer ally) {
        if (!active()) return "Sincronía Temporal requiere tu Cronostasis Absoluta activa.";
        expireSynchronies();
        if (ally == null || !validPlayer(ally) || !allied(cast.player, ally) || !inside(ally))
            return "Apuntá a un aliado de tu equipo dentro del dominio (18 bloques).";
        if (immune(ally)) return "Ese aliado ya puede moverse dentro de tu Cronostasis.";
        if (SpellEffects.ownMarkRemaining(ally, SpellEffects.Mark.FROZEN) > 0)
            return "Ese aliado está congelado por otro efecto temporal.";
        var fields = WORLDS.get(cast.level);
        if (fields != null && fields.stream().anyMatch(field -> field != this && field.active()
                && (field.frozen.contains(ally) || field.eligible(ally))))
            return "Ese aliado está atrapado en otro dominio.";
        return null;
    }

    private boolean validPlayer(ServerPlayer player) {
        return player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && !player.hasDisconnected() && !player.isChangingDimension() && player.level() == cast.level;
    }

    void grantSynchrony(ServerPlayer ally, Vec3 hand) {
        int now = age();
        var sync = new Synchrony(now, synchronyEnd(now), hand,
                Collections.newSetFromMap(new IdentityHashMap<>()));
        synchronies.put(ally, sync);
        frozen.remove(ally);
        // From now on, this viewer receives vanilla position, rotation, swing and velocity packets.
        // Snap the positions that were retained before the liberation to their current real values.
        releaseViewer(ally);
        if (PlayerLookup.tracking(cast.player).contains(ally))
            ArcaneVisuals.chronoPose(ally, ArcaneVisuals.chronoPose(cast.player, id, false));
        ArcaneVisuals.chronoFreeze(ally, id, false);
        immunePoses.put(ally, ArcaneVisuals.chronoPose(ally, id, true));
        // Other captives continue seeing this ally stationary at the instant they were liberated.
        for (var entity : frozen) {
            if (entity instanceof ServerPlayer viewer && validPlayer(viewer)
                    && PlayerLookup.tracking(ally).contains(viewer)) hold(viewer, ally);
        }
        sendSynchrony(ally, sync, false);
    }

    private void releaseViewer(ServerPlayer viewer) {
        var subjects = heldViews.remove(viewer);
        if (subjects == null || !validPlayer(viewer)) return;
        for (var subject : subjects) {
            if (validPlayer(subject)) ArcaneVisuals.chronoPose(viewer, ArcaneVisuals.chronoPose(subject, id, false));
        }
    }

    private void sendSynchrony(ServerPlayer ally, Synchrony sync, boolean end) {
        sync.viewers.addAll(PlayerLookup.around(cast.level, center, 92));
        if (ally.level() == cast.level && !ally.isRemoved())
            sync.viewers.addAll(PlayerLookup.tracking(ally));
        sync.viewers.add(cast.player);
        sync.viewers.add(ally);
        for (var viewer : sync.viewers) {
            if (!viewer.hasDisconnected() && viewer.level() == cast.level)
                sendSynchrony(viewer, ally, sync, end);
        }
    }

    private void sendSynchrony(ServerPlayer viewer, ServerPlayer ally, Synchrony sync, boolean end) {
        ArcaneVisuals.chronoSynchrony(viewer, new ArcaneVisuals.ChronoSynchrony(id, cast.player.getId(), ally.getId(),
                Math.max(0, age() - sync.start), end ? 0 : Math.max(0, sync.end - age()), sync.origin));
    }

    private void expireSynchronies() {
        if (synchronies.isEmpty()) return;
        for (var ally : List.copyOf(synchronies.keySet())) {
            Synchrony sync = synchronies.get(ally);
            if (age() < sync.end && validPlayer(cast.player) && validPlayer(ally) && allied(cast.player, ally)) continue;
            synchronies.remove(ally);
            sendSynchrony(ally, sync, true);
            if (validPlayer(ally) && TimeSpells.hasEternalClock(ally)) continue;
            immunePoses.remove(ally);
            // Stop retaining the old immune pose before broadcasting a new real freeze.
            for (var entry : heldViews.entrySet()) {
                if (entry.getValue().remove(ally) && validPlayer(entry.getKey()) && validPlayer(ally))
                    ArcaneVisuals.chronoPose(entry.getKey(), ArcaneVisuals.chronoPose(ally, id, false));
            }
            if (validPlayer(ally) && eligible(ally)) {
                // A running or jumping ally stops where they are, not at the old frozen location.
                ally.setDeltaMovement(Vec3.ZERO);
                ally.hurtMarked = true;
                freeze(ally);
                // For this newly frozen viewer use NOW, not the original pause snapshot.
                for (var subject : immunePoses.keySet()) {
                    if (validPlayer(subject) && PlayerLookup.tracking(subject).contains(ally))
                        hold(ally, subject, ArcaneVisuals.chronoPose(subject, id, true));
                }
            }
        }
    }

    private void collect() {
        for (var player : cast.level.players()) {
            if (player.isAlive() && !player.isSpectator() && immune(player) && inside(player)) {
                immunePoses.computeIfAbsent(player, subject -> ArcaneVisuals.chronoPose(subject, id, true));
            }
        }
        for (var entity : cast.level.getEntities(cast.player, bounds, this::eligible)) {
            if (entity instanceof Projectile projectile && projectile.tickCount == 0 && age() > 0) { launched(projectile); }
            else { freeze(entity); }
        }
        for (var entity : frozen) {
            if (entity instanceof ServerPlayer viewer && viewer.isAlive() && !viewer.hasDisconnected()) {
                for (var subject : immunePoses.keySet()) {
                    if (subject.isAlive() && subject.level() == cast.level && PlayerLookup.tracking(subject).contains(viewer)) {
                        hold(viewer, subject);
                    }
                }
            }
        }
    }

    private boolean eligible(Entity entity) {
        return entity.isAlive() && !entity.isSpectator() && inside(entity)
                && switch (entity) {
                    case ServerPlayer player -> !immune(player);
                    case LivingEntity ignored -> true;
                    case Projectile ignored -> true;
                    case ItemEntity ignored -> true;
                    case FallingBlockEntity ignored -> true;
                    default -> false;
                };
    }

    private void freeze(Entity entity) {
        if (!frozen.add(entity)) { return; }
        if (entity.isPassenger()) { entity.stopRiding(); }
        if (entity.isVehicle()) { entity.ejectPassengers(); }
        if (entity instanceof LivingEntity living) { living.stopUsingItem(); }
        ArcaneVisuals.chronoFreeze(entity, id, true);
    }

    private void hold(ServerPlayer viewer, ServerPlayer subject) {
        hold(viewer, subject, immunePoses.get(subject));
    }

    private void hold(ServerPlayer viewer, ServerPlayer subject, ArcaneVisuals.ChronoPose pose) {
        if (pose == null) return;
        if (heldViews.computeIfAbsent(viewer, ignored -> Collections.newSetFromMap(new IdentityHashMap<>())).add(subject)) {
            ArcaneVisuals.chronoPose(viewer, pose);
        }
    }

    public static int remaining(Entity entity) {
        var fields = WORLDS.get(entity.level());
        if (fields == null) { return 0; }
        int remain = 0;
        for (var field : fields) {
            if (!field.active()) continue;
            field.expireSynchronies();
            if (field.frozen.contains(entity)) { remain = Math.max(remain, DURATION - field.age()); }
        }
        return remain;
    }

    static boolean freezeOnEntry(Entity entity) {
        var fields = WORLDS.get(entity.level());
        if (fields == null) { return false; }
        boolean captured = false;
        for (var field : fields) {
            if (!field.active()) continue;
            field.expireSynchronies();
            if (field.eligible(entity)) {
                field.freeze(entity);
                captured = true;
            }
        }
        return captured;
    }

    public static void launched(Projectile projectile) {
        var fields = WORLDS.get(projectile.level());
        if (fields == null || projectile.tickCount != 0) { return; }
        for (var field : fields) {
            if (!field.active() || !field.eligible(projectile) || field.frozen.contains(projectile)) { continue; }
            Vec3 from = projectile.position();
            Vec3 step = projectile.getDeltaMovement().normalize();
            Vec3 end = field.cast.clip(from, from.add(step));
            var hit = ProjectileUtil.getEntityHitResult(field.cast.level, projectile, from, end,
                    new AABB(from, end).inflate(.35), entity -> entity != projectile.getOwner() && entity.canBeHitByProjectile(), 0);
            if (hit != null) { end = hit.getLocation(); }
            double path = from.distanceTo(end);
            projectile.setPos(from.add(step.scale(path < .999 ? Math.max(0, path - .06) : path)));
            field.freeze(projectile);
            return;
        }
    }

    public static boolean retain(ServerPlayer viewer, Entity subject, Packet<?> packet) {
        if (!viewer.isAlive() || !(subject instanceof ServerPlayer player) || !(packet instanceof ClientboundMoveEntityPacket
                || packet instanceof ClientboundTeleportEntityPacket || packet instanceof ClientboundRotateHeadPacket
                || packet instanceof ClientboundAnimatePacket animation && (animation.getAction() == 0 || animation.getAction() == 3)
                || packet instanceof ClientboundSetEntityMotionPacket)) { return false; }
        var fields = WORLDS.get(viewer.level());
        if (fields == null) { return false; }
        for (var field : fields) {
            if (!field.active()) continue;
            field.expireSynchronies();
            if (field.frozen.contains(viewer) && field.immunePoses.containsKey(player)) {
                field.hold(viewer, player);
                return true;
            }
        }
        return false;
    }

    public static void tracking(Entity entity, ServerPlayer viewer) {
        var fields = WORLDS.get(viewer.level());
        if (fields == null) { return; }
        for (var field : fields) {
            if (!field.active()) { continue; }
            field.expireSynchronies();
            if (field.frozen.contains(entity)) { ArcaneVisuals.chronoPose(viewer, ArcaneVisuals.chronoPose(entity, field.id, true)); }
            if (entity instanceof ServerPlayer subject && field.frozen.contains(viewer) && field.immunePoses.containsKey(subject)) {
                field.hold(viewer, subject);
            }
            if (entity instanceof ServerPlayer subject && field.synchronies.containsKey(subject)) {
                var sync = field.synchronies.get(subject);
                sync.viewers.add(viewer);
                field.sendSynchrony(viewer, subject, sync, false);
            }
        }
    }

    private static Chronostasis debtField(ServerPlayer attacker, Entity target) {
        var fields = WORLDS.get(target.level());
        if (fields == null || attacker.level() != target.level()) { return null; }
        freezeOnEntry(target);
        for (var field : fields) {
            if (field.active() && field.frozen.contains(target) && field.immune(attacker) && field.inside(attacker)
                    && SpellEffects.canAttack(attacker)) { return field; }
        }
        return null;
    }

    static boolean deferDamage(LivingEntity target, DamageSource source, float amount) {
        if (!(source.getEntity() instanceof ServerPlayer attacker) || amount <= 0
                || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) { return false; }
        var field = debtField(attacker, target);
        if (field == null) { return false; }
        Vec3 direction = target.position().subtract(attacker.position()).multiply(1, 0, 1).normalize();
        Vec3 push = direction.scale(attacker.isSprinting() ? .54 : .38).add(0, .12, 0);
        field.addDebt(target, amount, source, push);
        return true;
    }

    static boolean deferPush(ServerPlayer attacker, Entity entity, Vec3 impulse) {
        if (!(entity instanceof LivingEntity living)) { return false; }
        var field = debtField(attacker, entity);
        if (field == null) { return false; }
        field.addDebt(living, 0, null, impulse);
        return true;
    }

    private void addDebt(LivingEntity target, float amount, DamageSource source, Vec3 push) {
        debts.put(target, debts.getOrDefault(target, Debt.EMPTY).add(amount, source, push));
    }

    static void tick(ServerLevel level) {
        var fields = WORLDS.get(level);
        if (fields == null) { return; }
        for (var field : List.copyOf(fields)) { field.tick(); }
        fields.removeIf(field -> field.released);
        if (fields.isEmpty()) { WORLDS.remove(level); }
    }

    /** Cinematic immunity is independent of the actual ten-second field. */
    public static boolean invoking(ServerPlayer player) {
        var fields=WORLDS.get(player.level());
        if(fields==null||!player.isAlive()||player.isSpectator())return false;
        return fields.stream().anyMatch(field->!field.released&&field.age()<0&&field.cast.player==player);
    }

    private void tick() {
        int age = age();
        if (age < 0) {
            if(cast.player.isAlive()&&cast.player.level()==cast.level) cast.player.setDeltaMovement(Vec3.ZERO);
            if (age % 6 == 0) syncZone(age, false);
            return;
        }
        if (age < DURATION) {
            if (age == 0) {
                syncZone(0, true);
            }
            expireSynchronies();
            collect();
            if (age == CRACK_AT || age > 0 && age % 12 == 0) { syncZone(age, age == CRACK_AT); }
        } else if (!released) { release(); }
    }

    private void syncZone(int age, boolean all) {
        for (var viewer : PlayerLookup.around(cast.level, center, 92)) {
            boolean added = viewers.add(viewer);
            if (added || all) { ArcaneVisuals.chronoZone(viewer, id, age, center, cast.forward, cast.player.getId(), invocationOrigin); }
            if (added && active()) synchronies.forEach((ally,sync) -> {
                if (sync.viewers.add(viewer)) sendSynchrony(viewer, ally, sync, false);
            });
        }
    }

    private void release() {
        released = true;
        syncZone(DURATION, true);
        synchronies.forEach((ally,sync) -> sendSynchrony(ally, sync, true));
        synchronies.clear();
        for (var viewer : cast.level.players()) {
            if (inside(viewer)) { viewer.playNotifySound(SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2F, .71F); }
        }
        heldViews.forEach((viewer, subjects) -> {
            if (!viewer.hasDisconnected() && viewer.level() == cast.level) {
                for (var subject : subjects) {
                    if (!subject.hasDisconnected() && subject.level() == cast.level) {
                        ArcaneVisuals.chronoPose(viewer, ArcaneVisuals.chronoPose(subject, id, false));
                    }
                }
            }
        });
        frozen.forEach(entity -> {
            if (!entity.isRemoved() && entity.level() == cast.level) { ArcaneVisuals.chronoFreeze(entity, id, false); }
        });
        for (var entry : debts.entrySet()) {
            var target = entry.getKey();
            var debt = entry.getValue();
            if (!target.isAlive() || target.level() != cast.level) { continue; }
            var other = WORLDS.get(cast.level).stream().filter(field -> field.active() && field.frozen.contains(target)).findFirst();
            if (other.isPresent()) { other.get().addDebt(target, debt.damage, debt.source, debt.push); continue; }
            Vec3 velocity = target.getDeltaMovement();
            if (debt.damage > 0) {
                target.invulnerableTime = 0;
                target.hurt(debt.source, debt.damage);
            }
            if (debt.push.lengthSqr() > 0 && target.isAlive()) {
                target.setDeltaMovement(velocity.add(debt.push));
                target.hurtMarked = true;
            }
        }
        heldViews.clear();
        frozen.clear();
        debts.clear();
        immunePoses.clear();
    }

    static void stop(ServerLevel level) { WORLDS.remove(level); }
}
