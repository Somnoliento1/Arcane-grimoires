package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.book.Grimoires;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/**
 * The golden ring around every grimoire, with one gem for each of the twelve, in the order of the catalog and
 * clockwise from the top. Only the gem of the grimoire it surrounds is ever awake; the others stay grey.
 */
final class GemRing {
    static final int SIZE = Grimoires.ALL.size();
    private static final int[] COLORS = {
            0xFF7A26, // Llama Ceniza
            0x86F7C4, // Vendaval Cortante
            0xE8A25C, // Roca Primordial
            0x18BFEF, // Mareas Abisales
            0xFF2C4C, // Relámpago Carmesí
            0x55DE34, // Bosque Espinado
            0x9CE4FF, // Invierno Eterno
            0xF4F7FF, // Acero Fantasmal
            0xA340F0, // Eclipse Sombrío
            0x6F6BFF, // Vacío Estelar
            0xFFE33A, // Reloj Eterno
            0xF57CF0  // Gravedad Soberana
    };
    private static final int GREY = 0x83838C, GOLD = 0xEFB24C;
    private static final int DASHES = 4;
    /** Radius around the closed and the open book, in blocks. */
    private static final float CLOSED = 12.3F / 16, OPEN = 15.6F / 16;
    /** The plain white swatch of the texture of the book, which takes any color. */
    private static final float WHITE_U = 112 / 128F, WHITE_V = 24 / 128F;

    private GemRing() {}

    static int index(AbstractGrimoire book) { return Math.max(0, Grimoires.ALL.indexOf(book)); }
    static int color(AbstractGrimoire book) { return COLORS[index(book)]; }

    static int mix(int from, int to, float t) {
        t = Mth.clamp(t, 0, 1);
        int r = Math.round(Mth.lerp(t, from >> 16 & 255, to >> 16 & 255));
        int g = Math.round(Mth.lerp(t, from >> 8 & 255, to >> 8 & 255));
        int b = Math.round(Mth.lerp(t, from & 255, to & 255));
        return r << 16 | g << 8 | b;
    }

    private static int shade(int color, float by) {
        return by > 1 ? mix(color, 0xFFFFFF, by - 1) : mix(0, color, by);
    }

    /** How awake a gem is: its own light, or the glint of the search passing over it. */
    static float light(int gem, int own, ArcaneBookArt.Lights lights) {
        int step = Math.floorMod(gem - own, SIZE);
        float light = step == 0 ? lights.own() : 0;
        if (lights.search() >= 0) {
            float since = lights.search() - step;
            if (since >= 0) light = Math.max(light, 1 - since / 2.2F);
        }
        return Mth.clamp(light, 0, 1);
    }

    /** Expects the middle of the book at the origin, in the space of the model: up is -Y and the front cover looks to +X. */
    static void draw(PoseStack stack, MultiBufferSource buffers, AbstractGrimoire book, ArcaneBookArt.Lights lights,
                     float opening, float age, float alpha, int light) {
        if (alpha < .01F) return;
        stack.pushPose();
        // The ring follows the front cover, so it frames the closed cover and also the open pages.
        stack.translate(0, 0, Mth.lerp(opening, .6F, -1.4F) / 16);
        stack.mulPose(com.mojang.math.Axis.YP.rotation(Mth.HALF_PI * opening));
        stack.mulPose(com.mojang.math.Axis.XP.rotation(lights.turn()));
        var pose = stack.last();
        float radius = Mth.lerp(opening, CLOSED, OPEN);
        int own = index(book), hue = COLORS[own];
        var solid = buffers.getBuffer(RenderType.entityTranslucent(ArcaneBookArt.TEXTURE));
        int opacity = Math.round(255 * Mth.clamp(alpha, 0, 1)) << 24;

        int links = SIZE * (DASHES + 1);
        for (int link = 0; link < links; link++) {
            if (link % (DASHES + 1) == 0) continue; // a gem sits here
            float at = link / (float) (DASHES + 1);
            // While a technique is cast, light runs along the gold from the gem that feeds it.
            float away = Math.abs(Mth.positiveModulo(at - own + SIZE / 2F, SIZE) - SIZE / 2F);
            float run = lights.energy() * Math.max(0, Mth.sin(away * 1.9F - age * .55F)) * (1 - away / 9);
            dash(pose, solid, at / SIZE * Mth.TWO_PI, radius, opacity | mix(GOLD, hue, run), run > .3F ? LightTexture.FULL_BRIGHT : light);
        }
        for (int gem = 0; gem < SIZE; gem++) {
            float awake = light(gem, own, lights);
            float size = gemSize(gem, own, awake, lights, age);
            gem(pose, solid, gem, radius, size, opacity, mix(GREY, COLORS[gem], awake * 1.6F), awake > .05F ? LightTexture.FULL_BRIGHT : light);
        }
        var halo = buffers.getBuffer(RenderType.eyes(ArcaneBookArt.HALO));
        for (int gem = 0; gem < SIZE; gem++) {
            float awake = light(gem, own, lights);
            if (awake < .02F) continue;
            float size = gemSize(gem, own, awake, lights, age);
            float breath = gem == own ? .82F + .18F * Mth.sin(age * .11F) : 1;
            float angle = gem / (float) SIZE * Mth.TWO_PI;
            float y = -Mth.cos(angle) * radius, z = Mth.sin(angle) * radius;
            float glow = alpha * awake * breath * (.62F + .2F * lights.energy());
            for (int side = -1; side <= 1; side += 2) {
                halo(pose, halo, y, z, 4.4F / 16 * size, side * .09F, COLORS[gem], glow);
                halo(pose, halo, y, z, 1.9F / 16 * size, side * .095F, shade(COLORS[gem], 1.35F), glow * .8F);
            }
        }
        stack.popPose();
    }

