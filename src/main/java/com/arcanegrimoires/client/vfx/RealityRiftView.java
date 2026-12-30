package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.RealityRift;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/** Realidad Partida: the light in the raised hand, the line it draws, and the strip of open space between both halves. */
final class RealityRiftView implements CinemaScript {
    private static final int WHITE = 0xFFFFFF, GOLD = 0xFFE9B0, LAVENDER = 0xD9CCFF, VIOLET = 0x977EFF, STAR = 0xBFEAFF;
    private static final int ABYSS = 0x020106, NEBULA = 0x35176B, DUST = 0x14295C;
    private static final double TURN = Math.PI * 2;
    /** Outline samples per side, layers from the depths to the sky, and stars behind the opening. */
    private static final int SIDE = 22, LAYERS = 26, STARS = 420, DEBRIS = 64;
    private static final int OUTLINE = SIDE * 2;
    private static final int[] HEARTBEATS = {2, 8, 21, 26};
    private static final int FADE = 24;
    private static final int[] CLOSE_DETOURS = {0, 35, -35, 70, -70, 110, -110, 150, 180}, WIDE_DETOURS = {0, 20, -20, 40, -40};

    private final int caster;
    private final long seed;
    private final Vec3 origin, forward, right;
    private final float yaw;
    private final double[] heights = new double[LAYERS + 1];
    private final double[] jags = new double[LAYERS + 1];
    private final List<Chunk> debris = new ArrayList<>();
    private final Vec3[] stars = new Vec3[STARS];
    /** Ground height along the seam and along each edge of the open strip. */
    private final double[] seam = new double[SIDE + 1];
    private final double[] ground = new double[OUTLINE];
    private int synchronizedAge, received;
    private SoundInstance theme;
    private Vec3 palm;
    private int palmFrame = -1;
    private int framed, detour;
    private AbstractClientPlayer posed;

    private record Chunk(BlockState state, Vec3 rest, double along, float delay, float height, float spin, float size, int light) {}

    RealityRiftView(ArcaneVisuals.RealityRiftState packet, int tick, ClientLevel world) {
        caster = packet.player();
        seed = packet.sequence() * 31L + packet.player();
        origin = packet.origin();
        yaw = packet.yaw();
        forward = Vec3.directionFromRotation(0, yaw);
        right = new Vec3(-forward.z, 0, forward.x);
        sync(packet.age(), tick);
        int buried = 4;
        for (int i = 0; i <= LAYERS; i++) {
            heights[i] = i < buried ? -RealityRift.DEPTH * Math.pow(1 - i / (double) buried, 1.7)
                    : RealityRift.HEIGHT * Math.pow((i - buried) / (double) (LAYERS - buried), 1.75);
            jags[i] = hash(i * 3 + 11) * 2 - 1;
        }
        for (int i = 0; i <= SIDE; i++) { seam[i] = floor(world, at(i / (double) SIDE, 0)); }
        for (int i = 0; i < OUTLINE; i++) {
            ground[i] = floor(world, at(along(i), side(i) * RealityRift.HALF_WIDTH * RealityRift.profile(along(i))));
        }
        for (int i = 0; i < STARS; i++) {
            double turn = (hash(1000 + i) - .5) * 2.6, lift = hash(2000 + i);
            Vec3 heading = forward.scale(Math.cos(turn)).add(right.scale(Math.sin(turn)));
            stars[i] = origin.add(heading.scale(260)).add(0, -90 + 360 * lift, 0);
        }
        for (int i = 0; i < DEBRIS; i++) { collect(world, i); }
    }

    private void collect(ClientLevel world, int i) {
        double along = .04 + .94 * hash(3000 + i);
        double beside = (i % 2 == 0 ? 1 : -1) * (RealityRift.HALF_WIDTH * RealityRift.profile(along) + .4 + 3.4 * hash(3100 + i));
        Vec3 point = at(along, beside);
        BlockPos pos = BlockPos.containing(point.x, floor(world, point) - .5, point.z);
        if (!world.hasChunkAt(pos)) { return; }
        BlockState state = world.getBlockState(pos);
        if (state.isAir() || state.getRenderShape() != RenderShape.MODEL) { return; }
        debris.add(new Chunk(state, Vec3.atCenterOf(pos), along, (float) (along * 16 + 5 * hash(3200 + i)),
                (float) (2.5 + 15 * hash(3300 + i)), (float) (hash(3400 + i) * 2 - 1), (float) (.35 + .75 * hash(3500 + i)),
                LightTexture.pack(Math.max(5, world.getBrightness(LightLayer.BLOCK, pos.above())), Math.max(12, world.getBrightness(LightLayer.SKY, pos.above())))));
    }

