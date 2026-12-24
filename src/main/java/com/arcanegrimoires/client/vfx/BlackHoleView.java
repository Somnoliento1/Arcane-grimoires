package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.magic.BlackHole;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance.Attenuation;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

final class BlackHoleView implements CinemaScript {
    private static final int WHITE = 16777215;
    private static final int HOT = 16770759;
    private static final int LAVENDER = 14273791;
    private static final int VIOLET = 9928703;
    private static final int INDIGO = 4927424;
    private static final int DEEP = 1970007;
    private static final int STAR = 12577279;
    private static final int BLACK = 0;
    private static final double TURN = Math.PI * 2;
    private static final int DEBRIS_BUDGET = 700;
    private final Vec3 center;
    private final Vec3 axis;
    private final Vec3 east;
    private final Vec3 north;
    private final long seed;
    private final int caster;
    private final BlockPos[] positions;
    private final BlockState[] states;
    private final float[] starts;
    private final float[] ends;
    private final float[] hashes;
    private final float keep;
    private final int skyLight;
    private final List<BlackHoleView.Hum> sounds = new ArrayList<>();
    private int synchronizedAge;
    private int received;
    private int crumbleCursor;
    private float currentAge;
    private boolean closed;
    private SoundInstance theme;
    private float lastAge = -1.0F;
    private static final double[] RING_HEIGHT = new double[]{2.75, 3.55, 4.45, 5.45};
    private static final double[] RING_RADIUS = new double[]{0.95, 1.5, 2.15, 2.9};

    BlackHoleView(ArcaneVisuals.BlackHoleState packet, int tick, ClientLevel world) {
        this.center = packet.center();
        this.seed = packet.sequence() * 31L + packet.player();
        this.caster = packet.player();
        double tilt = Math.toRadians(16.0);
        double heading = hash(this.seed, 7) * (Math.PI * 2);
        this.axis = new Vec3(Math.sin(tilt) * Math.cos(heading), Math.cos(tilt), Math.sin(tilt) * Math.sin(heading)).normalize();
        this.east = this.axis.cross(new Vec3(0.0, 0.0, 1.0)).normalize();
        this.north = this.axis.cross(this.east).normalize();
        this.sync(packet.age(), tick);

        record Cell(BlockPos pos, BlockState state, double distance) {
        }

        ArrayList<Cell> cells = new ArrayList<>();
        int span = (int)Math.ceil(20.0) + 1;
        BlockPos origin = BlockPos.containing(this.center);

        for (int x = -span; x <= span; x++) {
            for (int y = -span; y <= span; y++) {
                for (int z = -span; z <= span; z++) {
                    BlockPos pos = origin.offset(x, y, z);
                    double distance = BlackHole.distance(this.center, pos);
                    if (!(distance > 20.0) && world.isInWorldBounds(pos) && world.hasChunkAt(pos)) {
                        BlockState state = world.getBlockState(pos);
                        if (!state.isAir()
                            && state.getRenderShape() != RenderShape.INVISIBLE
                            && !BlackHole.immune(world, pos, state)
                            && !(BlackHole.tornAt(distance) < packet.age())) {
                            cells.add(new Cell(pos, state, distance));
                        }
                    }
                }
            }
        }

        cells.sort((a, b) -> Double.compare(a.distance, b.distance));
        int count = cells.size();
        this.positions = new BlockPos[count];
        this.states = new BlockState[count];
        this.starts = new float[count];
        this.ends = new float[count];
        this.hashes = new float[count];

        for (int i = 0; i < count; i++) {
            Cell cell = cells.get(i);
            this.positions[i] = cell.pos;
            this.states[i] = cell.state;
            this.starts[i] = (float)BlackHole.tornAt(cell.distance);
            this.ends[i] = this.starts[i] + (float)BlackHole.fallTicks(cell.distance);
            this.hashes[i] = (float)hash(cell.pos.asLong(), 3);
        }

        int peak = 1;

        for (int age = 92; age < 216; age++) {
            peak = Math.max(peak, upper(this.starts, age) - upper(this.ends, age));
        }

        this.keep = Math.min(1.0F, 700.0F / peak);
        this.skyLight = world.getBrightness(LightLayer.SKY, BlockPos.containing(this.center));
        SoundManager manager = Minecraft.getInstance().getSoundManager();
        SoundEvent horizon = SpellCinema.custom("agujero_negro_horizonte");
        this.sounds.add(new BlackHoleView.Hum(horizon != null ? horizon : SoundEvents.BEACON_AMBIENT, false));
        this.sounds.add(new BlackHoleView.Hum(SoundEvents.ELYTRA_FLYING, true));
        this.sounds.forEach(manager::play);
    }

    void sync(int age, int tick) {
        this.synchronizedAge = age;
        this.received = tick;
    }

    @Override
    public float age(float tick) {
        return this.synchronizedAge + tick - this.received;
    }

    boolean finished(int tick) {
        return this.age(tick) >= 278.0F;
    }

    @Override
    public int caster() {
        return this.caster;
    }

    @Override
    public int cameraReturn() {
        return 106;
    }

    @Override
    public int cameraEnd() {
        return 122;
    }

    @Override
    public ChronostasisCamera.Shot frame(LocalPlayer player, BlockGetter world, float partial, float age) {
        return BlackHoleCinema.frame(this, player, world, partial, age);
    }

