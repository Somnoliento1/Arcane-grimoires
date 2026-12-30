package com.arcanegrimoires.magic;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.net.StoneCue;
import com.arcanegrimoires.net.StoneCue.Kind;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Martillo de Montaña: held to grow heavier, it follows the crosshair until released and wakes nearby pillars. */
public final class StoneHammer {
    public static final int SLOT = 6, MIN = 8, FULL = 40, FALL = 9;
    public static final int CHARGE = 0, DROP = 1, IMPACT = 2, CANCEL = 3;
    static final double RANGE = 29, REACH = 1.5, ECHO_RADIUS = 3.5;
    static final float ECHO_DAMAGE = 9;
    /** Longer than the invulnerability window, so the echoes add to the blow instead of being swallowed by it. */
    static final int ECHO_TICKS = 11, CRATER_TICKS = 100;
    private static final AttributeModifier SLOW = new AttributeModifier(ArcaneGrimoires.id("stone_hammer"),
            -.35, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    private static final Map<ServerPlayer, StoneHammer> ACTIVE = new IdentityHashMap<>();

    private final Cast cast;
    private final BlockState stone;
    private final Consumer<Vec3> landing;
    private Vec3 center;
    private boolean released, landed;
    private int drop = -1;

    private StoneHammer(Cast cast, Vec3 center, Consumer<Vec3> landing) {
        this.cast = cast;
        this.landing = landing;
        this.center = center;
        stone = Pillars.rock(cast.level, BlockPos.containing(center).below());
    }

    public static boolean isSpell(AbstractGrimoire book, int slot) {
        return slot == SLOT && book != null && "primordial_stone".equals(book.id);
    }

    public static float power(int held) { return Math.clamp((held - MIN) / (float) (FULL - MIN), 0F, 1F); }
    public static double radius(float power) { return 4 + 2 * power; }
    static float damage(float power) { return 18 + 14 * power; }

    /** Ground under the crosshair, or null when it points at the void. */
    private static Vec3 footing(Cast c) {
        Vec3 aim = c.aimGround(RANGE);
        var floor = c.level.clip(new ClipContext(aim.add(0, .3, 0), aim.add(0, -24, 0),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, c.player));
        return floor.getType() == HitResult.Type.MISS ? null : floor.getLocation().add(0, .05, 0);
    }

    public static void start(Cast c) { start(c, at -> {}); }

    /** The caster chooses when and where it falls, so whatever follows the blow waits for the landing. */
    static void start(Cast c, Consumer<Vec3> landing) {
        Vec3 ground = footing(c);
        if (ground == null) {
            c.fail("message.arcane_grimoires.stone.ground");
            return;
        }
        stop(c.player);
        var hammer = new StoneHammer(c, ground, landing);
        ACTIVE.put(c.player, hammer);
        c.focusVisual(ground);
        var speed = c.player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) { speed.addOrUpdateTransientModifier(SLOW); }
        c.sound(SoundEvents.DEEPSLATE_BREAK, ground, 1.4F, .5F);
        hammer.send(CHARGE, 0, 0);
        MagicRuntime.schedule(c.player, FULL + FALL + 2, hammer::tick, hammer::finish, false);
    }

    /** The key went up. A quick tap still completes the shortest blow. */
    public static void release(ServerPlayer player) {
        var hammer = ACTIVE.get(player);
        if (hammer != null) { hammer.released = true; }
    }

    static void stop(ServerPlayer player) {
        var hammer = ACTIVE.get(player);
        if (hammer != null) { hammer.finish(); }
    }

    private float power() { return power(drop); }

    private void send(int phase, float power, int age) {
        StoneCue.send(cast, Kind.HAMMER, cast.visualSequence, center, new Vec3(cast.forward.x, power, cast.forward.z), stone, phase, age);
    }

    private boolean tick(int age) {
        if (ACTIVE.get(cast.player) != this) { return false; }
        if (drop < 0) {
            Vec3 aim = footing(new Cast(cast.player, cast.book));
            if (aim != null) { center = center.lerp(aim, .35); }
            if (age >= FULL || released && age >= MIN) {
                Vec3 settled = aim == null ? center : aim;
                center = settled;
                drop = age;
                loosen();
                send(DROP, power(), 0);
                cast.sound(SoundEvents.TRIDENT_THROW.value(), center, 1.4F, .45F);
                return true;
            }
            send(CHARGE, power(age), age);
            if (age % 8 == 0) { cast.sound(SoundEvents.STONE_PLACE, cast.player.position(), .8F, .5F + age * .012F); }
            return true;
        }
        if (age < drop + FALL) { return true; }
        land();
        return false;
    }

    private void land() {
        landed = true;
        float power = power();
        double radius = radius(power);
        send(IMPACT, power, 0);
        cast.sound(SoundEvents.GENERIC_EXPLODE.value(), center, 1.6F, .56F);
        cast.sound(SoundEvents.ANVIL_LAND, center, .5F, .5F);
        Pillars.dust(cast.level, stone, center.add(0, .4, 0), 140, radius * .34);
        for (var hit : cast.enemies(center, radius)) {
            cast.damage(hit, damage(power));
            cast.push(hit, new Vec3(0, .5 + .2 * power, 0));
        }
        int echo = 0;
        for (var pillar : Pillars.near(cast.player, center, radius + REACH)) {
            Vec3 heart = pillar.foot();
            int delay = ECHO_TICKS * ++echo;
            cast.later(delay + 1, age -> {
                if (age < delay) { return true; }
                StoneCue.send(cast, Kind.ECHO, pillar.id, heart, new Vec3(ECHO_RADIUS, 0, 0), pillar.stone, 0, 0);
                Pillars.detonate(cast, pillar, ECHO_DAMAGE, ECHO_RADIUS);
                return false;
            });
        }
        crater(1.6 + power * 1.6);
        landing.accept(center);
    }

    /** One block deep, so the ground coming back never buries anyone. */
    private void crater(double radius) {
        if (!cast.player.mayBuild()) { return; }
        int reach = (int) Math.ceil(radius);
        BlockPos middle = BlockPos.containing(center).below();
        for (int x = -reach; x <= reach; x++) {
            for (int z = -reach; z <= reach; z++) {
                if (x * x + z * z <= radius * radius) { dig(middle.offset(x, 0, z)); }
            }
        }
    }

    private void dig(BlockPos pos) {
        var level = cast.level;
        if (!level.hasChunkAt(pos) || !level.getBlockState(pos.above()).isAir() || !level.mayInteract(cast.player, pos)) { return; }
        BlockState state = level.getBlockState(pos);
        if (!state.is(BlockTags.BASE_STONE_OVERWORLD) && !state.is(BlockTags.DIRT) && !state.is(BlockTags.SAND)
                || TerrainLeases.of(level).contains(pos, state)) { return; }
        // A neighbouring liquid would pour in and keep the ground from coming back.
        for (Direction side : Direction.values()) {
            if (!level.getFluidState(pos.relative(side)).isEmpty()) { return; }
        }
        if (PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, cast.player, pos, state, null)) {
            TerrainLeases.of(level).replace(level, pos, Blocks.AIR.defaultBlockState(), CRATER_TICKS, true);
        }
    }

    private void loosen() {
        var speed = cast.player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) { speed.removeModifier(SLOW.id()); }
    }

    private void finish() {
        if (!ACTIVE.remove(cast.player, this)) { return; }
        loosen();
        if (!landed) { send(CANCEL, 0, 0); }
    }
}
