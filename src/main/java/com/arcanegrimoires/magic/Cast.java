package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.mixin.InvulnerabilityWindow;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.ArcaneVisuals;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntPredicate;

public final class Cast {
    /** Player-only abilities use player; the shared water spells use caster. */
    public final ServerPlayer player;
    public final LivingEntity caster;
    public final ServerLevel level;
    public final AbstractGrimoire book;
    public final Vec3 eye;
    public final Vec3 look;
    public final Vec3 forward;
    public final Vec3 right;
    public final long visualSequence;
    private final DustParticleOptions dust;
    private final int visualSlot;
    private final float damageScale;
    public final float bondPower;
    private final double radiusScale;
    /** The technique behind the blow being dealt right now, so that a death can be credited to it. */
    private static Cast striking;
    private Vec3 visualImpact;
    private Vec3 visualFocus;
    private Vec3 visualFacing;
    private boolean visualHeavyImpact;
    private final List<ArcaneVisuals.ChainLink> chain = new ArrayList<>(4);
    private long lastVisualImpact = Long.MIN_VALUE;
    private long particleTick = Long.MIN_VALUE;
    private int particleBudget;
    private ChannelTrial.Result channelResult;
    public ChannelTrial.Result channelResult() { return channelResult; }

    private boolean successful = true;

    public Cast(ServerPlayer player, AbstractGrimoire book) {
        this(player, book, -1);
    }

    public Cast(ServerPlayer player, AbstractGrimoire book, int visualSlot) {
        this(player, player, book, visualSlot, player.getLookAngle(), 1F, 1);
    }

    public static Cast ultimate(ServerPlayer player, AbstractGrimoire book, ChannelTrial.Result result) {
        var cast = new Cast(player, player, book, ChannelTrial.SLOT, player.getLookAngle(), result.damage, result.radius);
        cast.channelResult = result;
        return cast;
    }

    public double radiusScale() { return radiusScale; }
    public double radius(double base) { return base * radiusScale; }
    double radiusSquared(double base) { return radius(base) * radius(base); }

    /** @param power how much of the damage of a player's spell this one does */
    Cast(ElementalMageEntity mage, LivingEntity target, AbstractGrimoire book, float power) {
        this(null, mage, book, -1, target.getBoundingBox().getCenter().subtract(mage.getEyePosition()).normalize(), power, 1);
    }

    private Cast(ServerPlayer player, LivingEntity caster, AbstractGrimoire book, int visualSlot, Vec3 direction, float damageScale, double radiusScale) {
        this.player = player;
        this.caster = caster;
        this.level = (ServerLevel) caster.level();
        this.book = book;
        this.visualSlot = visualSlot;
        bondPower = player == null ? 1 : com.arcanegrimoires.data.GrimoireHolder.of(player).bond(book.id).power();
        this.damageScale = damageScale * bondPower;
        this.radiusScale = radiusScale;
        visualSequence = level.getGameTime();
        eye = caster.getEyePosition();
        look = direction;
        Vec3 horizontal = direction.multiply(1, 0, 1).normalize();
        forward = player != null || horizontal.lengthSqr() < .001 ? Vec3.directionFromRotation(0, caster.getYRot()) : horizontal;
        right = new Vec3(-forward.z, 0, forward.x);
        int color = book.color;
        dust = new DustParticleOptions(new Vector3f((color >> 16 & 255) / 255F, (color >> 8 & 255) / 255F,
                (color & 255) / 255F), .62F);
    }

    public boolean successful() { return successful; }
    public float scaledDamage(float amount) { return amount * damageScale * com.arcanegrimoires.charm.Charms.power(caster); }
    public boolean validCaster() {
        return caster.isAlive() && !caster.isRemoved() && caster.level() == level && (player == null || !player.hasDisconnected());
    }

    Vec3 currentAim() {
        if (caster instanceof net.minecraft.world.entity.Mob mage && mage.getTarget() != null && enemy(mage.getTarget())) {
            return mage.getTarget().getBoundingBox().getCenter().subtract(caster.getEyePosition()).normalize();
        }
        return player == null ? look : player.getLookAngle().normalize();
    }
    public Vec3 visualImpact() { return visualImpact; }
    public Vec3 visualFocus() { return visualFocus; }
    public Vec3 visualFacing() { return visualFacing == null ? look : visualFacing; }
    public boolean visualHeavyImpact() { return visualHeavyImpact; }
    public void focusVisual(Vec3 point) { visualFocus = point; }
    void focusVisual(Vec3 point, Vec3 facing) {
        focusVisual(point);
        visualFacing = facing;
    }