    @Override
    public void cues(LocalPlayer player, float from, float to) {
        if (this.theme == null && BlackHoleCinema.crossed(from, to, 0.0F)) {
            this.theme = SpellCinema.theme("agujero_negro_tema");
        }

        if (this.theme == null) {
            BlackHoleCinema.cues(player, from, to);
        }
    }

    Vec3 center() {
        return this.center;
    }

    void update(int tick) {
        this.currentAge = this.age(tick);
        this.crumble(this.currentAge);
        if (this.lastAge < 236.0F && this.currentAge >= 236.0F && this.currentAge < 239.0F) {
            this.bangSound();
        }

        this.lastAge = this.currentAge;
    }

    private void bangSound() {
        Minecraft minecraft = Minecraft.getInstance();
        if (this.theme == null || !minecraft.getSoundManager().isActive(this.theme)) {
            SoundEvent event = SpellCinema.custom("agujero_negro_bang");
            if (event == null) {
                event = SoundEvents.GENERIC_EXPLODE.value();
            }

            minecraft.getSoundManager()
                .play(new SimpleSoundInstance(event, SoundSource.PLAYERS, 8.0F, 1.0F, RandomSource.create(), this.center.x, this.center.y, this.center.z));
        }
    }

    private boolean scored() {
        return this.theme != null && Minecraft.getInstance().getSoundManager().isActive(this.theme);
    }

    void close() {
        this.close(true);
    }

    void close(boolean cut) {
        this.closed = true;
        SoundManager manager = Minecraft.getInstance().getSoundManager();
        this.sounds.forEach(manager::stop);
        if (cut) {
            SpellCinema.stop(this.theme);
        }
    }

