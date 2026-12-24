package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.Grimoires;
import com.arcanegrimoires.net.ArcaneVisuals;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

final class AtomicView implements CinemaScript {
    private static final int WHITE = 16777215;
    private static final int LAVENDER = 14273791;
    private static final int VIOLET = 9928703;
    private static final int INDIGO = 4927424;
    private static final int DEEP = 1970007;
    private static final int STAR = 12577279;
    private static final int BLACK = 0;
    private static final double TURN = Math.PI * 2;
    private static final ResourceLocation THEME = ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "colapso_tema");
    private final Vec3 target;
    private final Vec3 core;
    private final int caster;
    private final long seed;
    private final List<AtomicView.Chunk> debris = new ArrayList<>();
    private int synchronizedAge;
    private int received;
    private SoundInstance theme;
    private float lastAge = -1.0F;

    AtomicView(ArcaneVisuals.AtomicState packet, int tick, ClientLevel world) {
        this.target = packet.target();
        this.core = this.target.add(0.0, 1.5, 0.0);
        this.caster = packet.player();
        this.seed = packet.sequence() * 37L + packet.player();
        this.sync(packet.age(), tick);
        BlockPos center = BlockPos.containing(this.target);

        for (int i = 0; i < 70; i++) {
            double angle = hash(this.seed, i) * (Math.PI * 2);
            double radius = Math.sqrt(hash(this.seed, 100 + i)) * 7.0;
            int x = center.getX() + (int)Math.round(Math.cos(angle) * radius);
            int z = center.getZ() + (int)Math.round(Math.sin(angle) * radius);

            for (int y = center.getY() + 3; y >= center.getY() - 4; y--) {
                BlockPos pos = new BlockPos(x, y, z);
                if (!world.hasChunkAt(pos)) {
                    break;
                }

                BlockState state = world.getBlockState(pos);
                if (!state.isAir() && state.getRenderShape() == RenderShape.MODEL && state.getFluidState().isEmpty()) {
                    Vec3 start = Vec3.atCenterOf(pos).add(0.0, 0.5, 0.0);
                    Vec3 outward = start.subtract(this.target).multiply(1.0, 0.0, 1.0);
                    outward = outward.lengthSqr() < 0.001 ? new Vec3(Math.cos(angle), 0.0, Math.sin(angle)) : outward.normalize();
                    double speed = 0.35 + 0.45 * hash(this.seed, 200 + i);
                    Vec3 velocity = outward.scale(speed).add(0.0, 0.45 + 0.5 * hash(this.seed, 300 + i), 0.0);
                    Vec3 axis = new Vec3(hash(this.seed, 400 + i) - 0.5, hash(this.seed, 500 + i) - 0.5, hash(this.seed, 600 + i) - 0.5).normalize();
                    this.debris
                        .add(
                            new AtomicView.Chunk(
                                state, start, velocity, axis, (float)(8.0 + 20.0 * hash(this.seed, 700 + i)), (float)(0.35 + 0.55 * hash(this.seed, 800 + i))
                            )
                        );
                    break;
                }
            }
        }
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
        return this.age(tick) >= 176.0F;
    }

    void update(int tick) {
        float age = this.age(tick);
        int cue = 108;
        if (this.lastAge < cue && age >= cue && age < cue + 3) {
            this.blastSound();
        }

        this.lastAge = age;
    }

    private void blastSound() {
        SoundManager manager = Minecraft.getInstance().getSoundManager();
        if (this.theme == null || !manager.isActive(this.theme)) {
            SoundEvent event = SpellCinema.custom("colapso_bang");
            if (event == null) {
                event = SoundEvents.GENERIC_EXPLODE.value();
            }

            manager.play(new SimpleSoundInstance(event, SoundSource.PLAYERS, 8.0F, 1.0F, RandomSource.create(), this.target.x, this.target.y, this.target.z));
        }
    }

    void close() {
        SpellCinema.stop(this.theme);
    }

    @Override
    public int caster() {
        return this.caster;
    }

    @Override
    public int cameraReturn() {
        return 140;
    }

    @Override
    public int cameraEnd() {
        return 156;
    }

    static float lift(float age) {
        float up = ProceduralPlayerPose.inOutSine((age - 26.0F) / 16.0F);
        float down = ProceduralPlayerPose.inOutSine((age - 114.0F - 6.0F) / 22.0F);
        return (1.35F + 0.08F * Mth.sin(age * 0.2F)) * up * (1.0F - down);
    }

    float[] sword(float age) {
        float appear = Mth.clamp((age - 16.0F + 2.0F) / 4.0F, 0.0F, 1.0F);
        float vanish = Mth.clamp((age - 114.0F - 30.0F) / 12.0F, 0.0F, 1.0F);
        float scale = appear * (1.0F - vanish);
        if (scale <= 0.0F) {
            return null;
        } else {
            float charge = 0.3F + 0.7F * Mth.clamp((age - 26.0F) / 36.0F, 0.0F, 1.0F);
            if (age >= 74.0F && age < 114.0F) {
                charge = 1.1F + 0.25F * Mth.sin(age * 1.3F);
            }

            if (age >= 114.0F) {
                charge = Math.max(0.3F, 1.2F - (age - 114.0F) / 20.0F);
            }

            if (age < 22.0F) {
                charge = Math.max(charge, 1.4F - (age - 16.0F) / 6.0F);
            }

            return new float[]{scale, charge};
        }
    }

    @Override
    public void cues(LocalPlayer player, float from, float to) {
        if (this.theme == null && BlackHoleCinema.crossed(from, to, 0.0F)) {
            this.theme = SpellCinema.theme(THEME.getPath());
        }

        if (this.theme == null) {
            if (BlackHoleCinema.crossed(from, to, 0.0F)) {
                player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.0F, 0.55F);
            }

            if (BlackHoleCinema.crossed(from, to, 61.0F)) {
                player.playNotifySound(SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.5F, 1.8F);
            }

            if (BlackHoleCinema.crossed(from, to, 100.0F)) {
                player.playNotifySound(SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.3F, 0.5F);
            }
        }
    }

    @Override
    public ChronostasisCamera.Shot frame(LocalPlayer player, BlockGetter world, float partial, float age) {
        Vec3 feet = player.getPosition(partial);
        Vec3 forward = this.forward(feet);
        Vec3 right = right(player, forward);
        Vec3 anchor = feet.add(0.0, 1.5, 0.0);
        float lift = lift(age);
        if (age < 26.0F) {
            float p = ProceduralPlayerPose.inOutSine(age / 26.0F);
            Vec3 location = feet.add(0.0, 1.55, 0.0).add(right.scale(2.3 + 0.4 * p)).add(forward.scale(2.1 - 0.3 * p));
            return SpellCinema.look(world, player, anchor, location, rift(feet, forward, right).lerp(feet.add(0.0, 1.5, 0.0), 0.35 * p), 46.0F + 6.0F * p, 1);
        } else if (age < 62.0F) {
            float p = ProceduralPlayerPose.inOutSine((age - 26.0F) / 36.0F);
            double angle = 0.45 - 0.9 * p;
            Vec3 radial = forward.scale(Math.cos(angle)).add(right.scale(Math.sin(angle)));
            Vec3 location = feet.add(radial.scale(4.6 + 0.9 * p)).add(0.0, 0.45 + 0.5 * p, 0.0);
            return SpellCinema.look(world, player, anchor, location, feet.add(0.0, 1.9 + lift + 0.5 * p, 0.0), 56.0F + 6.0F * p, 2);
        } else if (age < 84.0F) {
            float p = ProceduralPlayerPose.inOutSine((age - 62.0F) / 22.0F);
            Vec3 location = feet.add(right.scale(6.6 - 0.6 * p)).add(forward.scale(1.2 + 0.8 * p)).add(0.0, 1.6 + lift * 0.5, 0.0);
            return SpellCinema.look(world, player, anchor, location, feet.add(0.0, 1.6 + lift, 0.0).add(forward.scale(2.4 + 0.6 * p)), 64.0, 3);
        } else if (age < 114.0F) {
            float p = ProceduralPlayerPose.inOutSine((age - 84.0F) / 30.0F);
            Vec3 location = feet.subtract(forward.scale(3.3 - 0.5 * p)).add(right.scale(1.1)).add(0.0, 2.4 + lift, 0.0);
            return SpellCinema.look(world, player, anchor, location, this.core, 58.0F - 8.0F * p, 4);
        } else {
            float p = ProceduralPlayerPose.inOutSine((age - 114.0F) / 26.0F);
            Vec3 location = this.target.subtract(forward.scale(10.0F + 4.0F * p)).add(right.scale(22.0F + 4.0F * p)).add(0.0, 10.0F + 3.0F * p, 0.0);
            return SpellCinema.look(world, player, this.target.add(0.0, 2.0, 0.0), location, this.target.add(0.0, 4.0F + 2.0F * p, 0.0), 72.0F + 6.0F * p, 5);
        }
    }

    private Vec3 forward(Vec3 feet) {
        Vec3 forward = this.target.subtract(feet).multiply(1.0, 0.0, 1.0);
        return forward.lengthSqr() < 0.001 ? new Vec3(0.0, 0.0, 1.0) : forward.normalize();
    }

    private static Vec3 right(Entity caster, Vec3 forward) {
        Vec3 right = new Vec3(-forward.z, 0.0, forward.x);
        boolean leftHanded = caster instanceof Player player && player.getMainArm() == HumanoidArm.LEFT;
        return leftHanded ? right.scale(-1.0) : right;
    }

    private static Vec3 rift(Vec3 feet, Vec3 forward, Vec3 right) {
        return feet.add(0.0, 1.35, 0.0).add(forward.scale(0.55)).add(right.scale(0.8));
    }

    void render(PoseStack stack, MultiBufferSource blocks, ArcaneMesh glow, ArcaneMesh dark, Vec3 eye, Entity owner, int tick, float partial) {
        float age = this.age(tick + partial);
        if (!(age < 0.0F) && !(age >= 176.0F) && !(this.target.distanceToSqr(eye) > 12544.0)) {
            if (owner != null && !owner.isInvisible() && age < 106.0F) {
                Vec3 feet = owner.getPosition(partial);
                Vec3 forward = this.forward(feet);
                Vec3 right = right(owner, forward);
                Vec3 body = feet.add(0.0, 1.1 + lift(age), 0.0);
                if (age < 30.0F) {
                    this.rift(glow, dark, eye, rift(feet, forward, right), body, age);
                }

                if (age >= 26.0F && age < 72.0F) {
                    this.infinity(glow, eye, body, forward, right, age);
                }

                if (age >= 62.0F && age < 70.0F) {
                    this.slash(glow, body, forward, right, age);
                }

                if (age >= 64.0F) {
                    this.ring(glow, body.add(0.0, 0.6, 0.0).add(forward.scale(3.4)), forward, right, age);
                }

                if (age >= 74.0F && age < 100.0F) {
                    this.tether(glow, eye, body.add(0.0, 0.5, 0.0).add(forward.scale(1.4)), age);
                }
            }

            if (age >= 84.0F && age < 114.0F) {
                this.sphere(glow, dark, eye, age);
            }

            if (age >= 114.0F) {
                this.blast(stack, blocks, glow, eye, age - 114.0F);
            }
        }
    }

    private void rift(ArcaneMesh glow, ArcaneMesh dark, Vec3 eye, Vec3 at, Vec3 body, float age) {
        float open = ProceduralPlayerPose.outCubic(age / 6.0F) * (1.0F - ProceduralPlayerPose.inOutSine((age - 20.0F) / 7.0F));
        if (!(open <= 0.0F)) {
            Vec3 toward = eye.subtract(at).normalize();
            Vec3 side = LeviathanBiteView.side(toward);
            Vec3 up = toward.cross(side).normalize();
            double radius = 0.62 * open;
            Vec3 back = at.subtract(toward.scale(0.05));
            Vec3 before = back.add(side.scale(radius));

            for (int i = 1; i <= 28; i++) {
                Vec3 after = ArcaneMesh.radial(back, side, up, radius, (Math.PI * 2) * i / 28.0);
                dark.quad(back, before, after, back, 0, open);
                before = after;
            }

            glow.ring(at, side, up, radius * 1.06, age * 0.3, 40, 0.05, 16777215, open);
            glow.ring(at, side, up, radius * 1.3, -age * 0.2, 40, 0.16, 9928703, open * 0.55F);
            glow.glowDisc(at, side, up, radius * 2.6, 9928703, open * 0.3F);

            for (int arm = 0; arm < 5; arm++) {
                double phase = arm * (Math.PI * 2) / 5.0 + age * 0.35;
                glow.ribbon(t -> ArcaneMesh.radial(at, side, up, radius * (2.4 - 1.35 * t), phase + t * 3.2), 16, toward, 0.07, 14273791, 16777215, open * 0.8F);
            }

            float draw = Mth.clamp((age - 9.0F) / 7.0F, 0.0F, 1.0F);
            if (draw > 0.0F && age < 18.0F) {
                Vec3 direction = body.add(0.0, 0.3, 0.0).subtract(at).normalize();
                Vec3 tip = at.add(direction.scale(1.25 * draw));
                glow.line(at, tip, toward, 0.32, 9928703, 0.5F);
                glow.line(at, tip, toward, 0.1, 16777215, 1.0F);
                glow.glowDisc(tip, side, up, 0.35, 14273791, 0.8F);
            }
        }
    }

    private void infinity(ArcaneMesh glow, Vec3 eye, Vec3 body, Vec3 forward, Vec3 right, float age) {
        float fade = Mth.clamp((age - 26.0F) / 8.0F, 0.0F, 1.0F) * (1.0F - Mth.clamp((age - 62.0F) / 10.0F, 0.0F, 1.0F));
        if (!(fade <= 0.0F)) {
            Vec3 up = new Vec3(0.0, 1.0, 0.0);

            for (int loop = 0; loop < 3; loop++) {
                double yaw = loop * (Math.PI * 2) / 3.0 + age * 0.02;
                Vec3 axisA = forward.scale(Math.cos(yaw)).add(right.scale(Math.sin(yaw)));
                Vec3 axisB = loop == 2 ? forward.cross(up).normalize() : up;
                double size = 1.9 + 0.4 * loop;
                double head = age * (0.16 + 0.03 * loop) + loop * 2.1;
                Vec3 normal = axisA.cross(axisB).normalize();
                glow.ribbon(t -> lemniscate(body, axisA, axisB, size, t * (Math.PI * 2)), 48, normal, 0.05, 9928703, 14273791, fade * 0.3F);
                glow.ribbon(t -> lemniscate(body, axisA, axisB, size, head - 1.5 + t * 1.5), 18, normal, 0.16, 14273791, 16777215, fade);
                Vec3 spark = lemniscate(body, axisA, axisB, size, head);
                Vec3 face = eye.subtract(spark).normalize();
                Vec3 side = LeviathanBiteView.side(face);
                Vec3 top = face.cross(side).normalize();
                glow.glowDisc(spark, side, top, 0.45, 16777215, fade * 0.8F);
            }

            for (int i = 0; i < 18; i++) {
                double progress = (age * 0.07 + hash(this.seed, 900 + i)) % 1.0;
                double angle = hash(this.seed, 950 + i) * (Math.PI * 2);
                Vec3 base = body.add(Math.cos(angle) * (1.4 + hash(this.seed, 990 + i)), -1.6 + progress * 4.5, Math.sin(angle) * (1.4 + hash(this.seed, 990 + i)));
                glow.cross(base, base.add(0.0, 0.9, 0.0), 0.035, i % 3 == 0 ? 12577279 : 14273791, fade * (float)Math.sin(progress * Math.PI));
            }
        }
    }

    private static Vec3 lemniscate(Vec3 center, Vec3 a, Vec3 b, double size, double u) {
        return center.add(a.scale(size * Math.sin(u))).add(b.scale(size * 0.55 * Math.sin(u) * Math.cos(u)));
    }

    private void slash(ArcaneMesh glow, Vec3 body, Vec3 forward, Vec3 right, float age) {
        float t = (age - 62.0F) / 8.0F;
        float fade = 1.0F - t;
        float sweep = ProceduralPlayerPose.outCubic(Math.min(1.0F, t * 2.2F));
        Vec3 up = new Vec3(0.0, 1.0, 0.0);
        glow.ribbon(s -> {
            double angle = (Math.PI / 2) - s * Math.PI * 0.85 * sweep;
            return body.add(0.0, 0.5, 0.0).add(up.scale(Math.sin(angle) * 2.3)).add(forward.scale(Math.cos(angle) * 2.3)).add(right.scale(0.35));
        }, 24, right, 0.55 * fade, 9928703, 16777215, fade);
    }

    private void ring(ArcaneMesh glow, Vec3 at, Vec3 forward, Vec3 right, float age) {
        float open = outBack(Mth.clamp((age - 62.0F - 2.0F) / 8.0F, 0.0F, 1.0F));
        float fade = 1.0F - Mth.clamp((age - 96.0F) / 10.0F, 0.0F, 1.0F);
        if (!(open <= 0.0F) && !(fade <= 0.0F)) {
            Vec3 up = new Vec3(0.0, 1.0, 0.0);
            double radius = 2.7 * open;
            glow.ring(at, right, up, radius, age * 0.01, 96, 0.09, 16777215, fade);
            glow.ring(at, right, up, radius * 1.05, -age * 0.01, 96, 0.34, 14273791, fade * 0.4F);
            glow.ring(at, right, up, radius * 0.9, 0.0, 96, 0.03, 12577279, fade * 0.7F);
            RunicSeal.draw(glow, Grimoires.get("stellar_void"), at, right, up, radius * 0.82, age * 2.0F, fade * 0.45F);
            float flash = 1.0F - Mth.clamp((age - 62.0F - 2.0F) / 8.0F, 0.0F, 1.0F);
            if (flash > 0.0F) {
                glow.glowDisc(at, right, up, radius * 1.3, 16777215, flash * 0.45F);
            }
        }
    }

    private void tether(ArcaneMesh glow, Vec3 eye, Vec3 from, float age) {
        float strength = Mth.clamp((age - 74.0F) / 6.0F, 0.0F, 1.0F) * (1.0F - Mth.clamp((age - 96.0F) / 4.0F, 0.0F, 1.0F));
        if (!(strength <= 0.0F)) {
            Vec3 face = eye.subtract(from).normalize();
            glow.line(from, this.core, face, 0.14 + 0.05 * Math.sin(age * 2.0F), 9928703, strength * 0.45F);
            glow.line(from, this.core, face, 0.04, 16777215, strength * 0.8F);
        }
    }

    private void sphere(ArcaneMesh glow, ArcaneMesh dark, Vec3 eye, float age) {
        Vec3 toward = eye.subtract(this.core).normalize();
        Vec3 side = LeviathanBiteView.side(toward);
        Vec3 up = toward.cross(side).normalize();
        double radius;
        if (age < 96.0F) {
            radius = 4.5 * ProceduralPlayerPose.outCubic((age - 84.0F) / 12.0F);
        } else {
            float t = Mth.clamp((age - 96.0F) / 7.0F, 0.0F, 1.0F);
            radius = 4.5 * (1.0F - t * t * t);
        }

        if (radius > 0.02) {
            glow.glowDisc(this.core, side, up, radius * 1.9, 9928703, 0.45F);
            glow.glowDisc(this.core, side, up, radius * 1.1, 14273791, 0.55F);
            glow.glowDisc(this.core, side, up, radius * 0.45, 16777215, 0.9F);
            glow.sphere(this.core, radius, age * 0.08, 14273791, 16777215, 0.75F);
            glow.ring(this.core, side, up, radius, age * 0.05, 64, 0.08, 16777215, 0.9F);
            int frame = (int)age / 2;

            for (int i = 0; i < 9; i++) {
                Vec3 a = this.core.add(this.direction(frame * 31 + i * 2).scale(radius));
                Vec3 b = this.core.add(this.direction(frame * 31 + i * 2 + 1).scale(radius));
                Vec3 middle = a.add(b).scale(0.5).add(this.direction(frame * 17 + i).scale(radius * 0.3));
                glow.line(a, middle, toward, 0.06, 12577279, 0.85F);
                glow.line(middle, b, toward, 0.06, 12577279, 0.85F);
            }
        }

        if (age >= 96.0F) {
            float t = Mth.clamp((age - 96.0F) / 10.0F, 0.0F, 1.0F);

            for (int i = 0; i < 24; i++) {
                double angle = i * (Math.PI * 2) / 24.0 + hash(this.seed, 1300 + i);
                double reach = (6.0 + 6.0 * hash(this.seed, 1400 + i)) * (1.0F - t) + radius;
                glow.line(
                    ArcaneMesh.radial(this.core, side, up, reach, angle),
                    ArcaneMesh.radial(this.core, side, up, radius * 1.05, angle + 0.2),
                    toward,
                    0.07,
                    i % 2 == 0 ? 16777215 : 14273791,
                    0.7F * (1.0F - t * 0.4F)
                );
            }

            double point = 0.12 + 0.06 * Math.sin(age * 5.0F);
            glow.glowDisc(this.core, side, up, point * 8.0, 9928703, 0.4F);
            glow.glowDisc(this.core, side, up, point, 16777215, 1.0F);
        }

        float fall = Mth.clamp((age - 100.0F) / 6.0F, 0.0F, 1.0F);
        if (fall > 0.0F) {
            Vec3 sky = this.core.add(0.0, 45.0, 0.0);
            Vec3 end = sky.lerp(this.core, ProceduralPlayerPose.outCubic(fall));
            glow.line(sky, end, toward, 0.06, 16777215, 1.0F);
            glow.line(sky, end, toward, 0.22, 14273791, 0.35F);
        }
    }

    private void blast(PoseStack stack, MultiBufferSource blocks, ArcaneMesh glow, Vec3 eye, float elapsed) {
        float span = 62.0F;
        float life = 1.0F - Mth.clamp(elapsed / span, 0.0F, 1.0F);
        Vec3 toward = eye.subtract(this.core).normalize();
        Vec3 side = LeviathanBiteView.side(toward);
        Vec3 up = toward.cross(side).normalize();
        Vec3 x = new Vec3(1.0, 0.0, 0.0);
        Vec3 z = new Vec3(0.0, 0.0, 1.0);
        double dome = 15.75 * ProceduralPlayerPose.expo(elapsed / 16.0F);
        float domeFade = 1.0F - Mth.clamp((elapsed - 10.0F) / 26.0F, 0.0F, 1.0F);
        float flash = Mth.clamp(1.0F - elapsed / 12.0F, 0.0F, 1.0F);
        if (flash > 0.0F) {
            glow.glowDisc(this.core, side, up, 6.0 + dome * 1.6, 16777215, flash);
            glow.glowDisc(this.core, side, up, 3.0 + dome * 0.7, 16777215, flash);
        }

        if (domeFade > 0.0F) {
            for (int band = 0; band < 9; band++) {
                double latitude = band / 9.0 * Math.PI / 2.0;
                Vec3 level = this.target.add(0.0, Math.sin(latitude) * dome, 0.0);
                glow.ring(
                    level,
                    x,
                    z,
                    Math.cos(latitude) * dome,
                    elapsed * 0.02 + band,
                    72,
                    0.5 + 0.4 * (band % 2),
                    band < 3 ? 16777215 : 14273791,
                    domeFade * (0.75F - band * 0.05F)
                );
            }

            glow.glowDisc(this.target.add(0.0, dome * 0.35, 0.0), side, up, dome * 1.1, 14273791, domeFade * 0.45F);
        }

        float wave = Mth.clamp(elapsed / 30.0F, 0.0F, 1.0F);
        if (wave < 1.0F) {
            double radius = 2.0 + 22.5 * ProceduralPlayerPose.outCubic(wave);
            double height = 4.5 * (1.0F - wave) + 0.3;
            Vec3 before = ArcaneMesh.radial(this.target, x, z, radius, 0.0);

            for (int i = 1; i <= 72; i++) {
                Vec3 after = ArcaneMesh.radial(this.target, x, z, radius, (Math.PI * 2) * i / 72.0);
                glow.gradient(before, after, after.add(0.0, height, 0.0), before.add(0.0, height, 0.0), 16777215, 0.85F * (1.0F - wave), 14273791, 0.0F);
                before = after;
            }

            glow.ring(this.target.add(0.0, 0.1, 0.0), x, z, radius, 0.0, 96, 1.2 * (1.0F - wave) + 0.1, 16777215, 1.0F - wave);
        }

        float column = 1.0F - Mth.clamp(elapsed / 22.0F, 0.0F, 1.0F);
        if (column > 0.0F) {
            Vec3 face = new Vec3(toward.x, 0.0, toward.z);
            face = face.lengthSqr() < 1.0E-4 ? z : face.normalize();
            glow.line(this.target, this.target.add(0.0, 45.0F * ProceduralPlayerPose.outCubic(elapsed / 6.0F), 0.0), face, 4.5 * column, 14273791, column * 0.5F);
            glow.line(this.target, this.target.add(0.0, 45.0F * ProceduralPlayerPose.outCubic(elapsed / 6.0F), 0.0), face, 1.5 * column, 16777215, column);
        }

        BlockRenderDispatcher renderer = Minecraft.getInstance().getBlockRenderer();
        float flight = Math.min(elapsed, 36.0F);
        float shrink = 1.0F - Mth.clamp((elapsed - 26.0F) / 10.0F, 0.0F, 1.0F);
        if (shrink > 0.0F) {
            for (AtomicView.Chunk chunk : this.debris) {
                Vec3 at = chunk.start.add(chunk.velocity.scale(flight)).add(0.0, -0.022 * flight * flight, 0.0);
                stack.pushPose();
                stack.translate(at.x, at.y, at.z);
                stack.mulPose(Axis.of(chunk.spinAxis.toVector3f()).rotationDegrees(chunk.spin * flight));
                float size = chunk.size * shrink;
                stack.scale(size, size, size);
                stack.translate(-0.5, -0.5, -0.5);
                renderer.renderSingleBlock(chunk.state, stack, blocks, LightTexture.pack(12, 15), OverlayTexture.NO_OVERLAY);
                stack.popPose();
            }
        }

        for (int i = 0; i < 60; i++) {
            Vec3 direction = this.direction(2000 + i);
            if (direction.y < -0.2) {
                direction = new Vec3(direction.x, -direction.y, direction.z);
            }

            double radius = (4.0 + 12.0 * hash(this.seed, 2100 + i)) * ProceduralPlayerPose.outCubic(Mth.clamp(elapsed / 14.0F, 0.0F, 1.0F)) + elapsed * 0.03;
            Vec3 point = this.target.add(direction.scale(radius));
            float twinkle = (float)(0.55 + 0.45 * Math.sin(elapsed * (0.5 + hash(this.seed, 2200 + i)) + i));
            glow.cross(point, point.add(direction.scale(0.4)), 0.05, i % 4 == 0 ? 12577279 : 14273791, twinkle * life);
        }

        glow.glowDisc(this.core, side, up, 10.0, 1970007, 0.25F * life);
    }

    Vec3 shake(Vec3 position, float tick) {
        float age = this.age(tick);
        if (!(age < 106.0F) && !(age >= 176.0F)) {
            double proximity = Math.max(0.0, 1.0 - position.distanceTo(this.target) / 60.0);
            double power = age < 114.0F ? 0.9 : 6.5 * Math.exp(-(age - 114.0F) * 0.13);
            power *= proximity;
            return new Vec3(Math.sin(age * 2.1) * power * 0.75 + Math.sin(age * 6.1) * power * 0.2, Math.cos(age * 2.6) * power, 0.0);
        } else {
            return Vec3.ZERO;
        }
    }

    void screen(GuiGraphics graphics, Vec3 viewer, float tick) {
        float age = this.age(tick);
        if (!(age < 96.0F) && !(age >= 130.0F)) {
            double intensity = Minecraft.getInstance().options.screenEffectScale().get();
            double proximity = Math.max(0.0, 1.0 - Math.max(0.0, viewer.distanceTo(this.target) - 8.0) / 70.0);
            if (!(proximity <= 0.01)) {
                int width = graphics.guiWidth();
                int height = graphics.guiHeight();
                if (age < 106.0F) {
                    float t = (age - 96.0F) / 10.0F;
                    graphics.fill(0, 0, width, height, (int)(150.0F * t * proximity) << 24);
                } else if (!(age < 114.0F)) {
                    float fade = 1.0F - (age - 114.0F) / 16.0F;
                    graphics.fill(0, 0, width, height, (int)(255.0F * fade * fade * Math.min(1.0, proximity * 1.3)) << 24 | 16777215);
                } else if (intensity < 0.35) {
                    graphics.fill(0, 0, width, height, (int)(200.0 * proximity) << 24 | 16777215);
                } else {
                    int frame = (int)((age - 106.0F) * 1.5F);
                    boolean white = frame % 2 == 0;
                    int alpha = (int)(255.0 * Math.min(1.0, proximity * 1.3) * Math.min(1.0, intensity * 1.2));
                    graphics.fill(0, 0, width, height, alpha << 24 | (white ? 16052479 : 459791));
                    int shard = alpha << 24 | (white ? 459791 : 16052479);

                    for (int i = 0; i < 22; i++) {
                        float cx = (float)hash(this.seed, frame * 97 + i) * width;
                        float cy = (float)hash(this.seed, frame * 97 + i + 50) * height;
                        float length = (float)(0.15 + 0.45 * hash(this.seed, frame * 97 + i + 100)) * Math.max(width, height);
                        float thick = (float)(4.0 + 26.0 * hash(this.seed, frame * 97 + i + 150));
                        float angle = (float)(-0.6 + 0.25 * hash(this.seed, frame * 97 + i + 200));
                        graphics.pose().pushPose();
                        graphics.pose().translate(cx, cy, 0.0F);
                        graphics.pose().mulPose(Axis.ZP.rotation(angle));
                        graphics.fill((int)(-length / 2.0F), (int)(-thick / 2.0F), (int)(length / 2.0F), (int)(thick / 2.0F), shard);
                        graphics.pose().popPose();
                    }
                }
            }
        }
    }

    private static float outBack(float t) {
        double c = 1.9;
        return (float)(1.0 + (c + 1.0) * Math.pow(t - 1.0F, 3.0) + c * Math.pow(t - 1.0F, 2.0));
    }

    private Vec3 direction(int index) {
        double y = hash(this.seed, index * 2) * 2.0 - 1.0;
        double angle = hash(this.seed, index * 2 + 1) * (Math.PI * 2);
        double r = Math.sqrt(1.0 - y * y);
        return new Vec3(r * Math.cos(angle), y, r * Math.sin(angle));
    }

    private static double hash(long seed, int salt) {
        long h = seed * -7046029254386353131L + salt * -4417276706812531889L;
        h ^= h >>> 31;
        h *= -4658895280553007687L;
        h ^= h >>> 29;
        return (h >>> 11) * 1.110223E-16F;
    }

    private record Chunk(BlockState state, Vec3 start, Vec3 velocity, Vec3 spinAxis, float spin, float size) {
    }
}