    void wallIntercept(Vec3 point) {
        if (visualSlot >= 0 && player.level() == level) { ArcaneVisuals.wallIntercept(this, visualSlot, point); }
    }
    public List<ArcaneVisuals.ChainLink> visualChain() { return List.copyOf(chain); }
    public void markChainLink(LivingEntity target) {
        if (chain.size() < 4) { chain.add(new ArcaneVisuals.ChainLink(target.getId(), target.getBoundingBox().getCenter())); }
    }

    public void fail(String reason) {
        successful = false;
        if (player != null) ArcaneNetwork.tell(player, reason);
    }

    public Vec3 aim(double distance) {
        Vec3 point = level.clip(new ClipContext(eye, eye.add(look.scale(distance)), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster)).getLocation();
        focusVisual(point);
        return point;
    }

    public LivingEntity target(double reach) {
        return aimedEnemy(eye, aim(reach), 0.68);
    }

    /** First enemy the crosshair crosses before reaching {@code end}, or null. */
    LivingEntity aimedEnemy(Vec3 from, Vec3 end, double width) {
        var hits = hits(from, end, width);
        return hits.isEmpty() ? null : hits.getFirst();
    }

    /** Where an area spell lands: on the enemy in the crosshair, or on the block behind when there is none. */
    public Vec3 aimGround(double distance) {
        LivingEntity enemy = target(distance);
        if (enemy == null) { return ground(aim(distance)); }
        Vec3 feet = enemy.position();
        var floor = floorBelow(enemy, 2.5);
        Vec3 point = floor.getType() == HitResult.Type.MISS ? feet : floor.getLocation().add(0, 0.05, 0);
        focusVisual(point);
        return point;
    }

