package com.arcanegrimoires.magic;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.data.GrimoireHolder;
import com.arcanegrimoires.data.SpellSets;
import com.arcanegrimoires.net.ArcaneNetwork;
import com.arcanegrimoires.net.StoneCue;
import com.arcanegrimoires.net.StoneCue.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Prisión Tectónica: the ground folds into a box around up to three enemies and nothing can hurt them in there, except the
 * caster's next move. The same key crushes the box; one of the caster's pillars beside it bleeds them for a while instead.
 */
public final class TectonicPrison {
    public static final int SLOT = 4, LIMIT = 3;
    /** Phases the clients follow. */
    public static final int CLOSE = 0, HOLD = 1, DRAIN = 2, CRUSH = 3, OPEN = 4;
    public static final int CLOSING = 9, HELD = 100, DRAINING = 80, BITE = 16, CRUSHING = 8;
    static final float CRUSH_DAMAGE = 14, BITE_DAMAGE = 2;
    static final double RANGE = 22, GATHER = 4.5, PILLAR_REACH = 4;
    /** A pillar that already stood there waits this long, so the key can still be chosen. */
    static final int PILLAR_DELAY = 25;
    private static final float MAX_WIDTH = 3, MAX_HEIGHT = 5;
    private static final BlockState WALL = Blocks.BARRIER.defaultBlockState();
    private static final Map<ServerPlayer, TectonicPrison> ACTIVE = new IdentityHashMap<>();
    /** The box shields its prisoners from everything but itself. */
    private static boolean biting;

    private record Prisoner(LivingEntity body, Vec3 place) {}

    private final Cast cast;
    private final BlockPos base;
    private final Vec3 center;
    private final BlockState stone;
    /** Blocks from the middle to the wall, and the height of the room. */
    private final int reach, room;
    private final List<Prisoner> prisoners = new ArrayList<>();
    private final List<BlockPos> walls = new ArrayList<>();
    private int phase = CLOSE, since;
    private boolean pressed;

    private TectonicPrison(Cast cast, BlockPos base, List<LivingEntity> caught) {
        this.cast = cast;
        this.base = base;
        center = Vec3.atBottomCenterOf(base);
        stone = Pillars.rock(cast.level, base.below());
        reach = reach(caught.size(), caught.stream().map(LivingEntity::getBbWidth).max(Float::compare).orElse(1F));
        room = room(reach, caught.stream().map(LivingEntity::getBbHeight).max(Float::compare).orElse(2F));
        for (int i = 0; i < caught.size(); i++) {
            double angle = i * Math.PI * 2 / caught.size() + .5, r = caught.size() == 1 ? 0 : .8;
            prisoners.add(new Prisoner(caught.get(i), center.add(Math.cos(angle) * r, 0, Math.sin(angle) * r)));
        }
    }

    static int reach(int prisoners, float width) { return prisoners > 1 || width > 1 ? 2 : 1; }
    static int room(int reach, float height) { return Math.max(reach + 1, (int) Math.ceil(height + .05F)); }

    /** Bosses that pass through walls, like the colossus and its parts, cannot be boxed in. */
    private static boolean fits(LivingEntity body) { return !body.noPhysics && body.getBbWidth() <= MAX_WIDTH && body.getBbHeight() <= MAX_HEIGHT; }

    public static void cast(Cast c) {
        var target = c.target(RANGE);
        if (target == null) {
            c.fail("message.arcane_grimoires.prison.target");
            return;
        }
        if (!fits(target)) {
            c.fail("message.arcane_grimoires.prison.size");
            return;
        }
        var floor = c.floorBelow(target, 6);
        if (floor.getType() == HitResult.Type.MISS) {
            c.fail("message.arcane_grimoires.stone.ground");
            return;
        }
        BlockPos base = BlockPos.containing(floor.getLocation().add(0, .05, 0));
        Vec3 heart = target.getBoundingBox().getCenter();
        var caught = new ArrayList<LivingEntity>(List.of(target));
        c.enemies(target.position(), GATHER).stream()
                .filter(e -> e != target && fits(e) && !jailed(e) && c.clip(heart, e.getBoundingBox().getCenter())
                        .distanceToSqr(e.getBoundingBox().getCenter()) < 1.0E-4)
                .sorted(Comparator.comparingDouble(target::distanceToSqr)).limit(LIMIT - 1).forEach(caught::add);
        var last = ACTIVE.get(c.player);
        if (last != null) { last.open(); }
        var prison = new TectonicPrison(c, base, caught);
        ACTIVE.put(c.player, prison);
        c.focusVisual(prison.center);
        prison.send();
        c.sound(SoundEvents.DEEPSLATE_BREAK, prison.center, 1.5F, .5F);
        c.schedule(CLOSING + HELD + DRAINING + CRUSHING + 10, age -> prison.tick(), prison::finish, false);
    }