    private static float gemSize(int gem, int own, float awake, ArcaneBookArt.Lights lights, float age) {
        float size = (gem % 3 == 0 ? 1.28F : 1) * (1 + .22F * awake);
        if (gem == own) size *= 1 + lights.own() * (.16F + lights.energy() * (.14F + .06F * Mth.sin(age * .7F)));
        return size;
    }

    /** Added over the picture, so its strength darkens the color instead of its opacity. */
    static void halo(PoseStack.Pose pose, VertexConsumer out, float y, float z, float half, float x, int hue, float strength) {
        int color = 0xFF000000 | shade(hue, Mth.clamp(strength, 0, 1));
        // This render type hides the back of a face, so the winding decides from which side it is seen.
        float turn = x > 0 ? half : -half, side = Math.signum(x);
        vertex(pose, out, x, y - half, z - turn, 0, 0, side, 0, 0, color, LightTexture.FULL_BRIGHT);
        vertex(pose, out, x, y + half, z - turn, 0, 1, side, 0, 0, color, LightTexture.FULL_BRIGHT);
        vertex(pose, out, x, y + half, z + turn, 1, 1, side, 0, 0, color, LightTexture.FULL_BRIGHT);
        vertex(pose, out, x, y - half, z + turn, 1, 0, side, 0, 0, color, LightTexture.FULL_BRIGHT);
    }

    /** One golden link, a small bar that follows the circle. */
    private static void dash(PoseStack.Pose pose, VertexConsumer out, float angle, float radius, int color, int light) {
        float s = Mth.sin(angle), c = Mth.cos(angle);
        float along = .5F / 16, across = .24F / 16, depth = .24F / 16;
        // out: away from the center, tan: along the circle, both as (y, z)
        float[][] corners = new float[8][];
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? -depth : depth, r = radius + ((i & 2) == 0 ? -across : across), t = (i & 4) == 0 ? -along : along;
            corners[i] = new float[]{x, -c * r + s * t, s * r + c * t};
        }
        quad(pose, out, corners, 1, 3, 7, 5, 1, 0, 0, color, light);
        quad(pose, out, corners, 0, 4, 6, 2, -1, 0, 0, color, light);
        quad(pose, out, corners, 2, 6, 7, 3, 0, -c, s, color, light);
        quad(pose, out, corners, 0, 1, 5, 4, 0, c, -s, color, light);
        quad(pose, out, corners, 4, 5, 7, 6, 0, s, c, color, light);
        quad(pose, out, corners, 0, 2, 3, 1, 0, -s, -c, color, light);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer out, float[][] p, int a, int b, int c, int d,
                             float nx, float ny, float nz, int color, int light) {
        int[] order = {a, b, c, d};
        for (int i = 0; i < 4; i++) {
            float[] v = p[order[i]];
            vertex(pose, out, v[0], v[1], v[2], WHITE_U, WHITE_V, nx, ny, nz, color, light);
        }
    }

    /** A cut stone of eight faces, longer towards the center of the ring. Each face keeps its own shade. */
    private static void gem(PoseStack.Pose pose, VertexConsumer out, int index, float radius, float size, int opacity, int color, int light) {
        float angle = index / (float) SIZE * Mth.TWO_PI, s = Mth.sin(angle), c = Mth.cos(angle);
        float tall = 1.55F / 16 * size, wide = 1.12F / 16 * size, thick = .72F / 16 * size;
        float cy = -c * radius, cz = s * radius;
        float[][] rim = {{0, cy - c * tall, cz + s * tall}, {0, cy + s * wide, cz + c * wide},
                {0, cy + c * tall, cz - s * tall}, {0, cy - s * wide, cz - c * wide}};
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 4; i++) {
                float[] a = rim[i], b = rim[(i + 1) % 4];
                float my = (a[1] + b[1]) / 2 - cy, mz = (a[2] + b[2]) / 2 - cz, length = Mth.sqrt(my * my + mz * mz);
                float ny = my / length * .5F, nz = mz / length * .5F, nx = side * .866F;
                // Lit from above and from the spine, as a drawn gem is.
                float shade = .95F + .34F * (-my * .8F - mz * .6F) / length;
                int tint = opacity | shade(color, shade);
                vertex(pose, out, side * thick, cy, cz, WHITE_U, WHITE_V, nx, ny, nz, opacity | shade(color, shade + .12F), light);
                vertex(pose, out, a[0], a[1], a[2], WHITE_U, WHITE_V, nx, ny, nz, tint, light);
                vertex(pose, out, b[0], b[1], b[2], WHITE_U, WHITE_V, nx, ny, nz, tint, light);
                vertex(pose, out, b[0], b[1], b[2], WHITE_U, WHITE_V, nx, ny, nz, tint, light);
            }
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, float u, float v,
                               float nx, float ny, float nz, int color, int light) {
        out.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