    /** Starts at the feet of the target, so a roof over its head is never mistaken for the floor. */
    BlockHitResult floorBelow(LivingEntity target, double depth) {
        Vec3 feet = target.position();
        return level.clip(new ClipContext(feet.add(0, 0.3, 0), feet.add(0, -depth, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
    }

    /** Point seen under the crosshair, on an enemy or on a block. */
    public Vec3 aimPoint(double distance) {
        Vec3 end = aim(distance);
        return firstContact(eye, end).orElse(end);
    }

    /** Direction for a projectile that does not leave from the eyes, so it still meets the enemy in the crosshair. */
    Vec3 aimFrom(Vec3 start, double distance) {
        Vec3 end = clip(eye, eye.add(look.scale(distance)));
        LivingEntity enemy = aimedEnemy(eye, end, 0.3);
        return enemy == null ? look : bodyPoint(enemy, eye, end).subtract(start).normalize();
    }

    /** Point of the body closest to the line of sight. */
    static Vec3 bodyPoint(LivingEntity target, Vec3 from, Vec3 to) {
        AABB box = target.getBoundingBox();
        Vec3 center = box.getCenter(), sight = to.subtract(from).normalize();
        Vec3 near = from.add(sight.scale(Math.max(0, center.subtract(from).dot(sight))));
        return new Vec3(Math.clamp(near.x, box.minX, box.maxX), Math.clamp(near.y, box.minY, box.maxY),
                Math.clamp(near.z, box.minZ, box.maxZ));
    }

    public List<LivingEntity> enemies(Vec3 center, double baseRadius) {
        double radius = radius(baseRadius);
        return level.getEntitiesOfClass(LivingEntity.class,
                new AABB(center, center).inflate(radius),
                entity -> enemy(entity) && entity.position().distanceToSqr(center) <= radius * radius);
    }

    public boolean enemy(LivingEntity entity) {
        return player != null ? SpellEffects.validTarget(player, entity) : ((GrimoireMage) caster).spellEnemy(entity);
    }

    boolean allied(LivingEntity entity) {
        return entity == caster || caster.isAlliedTo(entity)
                || (player != null && (SpellEffects.alliedSummon(player, entity)
                    || entity instanceof ServerPlayer other && (!level.getServer().isPvpAllowed() || !player.canHarmPlayer(other))))
                || (player == null && entity instanceof GrimoireMage);
    }

    public boolean hostileProjectile(Projectile projectile) {
        return !projectile.isRemoved() && (!(projectile.getOwner() instanceof LivingEntity owner) || enemy(owner));
    }

    public List<Projectile> projectiles(Vec3 center, double radius) {
        return level.getEntitiesOfClass(Projectile.class, new AABB(center, center).inflate(radius),
                this::hostileProjectile);
    }

    public List<LivingEntity> hits(Vec3 from, Vec3 to, double width) {
        return projectileContacts(from, to, width).stream().map(ProjectileContact::entity).toList();
    }

    Optional<Vec3> firstContact(Vec3 from, Vec3 to) {
        return firstContact(from, to, 0);
    }

    Optional<Vec3> firstContact(Vec3 from, Vec3 to, double width) {
        var hits = projectileContacts(from, to, width);
        return hits.isEmpty() ? Optional.empty() : Optional.of(hits.getFirst().point());
    }

    record ProjectileContact(LivingEntity entity, Vec3 point) {}

    List<ProjectileContact> projectileContacts(Vec3 from, Vec3 to, double width) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(width), this::enemy)
                .stream().map(entity -> {
                    AABB hitbox = entity.getBoundingBox().inflate(width);
                    return hitbox.contains(from) ? new ProjectileContact(entity, from)
                            : hitbox.clip(from, to).map(at -> new ProjectileContact(entity, at)).orElse(null);
                }).filter(java.util.Objects::nonNull).sorted(Comparator.comparingDouble(contact -> contact.point().distanceToSqr(from)))
                .toList();
    }

    static boolean spellHit(ServerPlayer owner, String id, LivingEntity target, DamageSource source, float damage) {
        boolean eligible = owner != null && damage > 0 && SpellEffects.validTarget(owner, target)
                && (SpiritAffinity.opponent(owner, target)
                    || target instanceof com.arcanegrimoires.coliseum.ColossusPartEntity
                    || target instanceof net.minecraft.world.entity.Mob mob && mob.getTarget() == owner && !owner.isAlliedTo(target));
        boolean hit = target.hurt(source, damage);
        if (hit && eligible) {
            var data = com.arcanegrimoires.data.GrimoireHolder.of(owner);
            int before = data.level;
            if (data.train(id, owner.level().getGameTime())) {
                if (data.level > before) ArcaneNetwork.tell(owner, "message.arcane_grimoires.level_up", data.level);
                ArcaneNetwork.send(owner);
            }
        }
        return hit;
    }

    boolean strike(LivingEntity enemy, DamageSource source, float amount) {
        Cast outer = striking;
        striking = this;
        try { return spellHit(player, book.id, enemy, source, scaledDamage(amount)); }
        finally { striking = outer; }
    }

    /** Credits the technique that felled this enemy, if it was one of the caster's. */
    static void felled(ServerPlayer killer, LivingEntity fallen) {
        if (striking != null && striking.player == killer) {
            com.arcanegrimoires.page.ForbiddenPages.felled(killer, striking.book, striking.visualSlot, fallen);
        }
    }

    public boolean damage(LivingEntity enemy, float amount) {
        if (!enemy(enemy) || !strike(enemy, level.damageSources().mobAttack(caster), amount)) { return false; }
        impact(enemy, amount);
        ElementalCombos.touch(this, enemy);
        return true;
    }

    /** Counts as an explosion, for blast protection and for whatever else cares. */
    public void blastDamage(LivingEntity enemy, float amount) {
        if (enemy(enemy) && spellHit(player, book.id, enemy, level.damageSources().explosion(caster, caster), scaledDamage(amount))) { impact(enemy, amount); }
    }

    public void magicDamage(LivingEntity enemy, float amount) {
        if (enemy(enemy)) {
            if (strike(enemy, level.damageSources().indirectMagic(caster, caster), amount)) {
                impact(enemy, amount);
                ElementalCombos.touch(this, enemy);
            }
        }
    }

    /**
     * Damage from a type that ignores the invulnerability window. The victim's window is left as it was,
     * so these hits neither lose damage nor absorb part of the caster's next ordinary attack.
     */
    boolean piercingDamage(LivingEntity enemy, float amount, DamageSource source) {
        if (!enemy(enemy)) { return false; }
        var window = (InvulnerabilityWindow) enemy;
        int time = enemy.invulnerableTime;
        float last = window.arcane$getLastHurt();
        boolean hurt = strike(enemy, source, amount);
        enemy.invulnerableTime = time;
        window.arcane$setLastHurt(last);
        return hurt;
    }

    boolean spectralDamage(LivingEntity enemy, float amount) {
        if (!piercingDamage(enemy, amount, SteelDamage.source(level, SteelDamage.SPECTRAL_BLADE, caster))) { return false; }
        impact(enemy, amount);
        return true;
    }

    private void impact(LivingEntity enemy, float amount) {
        if (visualSlot < 0 || player.level() != level) { return; }
        boolean heavy = amount >= 12;
        boolean firstHeavy = heavy && !visualHeavyImpact;
        visualHeavyImpact |= heavy;
        long now = level.getGameTime();
        if (!firstHeavy && lastVisualImpact != Long.MIN_VALUE && now - lastVisualImpact < 4) { return; }
        lastVisualImpact = now;
        visualImpact = enemy.getBoundingBox().getCenter();
        com.arcanegrimoires.net.ArcaneVisuals.impact(this, visualSlot, visualImpact, heavy);
    }

    public void ignite(LivingEntity enemy, int seconds) {
        if (enemy(enemy)) {
            enemy.igniteForSeconds(seconds);
            ElementalCombos.touch(this, enemy);
        }
    }

    public void buff(MobEffectInstance effect) { caster.addEffect(effect); }

    public void move(Entity entity, Vec3 velocity) {
        if (player != null && Chronostasis.deferPush(player, entity, velocity.subtract(entity.getDeltaMovement()))) { return; }
        if (player == null && SpellEffects.frozenBeforeAction(entity)) return;
        entity.setDeltaMovement(velocity);
        entity.hurtMarked = true;
    }

    public void push(Entity entity, Vec3 velocity) {
        move(entity, entity.getDeltaMovement().add(velocity));
    }

    public Vec3 ground(Vec3 proposed) {
        Vec3 upper = proposed.add(0, 4, 0);
        var hit = level.clip(new ClipContext(upper, proposed.add(0, -8, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster));
        return hit.getType() == HitResult.Type.MISS ? proposed : hit.getLocation().add(0, 0.05, 0);
    }

    public boolean blink(Vec3 destination) {
        if (!canPlace(player, destination)) {
            return false;
        }
        player.teleportTo(destination.x, destination.y, destination.z);
        player.resetFallDistance();
        return true;
    }

    public boolean canPlace(Entity entity, Vec3 destination) {
        var pos = BlockPos.containing(destination);
        return level.isInWorldBounds(pos) && level.hasChunkAt(pos) && level.getWorldBorder().isWithinBounds(pos)
                && level.noBlockCollision(entity, entity.getBoundingBox().move(destination.subtract(entity.position())));
    }

    public Vec3 clip(Vec3 from, Vec3 to) {
        return level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, caster)).getLocation();
    }