    /** Uneven ground is followed only a little, so a ravine or a tower never bends the seam out of sight. */
    private double floor(ClientLevel world, Vec3 point) {
        int height = world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(point.x), Mth.floor(point.z));
        return Mth.clamp(height, origin.y - 12, origin.y + 12);
    }

    private Vec3 at(double along, double beside) {
        return origin.add(forward.scale(RealityRift.NEAR + RealityRift.LENGTH * along)).add(right.scale(beside));
    }

    /** The outline goes up the right edge and back down the left one. */
    private static double along(int index) { return index <= SIDE ? index / (double) SIDE : (OUTLINE - index) / (double) SIDE; }
    private static int side(int index) { return index <= SIDE ? 1 : -1; }

    void sync(int age, int tick) {
        synchronizedAge = age;
        received = tick;
    }

    @Override public float age(float tick) { return synchronizedAge + tick - received; }
    @Override public int caster() { return caster; }
    @Override public int cameraReturn() { return RealityRift.CAMERA_RETURN; }
    @Override public int cameraEnd() { return RealityRift.CAMERA_END; }

    boolean finished(int tick) { return age(tick) >= RealityRift.DURATION; }

    void close(boolean cut) {
        if (!cut) { return; }
        SpellCinema.stop(theme);
        if (posed != null) { SpellPose.REALITY_RIFT.stop(posed); }
    }

    /** Keeps the body turned to the seam: the mouse must not swing it around while the camera is elsewhere. */
    void update(ClientLevel world, int tick) {
        float age = age(tick);
        if (world.getEntity(caster) instanceof AbstractClientPlayer player && player != posed) {
            posed = player;
            SpellPose.REALITY_RIFT.play(player, age);
        }
        if (age >= RealityRift.CAMERA_RETURN || !(world.getEntity(caster) instanceof LivingEntity body)) { return; }
        body.yBodyRot = body.yBodyRotO = yaw;
        if (body == Minecraft.getInstance().player) {
            body.setYRot(yaw);
            body.setXRot(0);
            body.yRotO = body.yHeadRot = body.yHeadRotO = yaw;
            body.xRotO = 0;
        }
    }

    void capturePalm(Vec3 point, int frame) {
        palm = point;
        palmFrame = frame;
    }

    @Override
    public void cues(LocalPlayer player, float from, float to) {
        if (theme == null && BlackHoleCinema.crossed(from, to, 0)) { theme = SpellCinema.theme("realidad_partida_tema"); }
    }

    @Override
    public ChronostasisCamera.Shot frame(LocalPlayer player, BlockGetter world, float partial, float age) {
        Vec3 feet = player.getPosition(partial);
        double hand = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        Vec3 side = right.scale(hand);
        if (age < 22) {
            float p = ProceduralPlayerPose.inOutSine(age / 22);
            Vec3 location = feet.add(forward.scale(2.7 - .3 * p)).add(side.scale(-1.5 + .5 * p)).add(0, .95 + .2 * p, 0);
            return shot(world, player, feet, location, feet.add(side.scale(.12 * p)).add(0, 1.35 + .45 * p, 0), 54 - 6 * p, 1);
        }
        if (age < RealityRift.CUT) {
            float p = ProceduralPlayerPose.inOutSine((age - 22) / (RealityRift.CUT - 22));
            Vec3 light = feet.add(side.scale(.30)).add(0, 2.02, 0);
            Vec3 location = feet.add(forward.scale(2.4 - .4 * p)).add(side.scale(-.95 + .5 * p)).add(0, 1.4 + .15 * p, 0);
            return shot(world, player, feet, location, light, 48 - 8 * p, 2);
        }
        if (age < 100) {
            float p = ProceduralPlayerPose.inOutSine((age - RealityRift.CUT) / (100F - RealityRift.CUT));
            float recoil = age < RealityRift.OPEN ? 0 : ProceduralPlayerPose.outCubic((age - RealityRift.OPEN) / 12);
            Vec3 location = feet.subtract(forward.scale(5.2 + 1.1 * p + 1.5 * recoil)).add(side.scale(-1.5 + .35 * p)).add(0, 1.15 + .4 * p, 0);
            Vec3 target = feet.add(forward.scale(20)).add(0, 5.5 + 3.2 * p, 0);
            return shot(world, player, feet, location, target, 70 + 9 * recoil, 3);
        }
        float p = ProceduralPlayerPose.inOutSine((age - 100) / (RealityRift.CAMERA_END - 100F));
        Vec3 location = feet.subtract(forward.scale(3.1 + 2.6 * p)).add(side.scale(1.7 - .4 * p)).add(0, .55 + 1.1 * p, 0);
        return shot(world, player, feet, location, feet.add(forward.scale(20)).add(0, 14 - 6 * p, 0), 82 - 6 * p, 4);
    }

    /** With a wall in the way the camera walks around the caster instead of ending up inside their head. */
    private ChronostasisCamera.Shot shot(BlockGetter world, LocalPlayer player, Vec3 feet, Vec3 location, Vec3 target, double fov, int plane) {
        Vec3 anchor = feet.add(0, 1.5, 0);
        if (framed != plane) {
            framed = plane;
            detour = 0;
            double wanted = location.distanceTo(anchor), best = -1;
            for (int degrees : plane <= 2 ? CLOSE_DETOURS : WIDE_DETOURS) {
                double clear = SpellCinema.clip(world, player, anchor, around(feet, location, degrees)).distanceTo(anchor);
                if (clear > best + .2) { best = clear; detour = degrees; }
                if (clear > wanted * .92) { break; }
            }
        }
        return SpellCinema.look(world, player, anchor, around(feet, location, detour), target, fov, plane);
    }

    private static Vec3 around(Vec3 feet, Vec3 location, int degrees) {
        return feet.add(location.subtract(feet).yRot(degrees * Mth.DEG_TO_RAD));
    }

    void render(PoseStack stack, MultiBufferSource blocks, ArcaneMesh glow, ArcaneMesh dark, Vec3 eye, Entity owner,
                int tick, float partial, int frame) {
        float age = age(tick + partial);
        if (age < 0 || age >= RealityRift.DURATION || origin.distanceToSqr(eye) > 220 * 220) { return; }
        boolean shaders = RiftShaders.ready();
        // Whatever is a source of light goes to the screen and, once more, to the buffer that blooms.
        // None of it may write depth, which the screen pass reads as solid ground.
        ArcaneMesh light = shaders ? new ArcaneMesh(stack, VertexMultiConsumer.create(blocks.getBuffer(AshFire.LIGHT),
                blocks.getBuffer(RiftShaders.GLOW))) : glow;
        if (shaders) { glow = new ArcaneMesh(stack, blocks.getBuffer(AshFire.LIGHT)); }
        double opening = RealityRift.opening(age);
        Vec3 palmNow = origin.add(right.scale(.36)).add(0, 1.95, 0);
        boolean held = age < RealityRift.OPEN + 14 && owner != null && !owner.isInvisible();
        if (held) {
            palmNow = palmFrame == frame ? palm : owner.getPosition(partial).add(right.scale(.36)).add(0, 1.95, 0);
            hand(stack, blocks, light, eye, palmNow, age, shaders);
        }
        if (shaders) {
            RiftShaders.prepare(age, forward);
            RiftShaders.bend(picture(eye, palmNow, held, age, opening), frame);
        }
        dusk(dark, eye, age);
        if (age >= RealityRift.CUT) { seam(light, eye, age, opening); }
        if (opening > 0) {
            strip(glow, light, shaders ? new ArcaneMesh(stack, blocks.getBuffer(RiftShaders.SPACE)) : dark, eye, age, opening, shaders);
        }
        if (age >= RealityRift.OPEN) { debris(stack, blocks, eye, age); }
        if (age >= RealityRift.CLOSED) { aftershock(light, eye, age - RealityRift.CLOSED); }
    }

    /** The cut, every beat and the slam each send one wave; between them only the light of the edges is left. */
    private RiftShaders.Picture picture(Vec3 eye, Vec3 hand, boolean held, float age, double opening) {
        double near = Math.max(0, 1 - Math.max(0, distance(eye) - 20) / 90);
        float since = 1000, force = 0;
        if (age >= RealityRift.CLOSED) {
            since = age - RealityRift.CLOSED;
            force = 1;
        } else if (RealityRift.beat(age) >= 0) {
            since = (float) RealityRift.sinceBeat(age);
            force = .8F;
        } else if (age >= RealityRift.CUT) {
            since = age - RealityRift.CUT;
            force = 1.2F;
        }
        float light = (float) Math.min(1, opening * 3) * (.75F + .7F * jolt(age));
        if (age >= RealityRift.CUT && opening <= 0) { light = .9F * (float) Math.exp(-since * .12); }
        float charge = age < RealityRift.CUT ? ProceduralPlayerPose.inOutSine(age / (RealityRift.CUT - 6F)) : (float) Math.exp(-(age - RealityRift.CUT) * .25);
        float power = (float) (near * Minecraft.getInstance().options.screenEffectScale().get());
        return new RiftShaders.Picture(origin.subtract(eye), forward, age, opening, since, force, light, charge, power,
                hand.subtract(eye), held ? handPower(age) : 0);
    }

    private static float handPower(float age) {
        float grown = ProceduralPlayerPose.outCubic((age - 1) / 30);
        float fade = 1 - Mth.clamp((age - RealityRift.OPEN) / 10, 0, 1);
        return age < 1 ? 0 : (.35F + .65F * grown + .5F * pulse(age)) * fade * (age < RealityRift.CUT ? 1 : .7F);
    }

    private static float pulse(float age) {
        float pulse = 0;
        for (int beat : HEARTBEATS) { if (age >= beat) { pulse += (float) Math.exp(-(age - beat) * .42); } }
        return Math.min(1, pulse);
    }

    /** 1 on the beat that moves the halves, gone before the next one. */
    private static float jolt(float age) {
        return age >= RealityRift.CLOSED ? 0 : (float) Math.exp(-RealityRift.sinceBeat(age) * .35);
    }

    /** Lightning gathers in the palm, tears in two, and both lights meet again as the line that cuts the world. */
    private void hand(PoseStack stack, MultiBufferSource buffers, ArcaneMesh glow, Vec3 eye, Vec3 at, float age, boolean shaders) {
        float grown = ProceduralPlayerPose.outCubic((age - 1) / 30);
        float fade = 1 - Mth.clamp((age - RealityRift.OPEN) / 10, 0, 1);
        float split = Mth.clamp((age - RealityRift.SPLIT) / 3, 0, 1) * (1 - ProceduralPlayerPose.cubic((age - RealityRift.CUT + 3) / 3));
        float power = handPower(age);
        if (power <= .01F || age < 1) { return; }
        Vec3 toward = eye.subtract(at).normalize();
        Vec3 side = LeviathanBiteView.side(toward), up = toward.cross(side).normalize();
        int step = (int) (age / 1.5F);
        for (int half = 0; half < (split > .01F ? 2 : 1); half++) {
            Vec3 light = at.add(0, .1, 0).add(right.scale((half * 2 - 1) * .62 * split));
            double size = (.10 + .13 * grown + .10 * pulse(age)) * (1 - .3 * split) * (.92 + .08 * Math.sin(age * 4.1));
            if (shaders) {
                RiftShaders.orb(stack, buffers.getBuffer(RiftShaders.ORB), light, side, up, size * 6.5, 0xA58CFF, power);
                glow.glowDisc(light, side, up, size * .6, LAVENDER, .8F * power);
            } else {
                glow.glowDisc(light, side, up, size * 3.4, VIOLET, .42F * power);
                glow.glowDisc(light, side, up, size * 1.5, LAVENDER, .6F * power);
                glow.glowDisc(light, side, up, size * .75, WHITE, power);
            }
            double flare = (1.1 + 1.9 * grown + 1.6 * pulse(age)) * fade;
            glow.line(light.subtract(side.scale(flare)), light.add(side.scale(flare)), toward, .016, LAVENDER, .75F * power);
            glow.line(light.subtract(up.scale(flare * .6)), light.add(up.scale(flare * .6)), toward, .012, WHITE, .6F * power);
            int bolts = 3 + (int) (5 * grown);
            for (int i = 0; i < bolts; i++) {
                int salt = step * 53 + i * 17 + half * 701;
                if (hash(salt) < .22) { continue; }
                double angle = TURN * hash(salt + 1), rise = hash(salt + 2) * 1.7 - .6;
                double reach = (.35 + .75 * grown) * (.45 + .75 * hash(salt + 3));
                Vec3 end = light.add(new Vec3(Math.cos(angle), rise, Math.sin(angle)).normalize().scale(reach));
                VolumeMesh.arc(glow, light, end, salt, .005 + .005 * grown, VIOLET, i % 3 == 0 ? GOLD : WHITE, power);
            }
        }
        if (split > .05F) {
            Vec3 spread = right.scale(.62 * split), core = at.add(0, .1, 0);
            VolumeMesh.arc(glow, core.subtract(spread), core.add(spread), step * 91, .009, VIOLET, WHITE, power * split);
        }
        // Sparks run down the arm and up from the ground while the light feeds.
        for (int i = 0; i < 26 && age < RealityRift.CUT; i++) {
            double progress = (age * .05 + hash(4000 + i)) % 1, angle = i * 2.399963 + progress * 3.5;
            double radius = (1 - progress) * (1.1 + 1.3 * hash(4100 + i));
            Vec3 point = at.add(Math.cos(angle) * radius, (progress - 1) * (.4 + 1.5 * hash(4200 + i)) + .1, Math.sin(angle) * radius);
            glow.cross(point, point.lerp(at, .09), .010, i % 4 == 0 ? GOLD : LAVENDER, power * (float) Math.sin(progress * Math.PI));
        }
        float bolt = age - RealityRift.CUT;
        if (bolt >= 0 && bolt < 12) {
            float strength = 1 - bolt / 12;
            Vec3 sky = at.add(forward.scale(9)).add(0, 70, 0), middle = at.lerp(sky, .35);
            VolumeMesh.arc(glow, at, middle, step * 7 + 3, .10 * strength, VIOLET, WHITE, strength);
            VolumeMesh.arc(glow, middle, sky, step * 7 + 9, .16 * strength, VIOLET, WHITE, strength);
        }
    }

    /** The sky goes dark behind everything, so that the light is the only thing left to look at. */
    private void dusk(ArcaneMesh dark, Vec3 eye, float age) {
        double near = Math.max(0, 1 - Math.max(0, distance(eye) - 40) / 80);
        float depth = (float) (near * .80 * ProceduralPlayerPose.inOutSine(age / 34)
                * (1 - ProceduralPlayerPose.inOutSine((age - RealityRift.CAMERA_END) / (RealityRift.DURATION - RealityRift.CAMERA_END))));
        if (depth <= .01F) { return; }
        int rows = 8, sides = 16;
        for (int row = 0; row < rows; row++) {
            for (int i = 0; i < sides; i++) {
                dark.quad(dome(eye, row, i, rows, sides), dome(eye, row, i + 1, rows, sides),
                        dome(eye, row + 1, i + 1, rows, sides), dome(eye, row + 1, i, rows, sides), 0x07030F, depth);
            }
        }
    }

    private static Vec3 dome(Vec3 eye, int row, int i, int rows, int sides) {
        double lift = Math.PI * row / rows - Math.PI / 2, turn = TURN * i / sides;
        return eye.add(240 * Math.cos(lift) * Math.cos(turn), 240 * Math.sin(lift), 240 * Math.cos(lift) * Math.sin(turn));
    }

    /** The cut itself: a crack that runs over the ground away from the caster and a blade of light up to the sky. */
    private void seam(ArcaneMesh glow, Vec3 eye, float age, double opening) {
        float run = ProceduralPlayerPose.outCubic((age - RealityRift.CUT) / 9);
        float gone = Mth.clamp((age - RealityRift.CLOSED) / FADE, 0, 1);
        float closing = age < RealityRift.CLOSED ? 0 : 1 - gone;
        float line = age < RealityRift.OPEN ? 1 : age < RealityRift.CLOSED ? (float) (1 - Math.min(1, opening * 12)) : closing * closing;
        if (line <= .01F) { return; }
        float shiver = .82F + .18F * Mth.sin(age * 3.7F);
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 before = null;
        for (int i = 0; i <= SIDE; i++) {
            double along = i / (double) SIDE;
            if (along > run) { break; }
            double bend = i == 0 ? 0 : (hash(5000 + i) - .5) * .7;
            Vec3 here = at(along, bend).with(net.minecraft.core.Direction.Axis.Y, seam[i] + .07);
            if (before != null) {
                glow.line(before, here, up, 1.5, VIOLET, .30F * line * shiver);
                glow.line(before, here, up, .42, LAVENDER, .7F * line);
                glow.line(before, here, up, .15, WHITE, line);
                if (i % 2 == 0) {
                    double turn = (hash(5100 + i) > .5 ? 1 : -1) * (1.5 + 4 * hash(5200 + i));
                    Vec3 tip = at(along + .05, turn).with(net.minecraft.core.Direction.Axis.Y, seam[i] + .07);
                    glow.line(here, tip, up, .09, LAVENDER, .7F * line * shiver);
                }
            }
            before = here;
        }
        double height = RealityRift.HEIGHT * ProceduralPlayerPose.outCubic((age - RealityRift.CUT) / 5);
        for (int blade = 0; blade < 3; blade++) {
            double along = blade == 0 ? RealityRift.WIDEST : blade == 1 ? .42 : .12;
            if (along > run) { continue; }
            Vec3 foot = at(along, 0).with(net.minecraft.core.Direction.Axis.Y, origin.y);
            Vec3 face = eye.subtract(foot).multiply(1, 0, 1).normalize();
            double thick = (.05 + .006 * foot.distanceTo(eye)) * shiver;
            Vec3 low = foot;
            for (int i = 1; i <= LAYERS; i++) {
                if (heights[i] <= 0) { continue; }
                Vec3 high = foot.add(right.scale(jags[i] * .16)).add(0, Math.min(height, heights[i]), 0);
                glow.line(low, high, face, thick * 7, VIOLET, .20F * line);
                glow.line(low, high, face, thick * 2.4, LAVENDER, .55F * line);
                glow.line(low, high, face, thick * .8, WHITE, line);
                low = high;
                if (heights[i] >= height) { break; }
            }
        }
    }

    /** The strip is a column with the outline of an open wound. Its walls are space, its two outer edges burn. */
    private void strip(ArcaneMesh glow, ArcaneMesh light, ArcaneMesh space, Vec3 eye, float age, double opening, boolean shaders) {
        Vec3[] low = layer(0, opening), high;
        // The shader paints space by itself and only reads the beat from the colour.
        int flash = (int) (255 * jolt(age)) << 16;
        int[] lowTint = shaders ? null : tint(low, eye, age), highTint = null;
        Vec3 middle = at(.5, 0);
        Vec3 ahead = middle.subtract(eye).multiply(1, 0, 1);
        boolean outside = !RealityRift.touches(eye.subtract(origin).dot(forward), eye.subtract(origin).dot(right), .3, opening);
        ahead = ahead.lengthSqr() < .01 ? forward : ahead.normalize();
        Vec3 across = new Vec3(-ahead.z, 0, ahead.x);
        // The two outer corners are picked once for the whole height, or the edge would jump between layers.
        int left = 0, farRight = 0;
        double least = Double.MAX_VALUE, most = -Double.MAX_VALUE;
        for (int i = 0; outside && i < OUTLINE; i++) {
            Vec3 offset = low[i].subtract(eye);
            double bearing = Math.atan2(offset.dot(across), offset.dot(ahead));
            if (bearing < least) { least = bearing; left = i; }
            if (bearing > most) { most = bearing; farRight = i; }
        }
        float burn = 1 + 1.1F * jolt(age);
        for (int row = 1; row <= LAYERS; row++) {
            high = layer(row, opening);
            if (!shaders) { highTint = tint(high, eye, age); }
            for (int i = 0; i < OUTLINE; i++) {
                int next = (i + 1) % OUTLINE;
                if (shaders) {
                    space.quad(low[i], low[next], high[next], high[i], flash, 1);
                    continue;
                }
                space.coloredQuad(low[i], low[next], high[next], high[i], lowTint[i], lowTint[next], highTint[next], highTint[i], 1);
            }
            if (outside) {
                edge(glow, light, eye, low[left], high[left], across.scale(-1), age, burn);
                edge(glow, light, eye, low[farRight], high[farRight], across, age + 1.3F, burn);
            }
            low = high;
            lowTint = highTint;
        }
        rim(light, age, opening, burn);
        if (outside) { stars(glow, eye, age, opening); }
    }

    private Vec3[] layer(int row, double opening) {
        Vec3[] points = new Vec3[OUTLINE];
        double tear = jags[row] * .55 * Math.min(1, opening * 4);
        for (int i = 0; i < OUTLINE; i++) {
            double width = RealityRift.HALF_WIDTH * RealityRift.profile(along(i)) * opening;
            double beside = side(i) * width;
            if (width > 0) { beside += Mth.clamp(tear, -width * .5, width * .5); }
            points[i] = at(along(i), beside).add(0, heights[row], 0);
        }
        return points;
    }

    /** Clouds are placed by the direction they are seen in, so they stay far behind the opening when the eye moves. */
    private int[] tint(Vec3[] points, Vec3 eye, float age) {
        int[] tints = new int[points.length];
        for (int i = 0; i < points.length; i++) {
            Vec3 look = points[i].subtract(eye).normalize();
            double u = look.dot(right), v = look.y, w = look.dot(forward), drift = age * .006;
            double cloud = .5 + .25 * Math.sin(u * 7.3 + v * 3.1 + drift) + .25 * Math.sin(v * 8.7 - u * 4.4 + w * 2 - drift * 1.6);
            double haze = .5 + .5 * Math.sin(u * 3.7 - v * 6.1 + 1.3 + drift);
            tints[i] = VolumeMesh.blend(VolumeMesh.blend(ABYSS, NEBULA, .85 * cloud * cloud), DUST, .45 * haze * haze);
        }
        return tints;
    }

    private void edge(ArcaneMesh glow, ArcaneMesh light, Vec3 eye, Vec3 low, Vec3 high, Vec3 outward, float phase, float burn) {
        Vec3 middle = low.lerp(high, .5), face = eye.subtract(middle).normalize();
        double reach = middle.distanceTo(eye), wide = .06 + .007 * reach;
        float flicker = (.84F + .16F * Mth.sin(phase * 2.3F)) * burn;
        Vec3 halo = outward.scale(wide * 14);
        // The halo only spills outwards; space itself stays dark.
        glow.shaded(low, VIOLET, .50F * flicker, high, VIOLET, .50F * flicker, high.add(halo), VIOLET, 0, low.add(halo), VIOLET, 0);
        light.line(low, high, face, wide * 2.6, LAVENDER, .55F * flicker);
        light.line(low, high, face, wide * 1.1, GOLD, .85F * flicker);
        light.line(low, high, face, wide * .5, WHITE, flicker);
    }

    private void rim(ArcaneMesh glow, float age, double opening, float burn) {
        Vec3 up = new Vec3(0, 1, 0);
        Vec3 before = rimPoint(OUTLINE - 1, opening);
        for (int i = 0; i < OUTLINE; i++) {
            Vec3 here = rimPoint(i, opening);
            float flicker = burn * (.8F + .2F * Mth.sin(age * 1.9F + i * 2.1F));
            glow.line(before, here, up, 1.8, VIOLET, .32F * flicker);
            glow.line(before, here, up, .5, GOLD, .7F * flicker);
            glow.line(before, here, up, .18, WHITE, flicker);
            before = here;
        }
        int step = (int) (age / 2);
        for (int i = 0; i < 7; i++) {
            int salt = 6000 + step * 31 + i * 7, index = 1 + (int) (hash(salt) * (OUTLINE - 2));
            if (hash(salt + 1) < .45) { continue; }
            Vec3 from = rimPoint(index, opening);
            Vec3 to = from.add(right.scale(side(index) * (1 + 3 * hash(salt + 2)))).add(0, 2 + 7 * hash(salt + 3), 0);
            VolumeMesh.arc(glow, from, to, salt, .05, VIOLET, WHITE, .9F * burn);
        }
    }

    private Vec3 rimPoint(int i, double opening) {
        double along = along(i), beside = side(i) * (RealityRift.HALF_WIDTH * RealityRift.profile(along) * opening + .06);
        double height = Mth.lerp(opening, seam[(int) Math.round(along * SIDE)], ground[i]);
        return at(along, beside).with(net.minecraft.core.Direction.Axis.Y, height + .07);
    }

    /** Each star hangs far beyond the strip and is painted where the line of sight enters it. */
    private void stars(ArcaneMesh glow, Vec3 eye, float age, double opening) {
        double[] ahead = new double[OUTLINE], beside = new double[OUTLINE];
        for (int i = 0; i < OUTLINE; i++) {
            ahead[i] = RealityRift.NEAR + RealityRift.LENGTH * along(i);
            beside[i] = side(i) * RealityRift.HALF_WIDTH * RealityRift.profile(along(i)) * opening * .93;
        }
        Vec3 offset = eye.subtract(origin);
        double x = offset.dot(forward), z = offset.dot(right);
        float shown = Mth.clamp((age - RealityRift.OPEN) / 4, 0, 1);
        for (int s = 0; s < STARS; s++) {
            Vec3 sight = stars[s].subtract(eye);
            double dx = sight.dot(forward), dz = sight.dot(right), nearest = 1;
            for (int i = 0; i < OUTLINE; i++) {
                int next = (i + 1) % OUTLINE;
                double ex = ahead[next] - ahead[i], ez = beside[next] - beside[i];
                double cross = dx * ez - dz * ex;
                if (Math.abs(cross) < 1e-9) { continue; }
                double ax = ahead[i] - x, az = beside[i] - z;
                double t = (ax * ez - az * ex) / cross, u = (ax * dz - az * dx) / cross;
                if (t > 0 && t < nearest && u >= 0 && u <= 1) { nearest = t; }
            }
            if (nearest >= 1) { continue; }
            double reach = sight.length() * nearest;
            Vec3 toward = sight.normalize().scale(-1);
            Vec3 point = eye.add(sight.scale(nearest)).add(toward.scale(Math.min(2.4, reach * .06)));
            if (point.y > origin.y + RealityRift.HEIGHT || point.y < origin.y - RealityRift.DEPTH) { continue; }
            Vec3 side = LeviathanBiteView.side(toward), up = toward.cross(side).normalize();
            double bright = hash(7000 + s), size = reach * (.0016 + .0042 * bright * bright * bright);
            float twinkle = shown * (float) (.62 + .38 * Math.sin(age * (.12 + .3 * hash(7100 + s)) + s));
            int color = s % 7 == 0 ? GOLD : s % 3 == 0 ? STAR : WHITE;
            glow.glowDisc(point, side, up, size * 3.4, s % 5 == 0 ? VIOLET : color, .5F * twinkle);
            glow.line(point.subtract(side.scale(size)), point.add(side.scale(size)), toward, size * 1.6, color, twinkle);
            if (bright > .86) {
                glow.line(point.subtract(side.scale(size * 5)), point.add(side.scale(size * 5)), toward, size * .3, WHITE, twinkle);
                glow.line(point.subtract(up.scale(size * 5)), point.add(up.scale(size * 5)), toward, size * .3, WHITE, twinkle);
            }
        }
    }

    /** Pieces of ground come loose beside the edges, hang in the air, and fall into the seam when it shuts. */
    private void debris(PoseStack stack, MultiBufferSource buffers, Vec3 eye, float age) {
        if (age >= RealityRift.CLOSED) { return; }
        var renderer = Minecraft.getInstance().getBlockRenderer();
        for (int i = 0; i < debris.size(); i++) {
            Chunk chunk = debris.get(i);
            float loose = age - RealityRift.OPEN - chunk.delay;
            if (loose <= 0) { continue; }
            float rise = ProceduralPlayerPose.outCubic(loose / 46);
            float pull = age < RealityRift.CLOSE ? 0 : (float) (1 - RealityRift.opening(age));
            float scale = chunk.size * Mth.clamp(loose / 5, 0, 1) * (1 - pull);
            if (scale < .02F) { continue; }
            Vec3 floating = chunk.rest.add(0, chunk.height * rise + .25 * Math.sin(age * .08 + i), 0);
            Vec3 point = floating.lerp(at(chunk.along, 0).add(0, chunk.height * .5, 0), pull);
            if (point.distanceToSqr(eye) > 120 * 120) { continue; }
            stack.pushPose();
            stack.translate(point.x, point.y, point.z);
            stack.mulPose(Axis.YP.rotation(loose * .04F * chunk.spin));
            stack.mulPose(Axis.XP.rotation(loose * .03F * (chunk.spin + .4F)));
            stack.scale(scale, scale, scale);
            stack.translate(-.5, -.5, -.5);
            renderer.renderSingleBlock(chunk.state, stack, buffers, chunk.light, OverlayTexture.NO_OVERLAY);
            stack.popPose();
        }
    }

    private void aftershock(ArcaneMesh glow, Vec3 eye, float elapsed) {
        float t = Mth.clamp(elapsed / FADE, 0, 1), fade = (1 - t) * (1 - t);
        Vec3 center = at(RealityRift.WIDEST * .7, 0).with(net.minecraft.core.Direction.Axis.Y, seam[SIDE / 2] + .3);
        Vec3 x = new Vec3(1, 0, 0), z = new Vec3(0, 0, 1);
        double radius = 3 + 34 * ProceduralPlayerPose.outCubic(t);
        glow.ring(center, x, z, radius, 0, 96, 1.6 * (1 - t) + .1, LAVENDER, fade * .8F);
        glow.ring(center, x, z, radius * .9, 0, 96, 3 * (1 - t), VIOLET, fade * .4F);
        for (int i = 0; i < 40; i++) {
            double along = hash(8000 + i), beside = (hash(8100 + i) - .5) * 2.4;
            Vec3 point = at(along, beside * (1 + 3 * t)).with(net.minecraft.core.Direction.Axis.Y,
                    seam[(int) (along * SIDE)] + 14 * hash(8200 + i) + 3 * t);
            glow.cross(point, point.add(0, .4, 0), .06, i % 3 == 0 ? GOLD : LAVENDER, fade);
        }
    }

    private double distance(Vec3 position) {
        double ahead = Mth.clamp(position.subtract(origin).dot(forward), 0, RealityRift.NEAR + RealityRift.LENGTH);
        return position.distanceTo(origin.add(forward.scale(ahead)));
    }

    Vec3 shake(Vec3 position, float tick) {
        float age = age(tick);
        if (age < 0 || age >= RealityRift.DURATION) { return Vec3.ZERO; }
        double near = Math.max(0, 1 - distance(position) / 70);
        double power = age < RealityRift.CUT ? .10 * age / RealityRift.CUT + .35 * pulse(age) : 0;
        if (age >= RealityRift.CUT) { power += 3.4 * Math.exp(-(age - RealityRift.CUT) * .20); }
        if (age >= RealityRift.OPEN) { power += 2.6 * jolt(age) + .12; }
        if (age >= RealityRift.CLOSED) { power += 4.5 * Math.exp(-(age - RealityRift.CLOSED) * .20); }
        power *= near;
        return new Vec3(Math.sin(age * 2.1) * power * .6 + Math.sin(age * 5.7) * power * .2, Math.cos(age * 2.6) * power, 0);
    }

    void screen(GuiGraphics graphics, LocalPlayer viewer, float tick) {
        float age = age(tick);
        if (age < 0 || age >= RealityRift.DURATION) { return; }
        double intensity = Minecraft.getInstance().options.screenEffectScale().get();
        double near = Math.max(0, 1 - Math.max(0, distance(viewer.getEyePosition()) - 12) / 70) * intensity;
        if (near <= .01) { return; }
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        boolean own = viewer.getId() == caster;
        double veil = age < RealityRift.CUT ? .34 * age / RealityRift.CUT : age < RealityRift.CLOSED ? .16 : 0;
        int shade = (int) (255 * veil * near);
        if (shade > 0) {
            graphics.fillGradient(0, 0, width, height / 3, shade << 24, 0);
            graphics.fillGradient(0, height - height / 3, width, height, 0, shade << 24);
        }
        float blink = age - (RealityRift.CUT - 3);
        if (own && blink >= 0 && blink < 3) {
            // One beat of silence: only the line that is about to cut the world.
            graphics.fill(0, 0, width, height, (int) (255 * intensity) << 24);
            int reach = (int) (height * .5F * ProceduralPlayerPose.outCubic(blink / 2.4F)), alpha = (int) (255 * intensity) << 24;
            graphics.fill(width / 2 - 3, height / 2 - reach, width / 2 + 3, height / 2 + reach, (int) (90 * intensity) << 24 | VIOLET);
            graphics.fill(width / 2 - 1, height / 2 - reach, width / 2 + 1, height / 2 + reach, alpha | WHITE);
        }
        flash(graphics, width, height, age - RealityRift.CUT, 9, 215 * near, 0xF6F0FF);
        if (age < RealityRift.CLOSED) { flash(graphics, width, height, (float) RealityRift.sinceBeat(age), 6, 95 * near, LAVENDER); }
        flash(graphics, width, height, age - RealityRift.CLOSED, 12, 170 * near, 0xF6F0FF);
    }

    private static void flash(GuiGraphics graphics, int width, int height, float elapsed, float span, double strength, int color) {
        if (elapsed < 0 || elapsed >= span) { return; }
        int alpha = (int) (strength * Math.pow(1 - elapsed / span, 2));
        if (alpha > 0) { graphics.fill(0, 0, width, height, alpha << 24 | color); }
    }

    private double hash(int salt) {
        long h = seed * 0x9E3779B97F4A7C15L + salt * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return (h >>> 11) * 0x1.0p-53;
    }
}