    private void crumble(float age) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null && minecraft.player != null) {
            Vec3 ear = minecraft.player.getEyePosition();
            int played = 0;

            while (this.crumbleCursor < this.starts.length && this.starts[this.crumbleCursor] <= age) {
                int i = this.crumbleCursor++;
                if (played < 3 && !(this.hashes[i] > 0.35F) && !(ear.distanceToSqr(Vec3.atCenterOf(this.positions[i])) > 900.0)) {
                    SoundType sound = this.states[i].getSoundType();
                    minecraft.level
                        .playLocalSound(
                            this.positions[i], sound.getBreakSound(), SoundSource.BLOCKS, 0.55F, sound.getPitch() * (0.55F + this.hashes[i] * 0.4F), false
                        );
                    played++;
                }
            }
        }
    }

    void render(PoseStack stack, MultiBufferSource blocks, ArcaneMesh glow, ArcaneMesh dark, Vec3 eye, Entity owner, int tick, float partial) {
        float age = this.age(tick + partial);
        if (!(age < 0.0F) && !(age >= 278.0F) && !(this.center.distanceToSqr(eye) > 16384.0)) {
            Vec3 toward = eye.subtract(this.center);
            if (!(toward.lengthSqr() < 1.0E-4)) {
                toward = toward.normalize();
                Vec3 side = LeviathanBiteView.side(toward);
                Vec3 up = toward.cross(side).normalize();
                double horizon = BlackHole.horizon(age);
                if (age < 64.0F && owner != null && !owner.isInvisible()) {
                    this.charge(glow, eye, owner.getPosition(partial), age);
                }

                if (age >= 56.0F && age < 106.0F) {
                    this.ignition(glow, age - 56.0F, side, up, toward);
                }

                if (age >= 66.0F && age < 230.0F) {
                    float presence = Mth.clamp((age - 68.0F + 2.0F) / 6.0F, 0.0F, 1.0F);
                    this.shadow(dark, eye, horizon, presence, side, up, toward);
                    this.disk(glow, age, horizon, presence, toward);
                    this.lensing(glow, age, horizon, presence, toward, side, up);
                    this.jets(glow, age, horizon, toward);
                    this.infall(glow, age, horizon, toward);
                    if (age >= 216.0F) {
                        this.collapse(glow, age, horizon, side, up);
                    }
                }

                this.debris(stack, blocks, eye, age, horizon);
                if (age >= 230.0F && age < 238.0F) {
                    this.silence(glow, age, side, up);
                }

                if (age >= 236.0F) {
                    this.bang(glow, age - 236.0F, eye, side, up, toward);
                }
            }
        }
    }

    private void charge(ArcaneMesh glow, Vec3 eye, Vec3 feet, float age) {
        AbstractGrimoire book = Grimoires.get("stellar_void");
        Vec3 x = new Vec3(1.0, 0.0, 0.0);
        Vec3 z = new Vec3(0.0, 0.0, 1.0);
        float release = Mth.clamp((age - 52.0F) / 8.0F, 0.0F, 1.0F);
        int lit = 0;

        for (int ring = 0; ring < 4; ring++) {
            float elapsed = age - BlackHole.RINGS[ring];
            if (!(elapsed < 0.0F)) {
                lit++;
                float open = outBack(Mth.clamp(elapsed / 7.0F, 0.0F, 1.0F));
                float gone = ProceduralPlayerPose.inOutSine(release);
                double radius = RING_RADIUS[ring] * open * (1.0 - gone * 0.85);
                Vec3 at = feet.add(0.0, RING_HEIGHT[ring] + gone * (RING_HEIGHT[3] - RING_HEIGHT[ring] + 0.6), 0.0);
                float alpha = Mth.clamp(elapsed / 4.0F, 0.0F, 1.0F) * (1.0F - gone);
                double spin = (ring % 2 == 0 ? 1 : -1) * age * (3.5 + ring);
                if (radius > 0.02 && alpha > 0.0F) {
                    RunicSeal.draw(glow, book, at, x, z, radius, spin, alpha * 0.95F);
                    glow.ring(at, x, z, radius * 1.04, spin * 0.02, 64, 0.07, 16777215, alpha);
                    glow.ring(at, x, z, radius * 1.14, -spin * 0.015, 64, 0.22, 14273791, alpha * 0.4F);
                    glow.glowDisc(at, x, z, radius * 1.1, 9928703, alpha * 0.14F);
                }

                if (elapsed < 9.0F) {
                    float burst = elapsed / 9.0F;
                    glow.glowDisc(at, x, z, RING_RADIUS[ring] * (1.2 + burst), 16777215, (1.0F - burst) * 0.55F);
                    glow.ring(at, x, z, RING_RADIUS[ring] * (1.0 + 1.6 * burst), 0.0, 64, 0.12 * (1.0F - burst), 14273791, 1.0F - burst);
                }
            }
        }

        if (lit != 0) {
            float column = Math.min(1.0F, lit / 4.0F) * (1.0F - release);
            Vec3 hands = feet.add(0.0, 2.35, 0.0);
            Vec3 top = feet.add(0.0, RING_HEIGHT[Math.max(0, lit - 1)], 0.0);
            Vec3 face = eye.subtract(hands).multiply(1.0, 0.0, 1.0);
            face = face.lengthSqr() < 1.0E-4 ? z : face.normalize();
            double flicker = 0.8 + 0.2 * Math.sin(age * 3.3);
            glow.line(hands, top, face, 0.6 * column * flicker, 9928703, column * 0.35F);
            glow.line(hands, top, face, 0.16 * column, 16777215, column * 0.9F);
            glow.glowDisc(hands, x, z, 0.9 * column * flicker, 14273791, column * 0.6F);

            for (int i = 0; i < 26; i++) {
                double progress = (age * 0.045 + hash(this.seed, 2000 + i)) % 1.0;
                double height = 2.3 + progress * (RING_HEIGHT[Math.max(0, lit - 1)] - 2.1);
                double angle = i * 2.399963 + age * 0.2 + progress * 6.0;
                Vec3 point = ArcaneMesh.radial(feet.add(0.0, height, 0.0), x, z, 0.25 + progress * RING_RADIUS[Math.max(0, lit - 1)] * 0.8, angle);
                glow.cross(point, point.add(0.0, 0.28, 0.0), 0.045, i % 3 == 0 ? 12577279 : 14273791, column * (float)Math.sin(progress * Math.PI));
            }

            float shot = age - 53.0F;
            if (shot >= 0.0F && shot < 12.0F) {
                Vec3 origin = feet.add(0.0, RING_HEIGHT[3] + 0.6, 0.0);
                float travel = ProceduralPlayerPose.outCubic(shot / 4.0F);
                float fade = 1.0F - Mth.clamp((shot - 4.0F) / 8.0F, 0.0F, 1.0F);
                Vec3 tip = origin.lerp(this.center, travel);
                Vec3 tail = origin.lerp(this.center, ProceduralPlayerPose.outCubic((shot - 3.0F) / 7.0F));
                Vec3 beamFace = eye.subtract(origin).normalize();
                glow.line(tail, tip, beamFace, 1.4 * fade, 9928703, 0.4F * fade);
                glow.line(tail, tip, beamFace, 0.5 * fade, 14273791, 0.8F * fade);
                glow.line(tail, tip, beamFace, 0.16 * fade, 16777215, fade);
                Vec3 bs = LeviathanBiteView.side(beamFace);
                Vec3 bu = beamFace.cross(bs).normalize();
                glow.glowDisc(tip, bs, bu, 1.6 * fade, 16777215, fade);
                glow.glowDisc(origin, bs, bu, 2.2 * fade, 14273791, 0.6F * fade);
            }
        }
    }

    private static float outBack(float t) {
        double c = 1.9;
        return (float)(1.0 + (c + 1.0) * Math.pow(t - 1.0F, 3.0) + c * Math.pow(t - 1.0F, 2.0));
    }

    private void ignition(ArcaneMesh glow, float age, Vec3 side, Vec3 up, Vec3 toward) {
        float formation = 12.0F;
        float grow = ProceduralPlayerPose.expo(age / formation);
        float fade = 1.0F - Mth.clamp((age - formation) / 8.0F, 0.0F, 1.0F);
        double flicker = 1.0 + 0.12 * Math.sin(age * 2.7);
        if (fade > 0.0F) {
            double size = (0.25 + 1.6 * grow) * flicker;
            glow.glowDisc(this.center, side, up, size * 4.2, 9928703, 0.45F * fade);
            glow.glowDisc(this.center, side, up, size * 2.1, 14273791, 0.85F * fade);
            glow.glowDisc(this.center, side, up, size, 16777215, fade);
            double flare = (3.0F + 16.0F * grow) * flicker;
            glow.line(this.center.subtract(side.scale(flare)), this.center.add(side.scale(flare)), toward, 0.16 * size + 0.04, 14273791, 0.9F * fade);
            glow.line(this.center.subtract(side.scale(flare * 0.55)), this.center.add(side.scale(flare * 0.55)), toward, 0.05, 16777215, fade);
            glow.line(this.center.subtract(up.scale(flare * 0.32)), this.center.add(up.scale(flare * 0.32)), toward, 0.05, 16777215, 0.7F * fade);
        }

        for (int wave = 0; wave < 4; wave++) {
            float local = age - wave * 5;
            if (!(local < 0.0F) && !(local > 22.0F)) {
                float t = local / 22.0F;
                glow.ring(
                    this.center,
                    side,
                    up,
                    1.0F + 22.0F * ProceduralPlayerPose.outCubic(t),
                    t * 2.0F,
                    64,
                    0.25 * (1.0F - t) + 0.03,
                    wave % 2 == 0 ? 14273791 : 9928703,
                    0.55F * (1.0F - t)
                );
            }
        }

        float seal = Mth.clamp(age / 10.0F, 0.0F, 1.0F) * (1.0F - Mth.clamp((age - 36.0F) / 14.0F, 0.0F, 1.0F));
        if (seal > 0.0F) {
            RunicSeal.draw(
                glow,
                Grimoires.get("stellar_void"),
                this.center,
                this.east,
                this.north,
                5.0F + 4.0F * ProceduralPlayerPose.outCubic(age / 30.0F),
                age * 3.0F,
                seal * 0.9F
            );
        }
    }

    private void shadow(ArcaneMesh dark, Vec3 eye, double horizon, float presence, Vec3 side, Vec3 up, Vec3 toward) {
        if (!(horizon < 0.01)) {
            double distance = eye.distanceTo(this.center);
            double behind = horizon * 5.5 + 1.0;
            dark.glowDisc(this.center.subtract(toward.scale(behind)), side, up, horizon * 2.9 * (distance + behind) / Math.max(distance, 1.0), 0, 0.55F * presence);
            Vec3 before = this.center.add(side.scale(horizon));

            for (int i = 1; i <= 40; i++) {
                Vec3 after = ArcaneMesh.radial(this.center, side, up, horizon, (Math.PI * 2) * i / 40.0);
                dark.quad(this.center, before, after, this.center, 0, presence);
                before = after;
            }
        }
    }

    private void disk(ArcaneMesh glow, float age, double horizon, float presence, Vec3 toward) {
        if (!(horizon < 0.01)) {
            float collapse = age < 216.0F ? 0.0F : (age - 216.0F) / 14.0F;
            float brightness = presence * (1.0F + 1.4F * collapse);
            int rings = 15;
            int segments = 44;

            for (int ring = 0; ring < rings; ring++) {
                double t = (double)ring / (rings - 1);
                double radius = horizon * (1.38 + 3.4 * t * t);
                double spin = age * 0.55 * Math.pow(1.38 / (1.38 + 3.4 * t * t), 1.5) * (1.0F + 3.0F * collapse);
                int color = t < 0.12 ? 16770759 : (t < 0.3 ? 16777215 : (t < 0.55 ? 14273791 : (t < 0.8 ? 9928703 : 4927424)));
                double width = horizon * (0.1 + 0.16 * t);
                Vec3 before = ArcaneMesh.radial(this.center, this.east, this.north, radius, spin);

                for (int i = 1; i <= segments; i++) {
                    double angle = spin + (Math.PI * 2) * i / segments;
                    Vec3 after = ArcaneMesh.radial(this.center, this.east, this.north, radius, angle);
                    Vec3 motion = after.subtract(before).normalize();
                    double doppler = 1.0 + 0.75 * motion.dot(toward);
                    double streak = 0.45 + 0.55 * Math.pow(0.5 + 0.5 * Math.sin(angle * 3.0 + ring * 1.7 - age * 0.2), 2.0);
                    float alpha = (float)(brightness * (0.95 - 0.55 * t) * doppler * streak);
                    glow.line(before, after, this.axis, width, color, alpha * 0.55F);
                    if (ring % 3 == 0) {
                        glow.line(before, after, this.axis, width * 0.3, 16777215, alpha * 0.6F);
                    }

                    before = after;
                }
            }
        }
    }

    private void lensing(ArcaneMesh glow, float age, double horizon, float presence, Vec3 toward, Vec3 side, Vec3 up) {
        if (!(horizon < 0.01)) {
            double pulse = 1.0 + 0.03 * Math.sin(age * 0.9);
            glow.ring(this.center, side, up, horizon * 1.05 * pulse, age * 0.02, 72, horizon * 0.07, 16777215, 0.95F * presence);
            glow.ring(this.center, side, up, horizon * 1.16 * pulse, -age * 0.015, 72, horizon * 0.22, 14273791, 0.45F * presence);
            Vec3 projected = this.axis.subtract(toward.scale(this.axis.dot(toward)));
            Vec3 arcUp = projected.lengthSqr() < 0.001 ? up : projected.normalize();
            Vec3 arcSide = toward.cross(arcUp).normalize();
            double faceOn = Math.abs(this.axis.dot(toward));
            double span = Math.PI * (0.62 + 0.38 * faceOn);

            for (int arc = 0; arc < 2; arc++) {
                double middle = arc == 0 ? Math.PI / 2 : -Math.PI / 2;
                float strength = presence * (arc == 0 ? 0.8F : 0.45F);

                for (int layer = 0; layer < 3; layer++) {
                    double base = horizon * (1.28 + 0.22 * layer);
                    double phase = age * 0.05 * (layer + 1);
                    glow.ribbon(
                        t -> {
                            double angle = middle - span / 2.0 + span * t;
                            double bulge = base * (1.0 + 0.1 * Math.sin(t * Math.PI) + 0.02 * Math.sin(t * 12.0 + phase));
                            return ArcaneMesh.radial(this.center.add(toward.scale(0.05)), arcSide, arcUp, bulge, angle);
                        },
                        28,
                        toward,
                        horizon * (0.34 - 0.08 * layer),
                        layer == 0 ? 16777215 : (layer == 1 ? 14273791 : 9928703),
                        layer == 0 ? 16770759 : 16777215,
                        strength * (1.0F - layer * 0.25F)
                    );
                }
            }
        }
    }

    private void jets(ArcaneMesh glow, float age, double horizon, Vec3 toward) {
        float rise = Mth.clamp((age - 92.0F - 6.0F) / 16.0F, 0.0F, 1.0F);
        float cut = 1.0F - Mth.clamp((age - 216.0F - 4.0F) / 4.0F, 0.0F, 1.0F);
        float surge = 1.0F + Mth.clamp((age - 216.0F) / 4.0F, 0.0F, 1.0F);
        float strength = rise * cut;
        if (!(strength <= 0.0F)) {
            double length = 30.0F * ProceduralPlayerPose.outCubic(rise) * surge;
            double flicker = 0.85 + 0.15 * Math.sin(age * 3.1);

            for (int pole = -1; pole <= 1; pole += 2) {
                Vec3 direction = this.axis.scale(pole);
                Vec3 start = this.center.add(direction.scale(horizon * 0.8));

                for (int i = 0; i < 10; i++) {
                    double a = length * i / 10.0;
                    double b = length * (i + 1) / 10.0;
                    double t = i / 10.0;
                    Vec3 from = start.add(direction.scale(a));
                    Vec3 to = start.add(direction.scale(b));
                    float fade = (float)(strength * flicker * (1.0 - t * 0.8));
                    glow.line(from, to, toward, 0.7 + 2.4 * t, 9928703, fade * 0.22F);
                    glow.line(from, to, toward, 0.3 + 1.0 * t, 14273791, fade * 0.55F);
                    glow.line(from, to, toward, 0.12 + 0.25 * t, 16777215, fade);
                }

                double phase = age * 0.55 + pole;
                glow.ribbon(
                    tx -> start.add(direction.scale(length * tx)).add(ArcaneMesh.radial(Vec3.ZERO, this.east, this.north, 0.4 + 1.6 * tx, phase + tx * 9.0)),
                    40,
                    toward,
                    0.22,
                    12577279,
                    16777215,
                    strength * 0.7F
                );
            }
        }
    }

    private void infall(ArcaneMesh glow, float age, double horizon, Vec3 toward) {
        if (!(age < 92.0F) && !(age >= 222.0F)) {
            double front = Math.max(6.0, BlackHole.front(age));
            float strength = Mth.clamp((age - 92.0F) / 10.0F, 0.0F, 1.0F) * (1.0F - Mth.clamp((age - 216.0F) / 6.0F, 0.0F, 1.0F));
            double inner = horizon * 1.4;

            for (int stream = 0; stream < 8; stream++) {
                double phase = stream * (Math.PI * 2) / 8.0 + age * 0.07;
                double height = (hash(this.seed, stream) - 0.5) * front * 1.2;
                glow.ribbon(t -> {
                    double radiusx = front + (inner - front) * Math.pow(t, 1.25);
                    double anglex = phase + 2.6 * t * t;
                    return ArcaneMesh.radial(this.center.add(this.axis.scale(height * Math.pow(1.0 - t, 2.0))), this.east, this.north, radiusx, anglex);
                }, 30, this.axis, 0.55, stream % 2 == 0 ? 9928703 : 4927424, 14273791, strength * 0.55F);
            }

            for (int i = 0; i < 70; i++) {
                double progress = (age * 0.022 + hash(this.seed, 100 + i)) % 1.0;
                double radius = front + (inner - front) * progress * progress;
                double angle = i * 2.399963 + progress * 5.0 + age * 0.05;
                double height = (hash(this.seed, 300 + i) - 0.5) * front * (1.0 - progress);
                Vec3 point = ArcaneMesh.radial(this.center.add(this.axis.scale(height)), this.east, this.north, radius, angle);
                Vec3 tail = ArcaneMesh.radial(this.center.add(this.axis.scale(height * 1.04)), this.east, this.north, radius * 1.03 + 0.3, angle - 0.08);
                glow.cross(point, tail, 0.06, i % 4 == 0 ? 12577279 : 14273791, strength * (float)Math.sin(progress * Math.PI));
            }

            Vec3 side = LeviathanBiteView.side(toward);
            Vec3 up = toward.cross(side).normalize();
            glow.ring(this.center, side, up, BlackHole.front(age), age * 0.01, 96, 0.12, 14273791, strength * 0.22F);
        }
    }

    private void collapse(ArcaneMesh glow, float age, double horizon, Vec3 side, Vec3 up) {
        float t = Mth.clamp((age - 216.0F) / 14.0F, 0.0F, 1.0F);

        for (int i = 0; i < 28; i++) {
            double angle = i * (Math.PI * 2) / 28.0 + hash(this.seed, 500 + i) * 0.4 + t * 2.0F;
            double reach = (16.0 + 8.0 * hash(this.seed, 600 + i)) * (1.0F - t);
            Vec3 outer = ArcaneMesh.radial(this.center, side, up, horizon + reach, angle);
            Vec3 inner = ArcaneMesh.radial(this.center, side, up, horizon * 1.05, angle + 0.3);
            glow.line(outer, inner, side.cross(up), 0.08 + 0.1 * t, i % 3 == 0 ? 16777215 : 14273791, 0.75F * (1.0F - t * 0.3F));
        }
    }

    private void silence(ArcaneMesh glow, float age, Vec3 side, Vec3 up) {
        float t = (age - 230.0F) / 6.0F;
        double size = 0.08 + 0.25 * t * t + 0.04 * Math.sin(age * 4.0F);
        glow.glowDisc(this.center, side, up, size * 6.0, 9928703, 0.35F);
        glow.glowDisc(this.center, side, up, size, 16777215, 1.0F);
    }

    private void bang(ArcaneMesh glow, float elapsed, Vec3 eye, Vec3 side, Vec3 up, Vec3 toward) {
        float span = 42.0F;
        float life = 1.0F - Mth.clamp(elapsed / span, 0.0F, 1.0F);
        float flash = Mth.clamp(1.0F - elapsed / 16.0F, 0.0F, 1.0F);
        double burst = ProceduralPlayerPose.expo(elapsed / 14.0F);
        if (flash > 0.0F) {
            glow.glowDisc(this.center, side, up, 4.0 + 40.0 * burst, 14273791, 0.7F * flash * flash);
            glow.glowDisc(this.center, side, up, 2.0 + 18.0 * burst, 16777215, flash);
        }

        float shell = Mth.clamp(elapsed / 24.0F, 0.0F, 1.0F);
        if (shell < 1.0F) {
            glow.sphere(this.center, 1.0F + 30.0F * ProceduralPlayerPose.outCubic(shell), elapsed * 0.03, 14273791, 16777215, (1.0F - shell) * 0.8F);
        }

        float wave = Mth.clamp(elapsed / 28.0F, 0.0F, 1.0F);
        if (wave < 1.0F) {
            double radius = 2.0F + 36.0F * ProceduralPlayerPose.outCubic(wave);
            glow.ring(this.center, new Vec3(1.0, 0.0, 0.0), new Vec3(0.0, 0.0, 1.0), radius, 0.0, 120, 1.4 * (1.0F - wave) + 0.1, 16777215, 1.0F - wave);
            glow.ring(this.center, new Vec3(1.0, 0.0, 0.0), new Vec3(0.0, 0.0, 1.0), radius * 0.93, 0.0, 120, 2.6 * (1.0F - wave), 9928703, (1.0F - wave) * 0.5F);
            glow.ring(this.center, this.east, this.north, radius * 0.8, 0.0, 120, 0.9 * (1.0F - wave) + 0.05, 14273791, (1.0F - wave) * 0.8F);
        }

        float rays = Mth.clamp(elapsed / 18.0F, 0.0F, 1.0F);

        for (int i = 0; i < 30 && rays < 1.0F; i++) {
            Vec3 direction = this.sphereDirection(i);
            double length = (14.0 + 18.0 * hash(this.seed, 700 + i)) * ProceduralPlayerPose.outCubic(rays);
            Vec3 tip = this.center.add(direction.scale(length));
            glow.line(this.center.add(direction.scale(length * 0.25)), tip, toward, 0.35 * (1.0F - rays) + 0.05, i % 3 == 0 ? 12577279 : 16777215, 1.0F - rays);
        }

        for (int i = 0; i < 90; i++) {
            Vec3 direction = this.sphereDirection(900 + i);
            double radius = 3.0 + 16.0 * hash(this.seed, 1000 + i) + elapsed * 0.04;
            Vec3 point = this.center.add(direction.scale(radius * ProceduralPlayerPose.outCubic(Mth.clamp(elapsed / 12.0F, 0.0F, 1.0F))));
            Vec3 view = eye.subtract(point);
            if (!(view.lengthSqr() < 0.01)) {
                Vec3 face = view.normalize();
                Vec3 starSide = LeviathanBiteView.side(face);
                Vec3 starUp = face.cross(starSide).normalize();
                float twinkle = (float)(0.55 + 0.45 * Math.sin(elapsed * (0.4 + hash(this.seed, 1100 + i)) + i));
                double size = 0.08 + 0.12 * hash(this.seed, 1200 + i);
                int color = i % 5 == 0 ? 12577279 : (i % 3 == 0 ? 9928703 : 14273791);
                glow.glowDisc(point, starSide, starUp, size * 4.0, color, 0.35F * twinkle * life);
                glow.line(point.subtract(starSide.scale(size * 3.0)), point.add(starSide.scale(size * 3.0)), face, size * 0.35, 16777215, twinkle * life);
                glow.line(point.subtract(starUp.scale(size * 3.0)), point.add(starUp.scale(size * 3.0)), face, size * 0.35, 16777215, twinkle * life);
            }
        }

        glow.glowDisc(this.center, side, up, 9.0 + elapsed * 0.1, 1970007, 0.3F * life);
        glow.glowDisc(this.center, side, up, 5.0, 9928703, 0.25F * life);
    }

    private void debris(PoseStack stack, MultiBufferSource buffers, Vec3 eye, float age, double horizon) {
        if (!(age < 92.0F) && this.positions.length != 0) {
            int hi = upper(this.starts, age);
            int lo = upper(this.ends, age);
            if (lo < hi) {
                BlockRenderDispatcher renderer = Minecraft.getInstance().getBlockRenderer();
                double sink = Math.max(0.4, horizon * 0.55);

                for (int i = lo; i < hi; i++) {
                    if (!(this.hashes[i] > this.keep)) {
                        float s = (age - this.starts[i]) / (this.ends[i] - this.starts[i]);
                        Vec3 at = this.fall(i, s, sink, age);
                        if (!(at.distanceToSqr(eye) > 12100.0)) {
                            double u = progress(s);
                            double scale = 1.0 - Math.pow(u, 4.0);
                            if (!(scale < 0.03)) {
                                Vec3 direction = this.fall(i, Math.min(1.0F, s + 0.02F), sink, age).subtract(at);
                                float settle = ProceduralPlayerPose.outCubic(s / 0.16F);
                                double stretch = 1.0 + 3.2 * u * u;
                                float cross = (float)(scale / Math.sqrt(stretch));
                                Quaternionf orientation = new Quaternionf();
                                if (direction.lengthSqr() > 1.0E-8) {
                                    Quaternionf align = new Quaternionf()
                                        .rotationTo(new Vector3f(0.0F, 0.0F, 1.0F), new Vector3f((float)direction.x, (float)direction.y, (float)direction.z).normalize());
                                    orientation.slerp(align, settle);
                                }

                                float roll = settle * (this.hashes[i] * 40.0F + s * 9.0F);
                                int light = LightTexture.pack(Mth.clamp((int)(4.0 + 11.0 * u), 0, 15), this.skyLight);
                                stack.pushPose();
                                stack.translate(at.x, at.y, at.z);
                                stack.mulPose(orientation);
                                stack.mulPose(Axis.ZP.rotation(roll));
                                stack.scale(Mth.lerp(settle, 1.0F, cross), Mth.lerp(settle, 1.0F, cross), (float)Mth.lerp((double)settle, 1.0, scale * stretch));
                                stack.translate(-0.5, -0.5, -0.5);
                                renderer.renderSingleBlock(this.states[i], stack, buffers, light, OverlayTexture.NO_OVERLAY);
                                stack.popPose();
                            }
                        }
                    }
                }
            }
        }
    }

    private static double progress(float s) {
        return Math.pow(Mth.clamp((s - 0.06) / 0.94, 0.0, 1.0), 1.7);
    }

    private Vec3 fall(int index, float s, double sink, float age) {
        Vec3 rest = Vec3.atCenterOf(this.positions[index]);
        Vec3 offset = rest.subtract(this.center);
        double height = offset.dot(this.axis);
        Vec3 planar = offset.subtract(this.axis.scale(height));
        double radius0 = planar.length();
        double angle0 = Math.atan2(planar.dot(this.north), planar.dot(this.east));
        double u = progress(s);
        double radius = radius0 + (sink - radius0) * u;
        double angle = angle0 + 3.4 * Math.log((radius0 + 1.0) / (Math.max(radius, 0.0) + 1.0)) + 0.6 * u;
        double h = height * Math.pow(1.0 - u, 2.2);
        float tear = Mth.clamp(s / 0.12F, 0.0F, 1.0F);
        double lift = 0.45 * Math.sin(tear * Math.PI / 2.0) * (1.0 - u);
        double jitter = 0.06 * (1.0F - tear) * tear * 4.0 * Math.sin(age * 9.0F + index);
        return this.center
            .add(this.axis.scale(h + lift))
            .add(ArcaneMesh.radial(Vec3.ZERO, this.east, this.north, radius, angle))
            .add(jitter, jitter * 0.5, -jitter);
    }

    Vec3 shake(Vec3 position, float tick) {
        float age = this.age(tick);
        if (!(age < 0.0F) && !(age >= 278.0F)) {
            double proximity = Math.max(0.0, 1.0 - position.distanceTo(this.center) / 70.0);
            if (proximity <= 0.0) {
                return Vec3.ZERO;
            } else {
                double power;
                if (age < 68.0F) {
                    power = 0.0;
                } else if (age < 92.0F) {
                    power = 0.25 * (age - 68.0F) / 24.0;
                } else if (age < 216.0F) {
                    power = 0.35 + 0.7 * (age - 92.0F) / 124.0;
                } else if (age < 230.0F) {
                    power = 1.5;
                } else if (age < 236.0F) {
                    power = 0.0;
                } else {
                    power = 6.5 * Math.exp(-(age - 236.0F) * 0.12);
                }

                power *= proximity;
                return new Vec3(Math.sin(age * 1.9) * power * 0.7 + Math.sin(age * 5.3) * power * 0.15, Math.cos(age * 2.3) * power, 0.0);
            }
        } else {
            return Vec3.ZERO;
        }
    }

    void screen(GuiGraphics graphics, Vec3 viewer, float tick) {
        float age = this.age(tick);
        if (!(age < 0.0F) && !(age >= 278.0F)) {
            double intensity = Minecraft.getInstance().options.screenEffectScale().get();
            double proximity = Math.max(0.0, 1.0 - Math.max(0.0, viewer.distanceTo(this.center) - 12.0) / 70.0) * intensity;
            if (!(proximity <= 0.01)) {
                int width = graphics.guiWidth();
                int height = graphics.guiHeight();
                double darkness;
                if (age < 56.0F) {
                    darkness = 0.1 * age / 56.0;
                } else if (age < 92.0F) {
                    darkness = 0.1 + 0.08 * (age - 56.0F) / 36.0;
                } else if (age < 216.0F) {
                    darkness = 0.2 + 0.12 * (age - 92.0F) / 124.0;
                } else if (age < 230.0F) {
                    darkness = 0.45;
                } else if (age < 236.0F) {
                    darkness = 0.62;
                } else {
                    darkness = 0.3 * Math.max(0.0F, 1.0F - (age - 236.0F) / 10.0F);
                }

                int veil = (int)(255.0 * darkness * proximity);
                if (veil > 0) {
                    graphics.fill(0, 0, width, height, veil / 2 << 24);
                    int edge = Math.min(255, veil * 2) << 24;
                    graphics.fillGradient(0, 0, width, height / 3, edge, 0);
                    graphics.fillGradient(0, height - height / 3, width, height, 0, edge);
                }

                float elapsed = age - 236.0F;
                if (elapsed >= 0.0F && elapsed < 30.0F) {
                    int flash = (int)(235.0 * proximity * Math.pow(Math.max(0.0F, 1.0F - elapsed / 16.0F), 2.0));
                    if (flash > 0) {
                        graphics.fill(0, 0, width, height, flash << 24 | 15920895);
                    }

                    float expansion = ProceduralPlayerPose.expo(elapsed / 12.0F);
                    int alpha = (int)(170.0 * proximity * (1.0F - ProceduralPlayerPose.cubic((elapsed - 14.0F) / 16.0F)));
                    if (alpha > 0) {
                        int color = alpha << 24 | 14143740;
                        float cx = width * 0.5F;
                        float cy = height * 0.48F;
                        float reach = Math.max(width, height) * expansion;

                        for (int shard = 0; shard < 13; shard++) {
                            double angle = shard * (Math.PI * 2) / 13.0 + Math.sin(shard * 1.9) * 0.22;
                            float length = reach * (0.3F + 0.22F * Mth.sin(shard * 2.46F + 2.0F));
                            float mx = cx + (float)Math.cos(angle) * length * 0.4F;
                            float my = cy + (float)Math.sin(angle) * length * 0.4F;
                            crack(graphics, cx, cy, mx, my, color);
                            crack(graphics, mx, my, mx + (float)Math.cos(angle + 0.2) * length, my + (float)Math.sin(angle + 0.2) * length, color);
                            crack(graphics, mx, my, mx + (float)Math.cos(angle - 0.53) * length * 0.42F, my + (float)Math.sin(angle - 0.53) * length * 0.42F, color);
                        }
                    }
                }
            }
        }
    }

    private static void crack(GuiGraphics graphics, float x, float y, float endX, float endY, int color) {
        float dx = endX - x;
        float dy = endY - y;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().mulPose(Axis.ZP.rotation((float)Math.atan2(dy, dx)));
        graphics.fill(0, 0, (int)Math.hypot(dx, dy), 1, color);
        graphics.pose().popPose();
    }

    private static int upper(float[] values, float value) {
        int index = Arrays.binarySearch(values, Math.nextUp(value));
        if (index < 0) {
            index = -index - 1;
        }

        while (index < values.length && values[index] <= value) {
            index++;
        }

        while (index > 0 && values[index - 1] > value) {
            index--;
        }

        return index;
    }

    private Vec3 sphereDirection(int index) {
        double z = hash(this.seed, index * 2) * 2.0 - 1.0;
        double angle = hash(this.seed, index * 2 + 1) * (Math.PI * 2);
        double r = Math.sqrt(1.0 - z * z);
        return new Vec3(r * Math.cos(angle), z, r * Math.sin(angle));
    }

    private static double hash(long seed, int salt) {
        long h = seed * -7046029254386353131L + salt * -4417276706812531889L;
        h ^= h >>> 31;
        h *= -4658895280553007687L;
        h ^= h >>> 29;
        return (h >>> 11) * 1.110223E-16F;
    }

    private final class Hum extends AbstractTickableSoundInstance {
        private final boolean wind;

        Hum(SoundEvent sound, boolean wind) {
            super(sound, SoundSource.PLAYERS, RandomSource.create());
            this.wind = wind;
            this.x = BlackHoleView.this.center.x;
            this.y = BlackHoleView.this.center.y;
            this.z = BlackHoleView.this.center.z;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.01F;
            this.pitch = 0.5F;
            this.attenuation = Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            float age = BlackHoleView.this.currentAge;
            if (!BlackHoleView.this.closed && !(age >= 230.0F)) {
                LocalPlayer player = Minecraft.getInstance().player;
                double proximity = player == null ? 0.0 : Math.max(0.0, 1.0 - player.position().distanceTo(BlackHoleView.this.center) / 96.0);
                float build = Mth.clamp((age - 68.0F) / 148.0F, 0.0F, 1.0F);
                float surge = Mth.clamp((age - 216.0F) / 14.0F, 0.0F, 1.0F);
                double duck = BlackHoleView.this.scored() ? 0.35 : 1.0;
                proximity *= duck;
                if (this.wind) {
                    this.volume = (float)(proximity * (age < 92.0F ? 0.0 : 0.25 + 0.5 * build + 0.4 * surge));
                    this.pitch = 0.5F + 0.25F * build + 0.5F * surge;
                } else {
                    this.volume = (float)(proximity * Mth.clamp((age - 56.0F) / 10.0F, 0.0F, 1.0F) * (0.6 + 0.4 * build));
                    this.pitch = 0.5F + 0.2F * build + 0.7F * surge;
                }
            } else {
                this.stop();
            }
        }
    }
}