    public List<LivingEntity> allies(Vec3 center, double baseRadius) {
        double radius = radius(baseRadius);
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius),
                entity -> entity.isAlive() && (entity == player || player.isAlliedTo(entity)
                        || entity instanceof ServerPlayer other && !player.canHarmPlayer(other)
                        || SpellEffects.alliedSummon(player, entity))
                        && entity.position().distanceToSqr(center) <= radius * radius);
    }

    public ServerPlayer aimedAlly(double reach) {
        Vec3 end = clip(eye, eye.add(look.scale(reach)));
        var hit = ProjectileUtil.getEntityHitResult(level, player, eye, end,
                new AABB(eye, end).inflate(1), entity -> entity.isAlive() && !entity.isSpectator() && entity.isPickable(), 0);
        if (hit != null && hit.getEntity() instanceof ServerPlayer other
                && (player.isAlliedTo(other) || !player.canHarmPlayer(other))) {
            return other;
        }
        return null;
    }

    public void effect(LivingEntity target, net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> type,
                       int duration, int amplifier) {
        if (target == caster || enemy(target)) {
            target.addEffect(new MobEffectInstance(type, duration > 0 ? Math.max(1,Math.round(duration*bondPower)) : duration, amplifier), caster);
        }
    }

    public LivingEntity requireTarget(double reach) {
        LivingEntity target = target(reach);
        if (target == null) { fail("message.arcane_grimoires.target_required"); }
        return target;
    }

    public void later(int ticks, IntPredicate step) { schedule(ticks, step, () -> {}, true); }

    void schedule(int ticks, IntPredicate step, Runnable finish, boolean pauseWhenFrozen) {
        if (player != null) MagicRuntime.schedule(player, ticks, step, finish, pauseWhenFrozen);
        else MagicRuntime.scheduleWorld(level, ticks, age -> validCaster() && SpellEffects.canAttack(caster) && step.test(age), finish);
    }

    public void sound(SoundEvent sound, Vec3 at, float volume, float pitch) {
        level.playSound(null, at.x, at.y, at.z, sound, SoundSource.PLAYERS, volume, pitch);
    }

    public void particles(ParticleOptions particle, Vec3 at, int count, double spread, double speed) {
        long now = level.getGameTime();
        if (particleTick != now) {
            particleTick = now;
            particleBudget = 20;
        }
        int visible = Math.min(particleBudget, Math.min(6, (count + 3) / 4));
        if (visible <= 0) { return; }
        particleBudget -= visible;
        level.sendParticles(particle, at.x, at.y, at.z, visible, spread * .58, spread * .58, spread * .58, speed * .48);
    }

    public void fx(Vec3 at, int count) {
        particles(book.particle, at, count, 0.19, 0.025);
        if (count > 9) { particles(dust, at, count / 3, 0.14, 0.012); }
    }

    public void ring(Vec3 center, double baseRadius, int points, float rotation) {
        double radius = radius(baseRadius);
        points = Math.min(9, (points + 2) / 3);
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points + rotation;
            Vec3 p = center.add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
            particles(dust, p, 1, 0.014, 0.004);
        }
    }

    public void trace(Vec3 a, Vec3 b, int count) {
        count = Math.min(9, (count + 2) / 3);
        for (int i = 0; i < count; i++) {
            particles(dust, a.lerp(b, i / (double) Math.max(1, count - 1)), 1, 0.022, 0.006);
        }
    }

    public void fall(ArcaneVisuals.DropForm form, Vec3 target, Vec3 launchOffset, int delay, int flight, Runnable impact) {
        showSkyDrop(form, target, launchOffset, delay, flight);
        later(delay + flight + 1, age -> {
            if (age == delay + flight) { impact.run(); }
            return true;
        });
    }

    public void showSkyDrop(ArcaneVisuals.DropForm form, Vec3 target, Vec3 launchOffset, int delay, int flight) {
        if (visualSlot >= 0 && player.level() == level) { ArcaneVisuals.skyDrop(this, form, target, launchOffset, delay, flight); }
    }

    void sparkTrace(int bolt, int step, Vec3 from, Vec3 to, boolean impact) {
        if (visualSlot >= 0 && player.level() == level) { ArcaneVisuals.sparkTrace(this, bolt, step, from, to, impact); }
    }

    public void arc(Vec3 origin, double range, double halfWidth) {
        for (int i = -2; i <= 2; i++) {
            double u = i / 2.0;
            Vec3 p = origin.add(look.scale(range - u * u * 0.48)).add(right.scale(u * halfWidth));
            particles(dust, p, 1, 0.036, 0.005);
        }
    }

    public void projectile(Vec3 start, Vec3 direction, double speed, double range, double width, boolean piercing,
                           Consumer<LivingEntity> hit, Consumer<Vec3> trail) {
        projectile(start, direction, speed, range, width, piercing, hit, trail, null);
    }

    @FunctionalInterface
    interface ProjectileTrace {
        void draw(int step, Vec3 from, Vec3 to, boolean impact);
    }

    void tracedProjectile(Vec3 start, Vec3 direction, double speed, double range, double width,
                          Consumer<LivingEntity> hit, ProjectileTrace trace) {
        projectile(start, direction, speed, range, width, false, hit, ignored -> {}, trace);
    }

    void projectile(Vec3 start, Vec3 direction, double speed, double range, double width, boolean piercing,
                            Consumer<LivingEntity> hit, Consumer<Vec3> trail, ProjectileTrace trace) {
        Vec3 velocity = direction.normalize().scale(speed);
        if (velocity.lengthSqr() < 0.0001) {
            return;
        }
        Set<Integer> damaged = new HashSet<>();
        Vec3[] cursor = {start};
        int[] redirectDelay = {0};
        later((int) Math.ceil(range / speed), age -> {
            Vec3 from = cursor[0];
            Vec3 to = from.add(velocity);
            var block = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, caster));
            Vec3 impact = block.getLocation();
            var route = age >= redirectDelay[0] ? SpatialPortals.route(level, from, impact, velocity) : null;
            if (route != null) { impact = route.crossing(); }
            if (IceCrown.intercept(level,from,impact)!=null) return false;
            Vec3 fallen = GravityWell.catches(this, from, impact);
            if (fallen != null) {
                if (trace != null) { trace.draw(age, from, fallen, true); }
                return false;
            }
            trail.accept(from.lerp(impact, 0.55));
            for (var contact : projectileContacts(from, impact, width)) {
                if (damaged.add(contact.entity().getId())) {
                    hit.accept(contact.entity());
                    if (!piercing) {
                        if (trace != null) { trace.draw(age, from, contact.point(), true); }
                        return false;
                    }
                }
            }
            boolean blocked = route == null && block.getType() != HitResult.Type.MISS;
            if (trace != null) { trace.draw(age, from, impact, blocked); }
            if (route != null) {
                cursor[0] = route.exit();
                redirectDelay[0] = age + 3;
                return true;
            }
            cursor[0] = to;
            return !blocked;
        });
    }
}