    /** The same key again. Returns whether there was a box to act on. */
    public static boolean press(ServerPlayer player, AbstractGrimoire book, int slot) {
        var prison = slot == SLOT && "primordial_stone".equals(book.id) ? ACTIVE.get(player) : null;
        if (prison == null || prison.phase == OPEN) { return false; }
        // Once a pillar feeds on it the choice is made.
        if (prison.phase == CLOSE || prison.phase == HOLD) { prison.pressed = true; }
        return true;
    }

    static boolean jailed(LivingEntity body) {
        for (var prison : ACTIVE.values()) {
            if (prison.phase == OPEN) { continue; }
            for (var prisoner : prison.prisoners) { if (prisoner.body == body) { return true; } }
        }
        return false;
    }

    static boolean shields(LivingEntity body, DamageSource source) {
        return !biting && !ACTIVE.isEmpty() && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) && jailed(body);
    }

    static void stop(ServerPlayer player) {
        var prison = ACTIVE.get(player);
        if (prison != null) { prison.finish(); }
    }

    private void enter(int next) {
        phase = next;
        since = 0;
        send();
    }

    private void send() {
        StoneCue.send(cast, Kind.CAGE, cast.visualSequence, center, new Vec3(reach * 2 + 1, room + 1, 0), stone, phase, since);
    }

    private boolean tick() {
        if (ACTIVE.get(cast.player) != this || phase == OPEN) { return false; }
        prisoners.removeIf(p -> !p.body.isAlive() || p.body.level() != cast.level
                || phase != CLOSE && p.body.position().distanceToSqr(center) > 36 || !cast.enemy(p.body));
        if (prisoners.isEmpty()) {
            open();
            return false;
        }
        int age = since++;
        if (phase != CLOSE && age > 0 && age % 20 == 0) { send(); }
        for (var prisoner : prisoners) { MagicRuntime.restrain(prisoner.body, 3); }
        switch (phase) {
            case CLOSE -> close(age);
            case HOLD -> hold(age);
            case DRAIN -> drain(age);
            case CRUSH -> crush(age);
        }
        return phase != OPEN;
    }

    /** Drags everyone in while the walls come up behind them. */
    private void close(int age) {
        clearRing();
        for (var p : prisoners) {
            Vec3 way = p.place.subtract(p.body.position());
            if (age >= CLOSING - 2) {
                if (way.horizontalDistance() > .12 || Math.abs(way.y) > .6) { p.body.teleportTo(p.place.x, p.place.y, p.place.z); }
                cast.move(p.body, Vec3.ZERO);
            } else {
                cast.move(p.body, way.scale(1.0 / (CLOSING - 1 - age)).add(0, .04, 0));
            }
        }
        if (age % 2 == 0) { Pillars.dust(cast.level, stone, center.add(0, .4, 0), 24, reach * .7); }
        if (age < CLOSING - 1) { return; }
        build();
        cast.sound(SoundEvents.DEEPSLATE_PLACE, center, 1.8F, .5F);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), center, .5F, 1.3F);
        enter(HOLD);
        ArcaneNetwork.tell(cast.player, "message.arcane_grimoires.prison.hint", key());
    }

    /** The key that holds this technique in the set the caster is using. */
    private Component key() {
        var sets = GrimoireHolder.of(cast.player).sets();
        for (int i = 0; i < SpellSets.WIDTH; i++) {
            if (sets.technique(i) == SLOT) { return Component.keybind("key.arcane_grimoires.slot_" + i); }
        }
        return cast.book.technique(SLOT);
    }

    private AABB outline() { return new AABB(base).inflate(reach, 0, reach).expandTowards(0, room, 0); }

    /** Whoever is not a prisoner steps out of the way of the walls. */
    private void clearRing() {
        for (var body : cast.level.getEntitiesOfClass(LivingEntity.class, outline(), e -> !e.isSpectator() && !held(e))) {
            Vec3 away = Pillars.outward(center, body, cast.forward.reverse());
            cast.move(body, away.scale(.42).add(0, .12, 0));
        }
    }

    private boolean held(LivingEntity body) { return prisoners.stream().anyMatch(p -> p.body == body); }

    private void build() {
        if (!cast.player.mayBuild()) { return; }
        var others = cast.level.getEntitiesOfClass(LivingEntity.class, outline(), e -> !e.isSpectator() && !held(e));
        for (BlockPos pos : BlockPos.betweenClosed(base.offset(-reach, 0, -reach), base.offset(reach, room, reach))) {
            boolean inside = Math.abs(pos.getX() - base.getX()) < reach && Math.abs(pos.getZ() - base.getZ()) < reach && pos.getY() < base.getY() + room;
            var box = new AABB(pos);
            if (inside || !Pillars.vacant(cast, pos) || others.stream().anyMatch(e -> e.getBoundingBox().intersects(box))) { continue; }
            BlockPos spot = pos.immutable();
            TerrainLeases.of(cast.level).replace(cast.level, spot, WALL, HELD + DRAINING + CRUSHING + 20, false);
            if (cast.level.getBlockState(spot).equals(WALL)) { walls.add(spot); }
        }
    }

    private void hold(int age) {
        keep();
        if (pressed) {
            cast.sound(SoundEvents.DEEPSLATE_BREAK, center, 1.6F, .5F);
            cast.sound(SoundEvents.PISTON_CONTRACT, center, 1.4F, .5F);
            enter(CRUSH);
            return;
        }
        var near = Pillars.near(cast.player, center, reach + PILLAR_REACH);
        if (!near.isEmpty() && age >= PILLAR_DELAY || near.stream().anyMatch(p -> p.start > cast.level.getGameTime() - age - 1)) {
            var pillar = near.getFirst();
            Vec3 foot = pillar.foot();
            Pillars.crumble(pillar);
            StoneCue.send(cast, Kind.VEIN, cast.visualSequence, foot, center, pillar.stone, DRAINING, 0);
            cast.sound(SoundEvents.POINTED_DRIPSTONE_LAND, center, 1.4F, .5F);
            enter(DRAIN);
            return;
        }
        if (age % 25 == 12) { cast.sound(SoundEvents.DEEPSLATE_STEP, center, 1.1F, .5F); }
        if (age >= HELD) { open(); }
    }

    private void drain(int age) {
        keep();
        if (age % BITE == BITE / 2) {
            biting = true;
            try { for (var p : prisoners) { cast.magicDamage(p.body, BITE_DAMAGE); } }
            finally { biting = false; }
            cast.sound(SoundEvents.POINTED_DRIPSTONE_HIT, center, 1.2F, .6F);
        }
        if (age >= DRAINING) { open(); }
    }

    private void crush(int age) {
        keep();
        if (age % 2 == 0) { Pillars.dust(cast.level, stone, center.add(0, room * .5, 0), 18, reach * .6); }
        if (age < CRUSHING) { return; }
        lower();
        Vec3 heart = center.add(0, room * .45, 0);
        phase = OPEN;
        StoneCue.send(cast, Kind.CAGE, cast.visualSequence, center, new Vec3(reach * 2 + 1, room + 1, 1), stone, OPEN, 0);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), heart, 1.6F, .75F);
        cast.sound(SoundEvents.DEEPSLATE_BREAK, heart, 2, .5F);
        Pillars.dust(cast.level, stone, heart, 120, reach * .6);
        cast.level.sendParticles(net.minecraft.core.particles.ParticleTypes.EXPLOSION, heart.x, heart.y, heart.z, 3 * reach, .5 * reach, .4, .5 * reach, 0);
        for (var p : prisoners) {
            cast.blastDamage(p.body, CRUSH_DAMAGE);
            cast.push(p.body, Pillars.outward(center, p.body, cast.forward).scale(.3).add(0, .5, 0));
        }
    }

    /** Nobody drifts off their spot, not even a mob that ignores its own movement. */
    private void keep() {
        for (var p : prisoners) {
            var motion = p.body.getDeltaMovement();
            p.body.setDeltaMovement(0, Math.min(0, motion.y), 0);
            p.body.resetFallDistance();
        }
    }

    private void lower() {
        for (BlockPos pos : walls) { TerrainLeases.of(cast.level).release(cast.level, pos, WALL); }
        walls.clear();
    }

    private void open() {
        if (phase == OPEN) { return; }
        lower();
        enter(OPEN);
        cast.sound(SoundEvents.DEEPSLATE_BREAK, center, 1.2F, .8F);
        Pillars.dust(cast.level, stone, center.add(0, .6, 0), 40, reach * .7);
    }

    private void finish() {
        open();
        lower();
        ACTIVE.remove(cast.player, this);
    }
}
