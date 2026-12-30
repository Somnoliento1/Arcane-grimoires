package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.MageView.Moment;
import com.arcanegrimoires.magic.ElementalMageEntity;
import com.arcanegrimoires.magic.FrostMageEntity;
import com.arcanegrimoires.magic.GaleMageEntity;
import com.arcanegrimoires.magic.ShadowMageEntity;
import com.arcanegrimoires.magic.SteelMageEntity;
import com.arcanegrimoires.magic.ThornMageEntity;
import com.arcanegrimoires.net.MageCue;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.util.RenderUtil;

import static com.arcanegrimoires.client.vfx.AshFire.*;

/**
 * The spells of the mages of wind, thorns, ice, shadow and steel, made with what the game already has: blocks and items
 * placed by hand, and flat squares as big as a pixel. {@link #solid} goes with the entities and {@link #light} after the water.
 */
final class PropView {
    /** Side of the squares on the ground. */
    private static final double CELL = .25;
    private static final int REST = 8, SPIKES = 13, STUCK = 20, SINK = 14;
    private static final int[] WIND = {0xFFFFFF, 0xDDF7EC, 0xA9DCC8}, NIGHT = {0xE9CCFF, 0x8E3FE0, 0x1A0F2B}, FROST = {0xF4FBFF, 0xB9E2FF, 0x6FAEEB}, LEAF = {0xC8F25A, 0x6FA83A, 0x3F6B26}, STEEL = {0xFFFFFF, 0xC9D6FF, 0x7F92D8};
    /** A crescent with the horns backwards. Each character is a square, darker with the number. */
    private static final String[] CRESCENT = {
            "......0000......",
            "...0001111000...",
            ".00111222211100.",
            "0112222..2222110",
            "0122........2210",
            "12............21",
            "2..............2"};
    private static final BlockState ICE = Blocks.BLUE_ICE.defaultBlockState(), PALE_ICE = Blocks.PACKED_ICE.defaultBlockState(), ROOTS = Blocks.MANGROVE_ROOTS.defaultBlockState(),
            BUSH = Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE, 3), CHAIN = Blocks.CHAIN.defaultBlockState();
    private static final ItemStack FEATHER = new ItemStack(Items.FEATHER);
    private static final ResourceLocation KNIGHT = ArcaneGrimoires.id("geo/steel_mage.geo.json"), KNIGHT_SKIN = ArcaneGrimoires.id("textures/entity/steel_mage.png");
    /** From the grip of a sword of the ring to its middle, in blocks. */
    private static final float SWORD_MIDDLE = .24F;

    private final PoseStack stack;
    private final MultiBufferSource buffers;
    private final AshFire mesh;
    private final ClientLevel world;
    private final double time;
    private final float partial;

    /** @param mesh null while the solid things are drawn; @param buffers null afterwards */
    PropView(PoseStack stack, MultiBufferSource buffers, AshFire mesh, ClientLevel world, double time, float partial) {
        this.stack = stack;
        this.buffers = buffers;
        this.mesh = mesh;
        this.world = world;
        this.time = time;
        this.partial = partial;
    }

    static boolean flies(MageCue.Kind kind) {
        return switch (kind) {
            case CINDER, GUST, ICICLE, DARK_CUT -> true;
            default -> false;
        };
    }

    /** Ticks that each one is kept. Those that need their mage are lost with him. */
    static int life(MageCue cue) {
        return switch (cue.kind()) {
            case CYCLONE, HOLE, BRAMBLE -> cue.ticks() + REST;
            case REPULSE, THRUST -> 9;
            case FEATHERS -> cue.ticks();
            case ROOTS -> cue.ticks() + 18;
            case NOVA -> (int) (FrostMageEntity.NOVA_RADIUS / FrostMageEntity.NOVA_SPEED) + SPIKES;
            case ICEFALL -> cue.ticks() + STUCK;
            case SWEEP -> 22;
            case SEED, SNARE -> cue.ticks() + 2;
            case CHAINS -> cue.ticks() + 5;
            case CRAWL -> cue.ticks() + 7;
            case CLAWS -> cue.ticks() + SINK;
            case CAGE -> cue.ticks() + REST;
            default -> 0;
        };
    }

    static boolean needsMage(MageCue.Kind kind) {
        return switch (kind) {
            case CYCLONE, HOLE, BRAMBLE, FEATHERS, ROOTS, SEED, SNARE, CHAINS, CLAWS, CAGE, NOVA -> true;
            default -> false;
        };
    }

    void solid(Moment moment, double age) {
        MageCue cue = moment.cue;
        switch (cue.kind()) {
            case CYCLONE -> debris(cue, age);
            case FEATHERS -> feathers(cue, age);
            case ROOTS -> furrow(cue, age);
            case SEED -> seed(cue, age);
            case BRAMBLE -> bramble(cue, age);
            case ICICLE -> { if (moment.ended < 0) { Vec3 way = cue.other().normalize(); icicle(at(moment, age).subtract(way.scale(1.2)), way, 1.5, .42, time * .3); } }
            case NOVA -> nova(cue, age);
            case ICEFALL -> stalactite(cue, age);
            case SWEEP -> sweep(cue, age);
            case CHAINS -> chains(cue, age);
            case CAGE -> cage(cue, age);
            default -> {}
        }
    }

    void light(Moment moment, double age) {
        MageCue cue = moment.cue;
        switch (cue.kind()) {
            case GUST -> crescent(moment, age, WIND, cue.id() % 2 == 0 ? .5 : -.5, .115);
            case DARK_CUT -> crescent(moment, age, NIGHT, 1.1, .13);
            case ICICLE -> { if (moment.ended >= 0) { scatter(moment.end, age - (moment.ended - moment.start), FROST, cue.id()); } }
            case CYCLONE -> cyclone(cue, age);
            case REPULSE -> repulse(cue, age);
            case FEATHERS -> { if (age < GaleMageEntity.FEATHER_OUT || age > GaleMageEntity.FEATHER_STAY) { trails(cue, age); } }
            case ROOTS -> { if (age < cue.ticks()) { mark(cue.other(), ThornMageEntity.ROOT_RADIUS, age / cue.ticks(), LEAF, Math.min(1, age / 3)); } }
            case SEED -> mark(cue.other(), ThornMageEntity.BRAMBLE_RADIUS, Math.min(1, age / cue.ticks()), LEAF, Math.min(1, age / 3));
            case BRAMBLE -> mark(cue.point(), ThornMageEntity.BRAMBLE_RADIUS, 0, LEAF, .7 * fade(age, cue.ticks()));
            case ICEFALL -> { if (age < cue.ticks()) { mark(cue.point(), FrostMageEntity.FALL_RADIUS, age / cue.ticks(), FROST, Math.min(1, age / 3)); } }
            case SNARE -> mark(cue.point(), ShadowMageEntity.SNARE_RADIUS, Math.min(1, age / cue.ticks()), NIGHT, Math.min(1, age / 3) * (age > cue.ticks() ? .4 : 1));
            case HOLE -> hole(cue, age);
            case CRAWL -> crawl(cue, age);
            case CLAWS -> claws(cue, age);
            case CAGE -> { if (age < cue.ticks()) { mark(cue.point(), SteelMageEntity.CAGE_RADIUS, Math.max(0, 1 - (cue.ticks() - age) / 10), STEEL, Math.min(1, age / 4)); } }
            case THRUST -> thrust(cue, age);
            default -> {}
        }
    }

    // ---------- tools ----------
    private static double fade(double age, double ticks) { return Mth.clamp((ticks + REST - age) / REST, 0, 1); }

    /** Comes up to 1 in the first ticks and goes back in the last ones. */
    private static double pop(double age, double up, double end, double down) { return age < 0 ? 0 : Math.min(ease(age / up), Mth.clamp((end - age) / down, 0, 1)); }

    private Vec3 at(Moment moment, double age) {
        MageCue cue = moment.cue;
        if (moment.end != null) { return moment.end; }
        // The server says where it hits, and that takes a while to get here: until then it waits inside whoever it touched.
        double flown = Mth.clamp(age, 0, cue.ticks());
        Vec3 there = cue.point().add(cue.other().scale(flown));
        if (moment.touched < 0 && touches(cue, there)) { moment.touched = flown; }
        return moment.touched < 0 || flown > moment.touched + 4 ? there : cue.point().add(cue.other().scale(moment.touched));
    }

    private boolean touches(MageCue cue, Vec3 at) {
        return !world.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, .6, .6, .6), one -> one.isAlive() && !one.isSpectator() && one.getId() != cue.mage() && !(one instanceof ElementalMageEntity)).isEmpty();
    }

    private Vec3 floor(Vec3 point) {
        var hit = world.clip(new ClipContext(point.add(0, 4, 0), point.add(0, -8, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? point : hit.getLocation().add(0, .05, 0);
    }

    private int lit(Vec3 at) { return LevelRenderer.getLightColor(world, BlockPos.containing(at.add(0, .5, 0))); }

    private static Quaternionf along(Vec3 up) { return new Quaternionf().rotationTo(new Vector3f(0, 1, 0), up.toVector3f().normalize()); }

    /** A block standing on {@code base} with its top towards {@code up}. */
    private void block(BlockState state, Vec3 base, Vec3 up, double wide, double tall, double spin) {
        if (wide < .01 || tall < .01) { return; }
        stack.pushPose();
        stack.translate(base.x, base.y, base.z);
        stack.mulPose(along(up).rotateY((float) spin));
        stack.scale((float) wide, (float) tall, (float) wide);
        stack.translate(-.5, 0, -.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, stack, buffers, lit(base), OverlayTexture.NO_OVERLAY);
        stack.popPose();
    }

    /** An item whose picture points up and to the right, as a sword or a feather, turned so that it points that way. */
    private void item(ItemStack item, Vec3 center, Vec3 way, double size, double roll) {
        if (size < .01) { return; }
        stack.pushPose();
        stack.translate(center.x, center.y, center.z);
        stack.mulPose(new Quaternionf().rotationTo(new Vector3f(1, 1, 0).normalize(), way.toVector3f().normalize()).rotateAxis((float) roll, new Vector3f(1, 1, 0).normalize()));
        stack.scale((float) size, (float) size, (float) size);
        Minecraft.getInstance().getItemRenderer().renderStatic(item, ItemDisplayContext.NONE, lit(center), OverlayTexture.NO_OVERLAY, stack, buffers, world, 0);
        stack.popPose();
    }

    /** One of the swords that go round the mage of steel, pointing that way with the flat of the blade upwards, the side that has the light. */
    private void sword(Vec3 center, Vec3 way, double size) {
        var model = GeckoLibCache.getBakedModels().get(KNIGHT);
        var sword = model == null ? null : model.getBone("hoja_1").orElse(null);
        if (sword == null || size < .01) { return; }
        // In the model it hangs with the point down and the flat to the front.
        Vector3f point = way.normalize().toVector3f(), flat = UP.subtract(way.normalize().scale(way.normalize().y)).normalize().toVector3f(), down = new Vector3f(0, -1, 0), front = new Vector3f(0, 0, -1);
        var turn = new Matrix3f(point, flat, new Vector3f(point).cross(flat)).mul(new Matrix3f(down, front, new Vector3f(down).cross(front)).transpose());
        stack.pushPose();
        stack.translate(center.x, center.y, center.z);
        stack.mulPose(new Quaternionf().setFromNormalized(turn));
        stack.scale((float) size, (float) size, (float) size);
        stack.translate(0, SWORD_MIDDLE, 0);
        RenderUtil.translateAwayFromPivotPoint(stack, sword);
        var pose = stack.last();
        var skin = buffers.getBuffer(RenderType.entityCutoutNoCull(KNIGHT_SKIN));
        for (var cube : sword.getCubes()) {
            for (var quad : cube.quads()) {
                if (quad == null) { continue; }
                for (var corner : quad.vertices()) {
                    skin.addVertex(pose, corner.position()).setColor(-1).setUv(corner.texU(), corner.texV()).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                            .setNormal(pose, quad.normal().x(), quad.normal().y(), quad.normal().z());
                }
            }
        }
        stack.popPose();
    }

    private void icicle(Vec3 base, Vec3 way, double length, double width, double spin) {
        block(ICE, base, way, width, length * .48, spin);
        block(PALE_ICE, base.add(way.scale(length * .46)), way, width * .68, length * .32, spin + .3);
        block(ICE, base.add(way.scale(length * .76)), way, width * .36, length * .24, spin + .6);
    }

    /** A box of one colour, with the light of the game's blocks. */
    private static void box(ArcaneMesh mesh, Vec3 center, Vec3 x, Vec3 y, Vec3 z, int color, double alpha) {
        Vec3[] ways = {x, y, z};
        for (int face = 0; face < 6; face++) {
            Vec3 out = ways[face / 2].scale(face % 2 == 0 ? 1 : -1), u = ways[(face / 2 + 1) % 3], v = ways[(face / 2 + 2) % 3], middle = center.add(out);
            double up = out.normalize().y, shade = up > .5 ? 1 : up < -.5 ? .55 : face / 2 == 0 ? .68 : .84;
            mesh.quad(middle.subtract(u).subtract(v), middle.add(u).subtract(v), middle.add(u).add(v), middle.subtract(u).add(v), VolumeMesh.blend(0, color, shade), (float) alpha);
        }
    }

    private static void cube(ArcaneMesh mesh, Vec3 center, double half, double turn, double tilt, int color, double alpha) {
        Vec3 x = new Vec3(Math.cos(turn), 0, Math.sin(turn)), y = new Vec3(-Math.sin(turn) * Math.sin(tilt), Math.cos(tilt), Math.cos(turn) * Math.sin(tilt));
        box(mesh, center, x.scale(half), y.scale(half), x.cross(y).scale(half), color, alpha);
    }

    /** Squares on the grid of the world: the edge of an area and, inside, how close it is to happening. */
    private void mark(Vec3 center, double radius, double full, int[] colors, double alpha) {
        if (alpha < .02) { return; }
        double y = center.y + .02;
        for (double x = Math.floor((center.x - radius) / CELL) * CELL; x < center.x + radius; x += CELL) {
            for (double z = Math.floor((center.z - radius) / CELL) * CELL; z < center.z + radius; z += CELL) {
                double far = Math.hypot(x + CELL / 2 - center.x, z + CELL / 2 - center.z);
                if (far > radius) { continue; }
                boolean rim = far > radius - CELL * 1.05;
                if (!rim && far > radius * full) { continue; }
                boolean front = !rim && far > radius * full - CELL * 1.3;
                square(mesh.pigment, x, y, z, rim ? colors[1] : colors[2], alpha * (rim ? .95 : front ? .75 : .38));
                if (rim || front) { square(mesh.light, x, y + .004, z, colors[1], alpha * .35); }
            }
        }
    }

    private static void square(ArcaneMesh mesh, double x, double y, double z, int color, double alpha) {
        mesh.quad(new Vec3(x, y, z), new Vec3(x, y, z + CELL), new Vec3(x + CELL, y, z + CELL), new Vec3(x + CELL, y, z), color, (float) alpha);
    }

    /** One picture made of squares, seen from both sides. */
    private void picture(String[] rows, Vec3 top, Vec3 right, Vec3 down, int[] colors, double alpha) {
        int wide = rows[0].length();
        for (int row = 0; row < rows.length; row++) {
            for (int column = 0; column < wide; column++) {
                char dot = rows[row].charAt(column);
                if (dot == '.') { continue; }
                Vec3 a = top.add(right.scale(column - wide / 2.0)).add(down.scale(row)), b = a.add(right), c = b.add(down), d = a.add(down);
                mesh.pigment.quad(a, b, c, d, colors[dot - '0'], (float) (alpha * .92));
                if (dot != '2') { mesh.light.quad(a, b, c, d, colors[1], (float) (alpha * .4)); }
            }
        }
    }

    /** Whatever broke, in squares that fall. */
    private void scatter(Vec3 from, double age, int[] colors, int seed) {
        double left = 1 - age / REST;
        if (left <= 0) { return; }
        for (int i = 0; i < 12; i++) {
            Vec3 at = fall(from, new Vec3(signed(seed + i) * .16, .06 + .12 * noise(seed + i + 20), signed(seed + i + 40) * .16), age, .016);
            cube(mesh.pigment, at, .035 + .045 * noise(seed + i + 60), i + age * .3, i * 2 + age * .2, colors[i % 3], left);
        }
    }

    private void crescent(Moment moment, double age, int[] colors, double slant, double pixel) {
        Vec3 way = moment.cue.other().normalize(), side = way.cross(UP).normalize();
        side = side.scale(Math.cos(slant)).add(way.cross(side).normalize().scale(Math.sin(slant)));
        Vec3 at = at(moment, age);
        if (moment.ended >= 0) {
            scatter(at, age - (moment.ended - moment.start), colors, moment.cue.id() * 13);
            return;
        }
        double grown = .55 + .45 * ease(age / 5);
        for (int echo = 2; echo >= 0; echo--) {
            Vec3 tip = at.subtract(way.scale(echo * .42));
            if (tip.subtract(moment.cue.point()).dot(way) < -.3) { continue; }
            picture(CRESCENT, tip, side.scale(pixel * grown), way.scale(-pixel * grown), colors, (1 - echo * .34) * mesh.near(tip));
        }
    }

    // ---------- Vendaval Cortante ----------
    private Vec3 eye(MageCue cue, double age) { return floor(cue.point().add(cue.other().scale(Math.min(age, cue.ticks())))); }

    private void cyclone(MageCue cue, double age) {
        Vec3 center = eye(cue, age);
        double open = ease(age / 8), fade = fade(age, cue.ticks());
        mark(center, GaleMageEntity.CYCLONE_RADIUS * open, 0, WIND, .5 * fade);
        for (int layer = 0; layer < 11; layer++) {
            double high = .18 + layer * .36 * open, radius = (.45 + layer * .2) * open;
            Vec3 middle = center.add(.22 * Math.sin(time * .16 + layer * .5) * layer / 10, high, .22 * Math.cos(time * .13 + layer * .5) * layer / 10);
            int count = 8 + layer * 2;
            for (int i = 0; i < count; i++) {
                if (noise(layer * 37 + i) < .28) { continue; }
                double angle = i * TURN / count - time * (.62 - layer * .025) + layer;
                Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), along = new Vec3(-out.z, 0, out.x).scale(radius * Math.PI / count * .92), tall = new Vec3(0, .07 + .06 * noise(layer + i * 5), 0), at = middle.add(out.scale(radius));
                int color = WIND[(int) (noise(layer * 11 + i * 3) * 3)];
                mesh.pigment.quad(at.subtract(along).subtract(tall), at.add(along).subtract(tall), at.add(along).add(tall), at.subtract(along).add(tall), color, (float) (.72 * fade * mesh.near(at)));
            }
        }
    }

    /** What it tore off the ground on its way. */
    private void debris(MageCue cue, double age) {
        Vec3 center = eye(cue, age);
        BlockState ground = world.getBlockState(BlockPos.containing(center.add(0, -.3, 0)));
        if (ground.isAir()) { return; }
        double size = ease(age / 8) * fade(age, cue.ticks());
        for (int i = 0; i < 5; i++) {
            double rise = Mth.frac(time * .018 + i * .2), radius = .7 + 1.8 * rise, angle = i * GOLDEN - time * .4;
            Vec3 at = center.add(Math.cos(angle) * radius, .3 + 3.4 * rise, Math.sin(angle) * radius);
            block(ground, at, new Vec3(Math.sin(time * .2 + i), 1, Math.cos(time * .23 + i)), .26 * size * Math.min(1, (1 - rise) * 5), .26 * size * Math.min(1, (1 - rise) * 5), time * .3 + i);
        }
    }

    private void repulse(MageCue cue, double age) {
        double radius = GaleMageEntity.REPULSE_RADIUS * ease((age + .5) / 7), fade = 1 - age / 9;
        if (fade <= 0) { return; }
        for (int ring = 0; ring < 3; ring++) {
            double far = radius - ring * .45;
            if (far < .3) { continue; }
            int count = (int) (far * 11);
            for (int i = 0; i < count; i++) {
                double angle = i * TURN / count + ring;
                Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), along = new Vec3(-out.z, 0, out.x).scale(far * Math.PI / count);
                Vec3 low = cue.point().add(out.scale(far)), high = low.add(out.scale(.25)).add(0, (.35 + .75 * noise(i + ring * 50)) * (1 - ring * .25) * (.4 + .6 * fade), 0);
                mesh.pigment.quad(low.subtract(along), low.add(along), high.add(along), high.subtract(along), WIND[(i + ring) % 3], (float) (fade * (.85 - ring * .25)));
            }
        }
    }

    private interface Plume { void draw(int index, Vec3 at, Vec3 way, Vec3 before); }

    private void eachFeather(MageCue cue, double age, Plume plume) {
        if (!(world.getEntity(cue.mage()) instanceof GaleMageEntity mage)) { return; }
        Vec3 home = mage.getPosition(partial).add(0, 1.4, 0);
        Vec3[] ends = GaleMageEntity.spread(world, mage, cue.point(), cue.other());
        for (int i = 0; i < ends.length; i++) {
            Vec3 at = GaleMageEntity.feather(cue.point(), ends[i], home, age), out = ends[i].subtract(cue.point()).normalize();
            plume.draw(i, at, age < GaleMageEntity.FEATHER_STAY - 3 ? out : home.subtract(at).add(0, .01, 0).normalize(), GaleMageEntity.feather(cue.point(), ends[i], home, Math.max(0, age - 2.5)));
        }
    }

    private void feathers(MageCue cue, double age) {
        eachFeather(cue, age, (i, at, way, before) -> item(FEATHER, at.add(0, age > GaleMageEntity.FEATHER_OUT && age < GaleMageEntity.FEATHER_STAY ? .06 * Math.sin(time * .7 + i) : 0, 0), way, 1.15, Math.PI / 2 + time * .9 + i));
    }

    private void trails(MageCue cue, double age) {
        eachFeather(cue, age, (i, at, way, before) -> {
            Vec3 along = at.subtract(before);
            for (int j = 1; j < 6; j++) { cube(mesh.pigment, at.subtract(along.scale(j / 5.0)), .05 * (1 - j / 8.0), 0, 0, WIND[j % 3], .75 * (1 - j / 6.0)); }
        });
    }

    // ---------- Bosque Espinado ----------
    private void furrow(MageCue cue, double age) {
        Vec3 way = cue.other().subtract(cue.point());
        double far = way.length();
        int seed = cue.mage() * 7;
        if (far > .1) {
            Vec3 on = way.scale(1 / far), side = on.cross(UP).normalize();
            for (int i = 0; i * .5 < far; i++) {
                double size = pop(age - i * .5 / far * cue.ticks(), 2, 14, 5);
                if (size <= 0) { continue; }
                Vec3 at = cue.point().add(on.scale(i * .5)).add(side.scale(.22 * signed(seed + i)));
                block(ROOTS, floorNear(at).add(0, -.22, 0), UP.add(on.scale(.5)).add(side.scale(.5 * signed(seed + i + 9))), .34 + .12 * noise(seed + i), size * (.42 + .25 * noise(seed + i + 3)), i);
            }
        }
        for (int i = 0; i < 7; i++) {
            double size = pop(age - cue.ticks(), 3, 18, 6), angle = i * TURN / 7;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            block(ROOTS, cue.other().add(out.scale(ThornMageEntity.ROOT_RADIUS * .8)).add(0, -.15, 0), UP.add(out.scale(-.75)), .3, size * (1 + .5 * noise(i)), i);
        }
    }

    private Vec3 floorNear(Vec3 at) {
        Vec3 ground = floor(at);
        return Math.abs(ground.y - at.y) > 2.5 ? at : ground;
    }

    private void seed(MageCue cue, double age) {
        double t = Math.min(1, age / cue.ticks());
        Vec3 at = cue.point().lerp(cue.other(), t).add(0, 7 * t * (1 - t), 0), up = new Vec3(Math.sin(time * .5), Math.cos(time * .5), .3);
        block(ROOTS, at, up, .42, .42, time * .4);
        block(BUSH, at.add(up.normalize().scale(.2)), up, .5, .5, time * .4);
    }

    private void bramble(MageCue cue, double age) {
        int seed = cue.mage() * 5, count = 22;
        for (int i = 0; i < count; i++) {
            double far = ThornMageEntity.BRAMBLE_RADIUS * Math.sqrt((i + .4) / count) * .95, size = pop(age - far * 2, 5, cue.ticks() + REST - far * 2, 8);
            if (size <= 0) { continue; }
            Vec3 at = cue.point().add(Math.cos(i * GOLDEN) * far, 0, Math.sin(i * GOLDEN) * far), up = UP.add(.25 * signed(seed + i), 0, .25 * signed(seed + i + 30));
            double sway = 1 + .05 * Math.sin(time * .2 + i);
            block(BUSH, at.add(0, -.06, 0), up, .85 + .35 * noise(seed + i), size * sway * (.75 + .5 * noise(seed + i + 7)), i);
            if (i % 3 == 0) { block(ROOTS, at.add(0, -.2, 0), up.add(.8 * signed(seed + i + 2), 0, .8 * signed(seed + i + 4)), .22, size * (.7 + .6 * noise(seed + i + 1)), i); }
        }
    }

    // ---------- Invierno Eterno ----------
    private void nova(MageCue cue, double age) {
        for (double far = .95; far < FrostMageEntity.NOVA_RADIUS; far += .9) {
            double size = pop(age - far / FrostMageEntity.NOVA_SPEED + 1, 2, SPIKES, 5);
            if (size <= 0) { continue; }
            int count = (int) (TURN * far / .85), seed = (int) (far * 40);
            for (int i = 0; i < count; i++) {
                double angle = i * TURN / count + far;
                Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
                icicle(cue.point().add(out.scale(far + .15 * signed(seed + i))).add(0, -.15, 0), UP.add(out.scale(.45)).normalize(), size * (.55 + .45 * noise(seed + i)), .26 + .12 * noise(seed + i + 9), i);
            }
        }
    }

    private void stalactite(MageCue cue, double age) {
        double left = cue.ticks() - age, spin = cue.id();
        if (left > 7) { return; }
        double high = left > 0 ? cue.other().y * left / 7 : 0, size = left > 0 ? Math.min(1, (7 - left) / 2) : Mth.clamp((STUCK + left) / 5, 0, 1);
        Vec3 tip = cue.point().add(0, high - (left > 0 ? 0 : .35), 0), lean = new Vec3(.12 * signed(cue.id() * 3 + 1), 1, .12 * signed(cue.id() * 3 + 2)).normalize();
        icicle(tip.add(lean.scale(2.3 * size)), lean.scale(-1), 2.3 * size, .7 * size, spin);
        if (left > 0) { return; }
        for (int i = 0; i < 6; i++) {
            double angle = i * TURN / 6 + spin;
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle));
            icicle(cue.point().add(out.scale(.5)).add(0, -.1, 0), UP.add(out).normalize(), size * Math.min(1, -left / 2) * .75, .24, i);
        }
    }

    private void sweep(MageCue cue, double age) {
        Vec3 way = cue.other(), right = new Vec3(-way.z, 0, way.x);
        for (double far = 1.4; far <= FrostMageEntity.SWEEP_REACH; far += .8) {
            int half = (int) (far * 1.05);
            for (int i = -half; i <= half; i++) {
                double turn = i / (double) half * .95, size = pop(age - 1.5 + turn * 1.6 - far * .35, 2, 17, 6);
                if (size <= 0) { continue; }
                int seed = (int) (far * 50) + i;
                Vec3 out = way.scale(Math.cos(turn)).add(right.scale(Math.sin(turn)));
                icicle(floorNear(cue.point().add(out.scale(far))).add(0, -.15, 0), UP.add(out.scale(.55)).normalize(), size * (.5 + .13 * far + .3 * noise(seed)), .24 + .1 * noise(seed + 5), i);
            }
        }
    }

    // ---------- Eclipse Sombrío ----------
    private void chains(MageCue cue, double age) {
        if (!(world.getEntity(cue.id()) instanceof LivingEntity caught)) { return; }
        double shot = Math.min(1, (age + 1) / 3) * Mth.clamp((cue.ticks() + 5 - age) / 4, 0, 1);
        Vec3 feet = caught.getPosition(partial);
        for (int i = 0; i < 5; i++) {
            double angle = i * TURN / 5 + .4, pull = .03 * Math.sin(time * 2.3 + i * 2);
            Vec3 base = cue.point().add(Math.cos(angle) * 1.7, -.1, Math.sin(angle) * 1.7), end = feet.add(-Math.cos(angle) * .12, caught.getBbHeight() * (.35 + .1 * i) + pull, -Math.sin(angle) * .12), way = end.subtract(base);
            double length = way.length() * shot;
            way = way.normalize();
            for (double run = 0; run < length; run += .8) { block(CHAIN, base.add(way.scale(run)), way, .8, Math.min(.8, length - run), i); }
        }
    }

    private void hole(MageCue cue, double age) {
        double left = cue.ticks() - age, size = left > 4 ? ease(age / 12) : left > 0 ? .3 + .7 * left / 4 : 0;
        Vec3 center = cue.point();
        mark(center.add(0, -1.45, 0), ShadowMageEntity.HOLE_CORE, Math.max(0, 1 - left / 20), NIGHT, .8 * Math.min(1, age / 5) * (left > 0 ? 1 : 0));
        if (left <= 0) {
            double out = -left / REST;
            for (int i = 0; i < 40; i++) {
                double angle = i * TURN / 40;
                cube(mesh.pigment, center.add(Math.cos(angle) * (.4 + 2.6 * ease(out)), .15 * signed(i), Math.sin(angle) * (.4 + 2.6 * ease(out))), .11 * (1 - out), i, i, NIGHT[i % 3], 1 - out);
            }
            return;
        }
        // Whoever is pulled into it still has to see the way out.
        double clear = mesh.near(center);
        cube(clear > .98 ? mesh.solid : mesh.pigment, center, .44 * size, time * .09, time * .06, 0x07040C, clear);
        cube(mesh.pigment, center, .56 * size, time * .09, time * .06, NIGHT[1], .34 * clear);
        cube(mesh.pigment, center, .72 * size, -time * .05, time * .04 + 1, NIGHT[2], .3 * clear);
        Vec3 u = new Vec3(1, .28, 0).normalize(), v = u.cross(new Vec3(-.28, 1, .22)).normalize();
        for (int i = 0; i < 64; i++) {
            // They fall in little by little, faster the closer they are.
            double in = Mth.frac(time * .014 + noise(i)), far = (.75 + 1.9 * (1 - in) * (1 - in)) * size, angle = i * GOLDEN + time * .1 + 5 * in * in;
            Vec3 at = ArcaneMesh.radial(center, u, v, far, angle).add(0, .05 * signed(i + 70), 0);
            cube(mesh.pigment, at, (.035 + .05 * noise(i + 30)) * size, angle, 0, NIGHT[noise(i + 5) < .25 ? 0 : noise(i + 5) < .75 ? 1 : 2], Math.min(1, in * 5) * mesh.near(at));
        }
        for (int i = 0; i < 28; i++) {
            double angle = i * TURN / 28 + time * .06;
            Vec3 at = ArcaneMesh.radial(center, u, v, .8 * size, angle);
            cube(mesh.light, at, .06 * size, angle, 0, i % 3 == 0 ? NIGHT[0] : NIGHT[1], .8 * mesh.near(at));
        }
    }

    private void crawl(MageCue cue, double age) {
        double t = Math.min(1, age / cue.ticks()), fade = 1 - Math.max(0, age - cue.ticks()) / 7, y = cue.point().y + (cue.other().y - cue.point().y) * t + .025;
        Vec3 at = cue.point().lerp(cue.other(), t);
        double radius = .85 * (.6 + .4 * fade);
        for (double x = Math.floor((at.x - radius) / CELL) * CELL; x < at.x + radius; x += CELL) {
            for (double z = Math.floor((at.z - radius) / CELL) * CELL; z < at.z + radius; z += CELL) {
                double far = Math.hypot(x + CELL / 2 - at.x, z + CELL / 2 - at.z) / radius + .3 * signed((int) Math.floor(x * 4) * 31 + (int) Math.floor(z * 4) * 17);
                if (far < 1) { square(mesh.pigment, x, y, z, far > .75 ? NIGHT[1] : 0x08050E, fade * (far > .75 ? .55 : .88)); }
            }
        }
        if (age > cue.ticks()) { return; }
        Vec3 way = cue.other().subtract(cue.point()).multiply(1, 0, 1);
        if (way.lengthSqr() < .001) { return; }
        Vec3 on = way.normalize(), side = on.cross(UP);
        for (int hand = -1; hand <= 1; hand += 2) { cube(mesh.light, at.add(on.scale(.35)).add(side.scale(.24 * hand)).add(0, .05, 0), .07, 0, 0, NIGHT[0], 1); }
    }

    /** Five fingers around the place, open until they are not. */
    private void claws(MageCue cue, double age) {
        double up = ease(age / 5) * Mth.clamp((cue.ticks() + SINK - age) / 5, 0, 1), shut = ease((age - cue.ticks() + 2) / 2.5);
        mark(cue.point(), ShadowMageEntity.CLAW_RADIUS, Math.min(1, age / cue.ticks()), NIGHT, Mth.clamp((cue.ticks() + SINK - age) / SINK, 0, 1));
        if (up <= .02) { return; }
        for (int i = 0; i < 6; i++) {
            double angle = i * TURN / 6 + cue.mage();
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), side = new Vec3(-out.z, 0, out.x), at = cue.point().add(out.scale(1.35)).add(0, -.1, 0);
            for (int bone = 0; bone < 4; bone++) {
                double bend = Mth.lerp(shut, -.45 + .22 * bone, .15 + .48 * bone), long_ = .62 * up * (1 - bone * .08), wide = .17 - .035 * bone;
                Vec3 way = UP.scale(Math.cos(bend)).add(out.scale(-Math.sin(bend))), thick = side.cross(way);
                box(mesh.solid, at.add(way.scale(long_ / 2)), side.scale(wide), way.scale(long_ / 2 + .03), thick.scale(wide), new int[]{0x150C22, 0x2B1746, 0x6A32AE, 0xD9A8FF}[bone], 1);
                at = at.add(way.scale(long_));
            }
        }
    }

    // ---------- Acero Fantasmal ----------
    private void cage(MageCue cue, double age) {
        double left = cue.ticks() - age, shut = 1 - Mth.clamp(left / 4, 0, 1);
        for (int i = 0; i < SteelMageEntity.SWORDS; i++) {
            double born = age - i;
            if (born < 0) { continue; }
            double size = 2.7 * ease(born / 3) * fade(age, cue.ticks()), angle = i * TURN / SteelMageEntity.SWORDS + .02 * Math.min(age, cue.ticks() - 4);
            Vec3 out = new Vec3(Math.cos(angle), 0, Math.sin(angle)), at = cue.point().add(out.scale(SteelMageEntity.CAGE_RADIUS * (1 - .72 * shut * shut)));
            sword(at.add(0, 1.15 + 1.4 * (1 - ease(born / 4)) + .05 * Math.sin(time * .3 + i) - .3 * shut, 0), out.scale(-1).add(0, -.18, 0), size);
        }
    }

    private void thrust(MageCue cue, double age) {
        double fade = 1 - age / 9;
        Vec3 way = cue.other().subtract(cue.point());
        if (fade <= 0 || way.lengthSqr() < .1) { return; }
        Vec3 on = way.normalize(), side = on.cross(UP).normalize();
        for (int i = 0; i < 9; i++) {
            double from = .25 * noise(i), to = .8 + .35 * noise(i + 9), thick = .025 + .03 * noise(i + 18);
            Vec3 lane = side.scale(.7 * signed(i + 27)).add(0, .5 + 1.2 * noise(i + 36), 0), a = cue.point().add(way.scale(from + (to - from) * (1 - fade) * .7)).add(lane), b = cue.point().add(way.scale(to)).add(lane);
            box(mesh.pigment, a.lerp(b, .5), b.subtract(a).scale(.5), UP.scale(thick), side.scale(thick), STEEL[i % 3], .85 * fade);
        }
    }
}
