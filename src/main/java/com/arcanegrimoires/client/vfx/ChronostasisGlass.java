package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.Chronostasis;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;

final class ChronostasisGlass {
    private static final int ROWS = 5;
    private static final int COLUMNS = 7;
    private static final Layout LAYOUT = layout();

    private record Point(float x, float y) {
        Point towards(Point end, float part) {
            return new Point(Mth.lerp(part, x, end.x), Mth.lerp(part, y, end.y));
        }
    }

    private record Seam(Point a, Point b) {
        static Seam of(Point a, Point b) {
            return a.x < b.x || a.x == b.x && a.y < b.y ? new Seam(a, b) : new Seam(b, a);
        }

        boolean boundary() {
            return a.x == b.x && (a.x == 0 || a.x == 1) || a.y == b.y && (a.y == 0 || a.y == 1);
        }
    }

    private record Panel(List<Point> points, Point center, float gravity, float spinX, float spinY, float spinZ) {}
    private record Layout(List<Panel> panels, List<Seam> seams, List<Point> starts) {}

    private ChronostasisGlass() {}

    private static Layout layout() {
        var random = new Random(9153);
        var corners = new Point[ROWS + 1][COLUMNS + 1];
        var bevels = new Point[ROWS][COLUMNS + 1];
        for (int row = 0; row <= ROWS; row++) {
            for (int column = 0; column <= COLUMNS; column++) {
                float x = column + (column == 0 || column == COLUMNS ? 0 : (random.nextFloat() - .5F) * .69F);
                float y = row + (row == 0 || row == ROWS ? 0 : (random.nextFloat() - .5F) * .68F);
                corners[row][column] = new Point(x / COLUMNS, y / ROWS);
            }
        }
        for (int row = 0; row < ROWS; row++) {
            for (int column = 1; column < COLUMNS; column++) {
                if (random.nextFloat() < .22F) { continue; }
                Point midpoint = corners[row][column].towards(corners[row + 1][column], .34F + random.nextFloat() * .32F);
                bevels[row][column] = new Point(midpoint.x + (random.nextFloat() - .5F) * .35F / COLUMNS, midpoint.y);
            }
        }

        var panels = new ArrayList<Panel>();
        var seams = new LinkedHashSet<Seam>();
        for (int row = 0; row < ROWS; row++) {
            for (int column = 0; column < COLUMNS; column++) {
                var points = new ArrayList<Point>(6);
                points.add(corners[row][column]);
                points.add(corners[row][column + 1]);
                Point right = bevels[row][column + 1];
                if (right != null) { points.add(right); }
                points.add(corners[row + 1][column + 1]);
                points.add(corners[row + 1][column]);
                Point left = bevels[row][column];
                if (left != null) { points.add(left); }
                float x = 0, y = 0;
                for (int edge = 0; edge < points.size(); edge++) {
                    Point a = points.get(edge), b = points.get((edge + 1) % points.size());
                    x += a.x;
                    y += a.y;
                    var seam = Seam.of(a, b);
                    if (!seam.boundary()) { seams.add(seam); }
                }
                panels.add(new Panel(List.copyOf(points), new Point(x / points.size(), y / points.size()),
                        .72F + random.nextFloat() * .71F, spin(random), spin(random), spin(random)));
            }
        }
        return new Layout(List.copyOf(panels), List.copyOf(seams), List.of(corners[1][1], corners[3][5], corners[4][2]));
    }

    private static float spin(Random random) {
        return (.29F + random.nextFloat() * 1.35F) * (random.nextBoolean() ? 1 : -1);
    }

    static void render(GuiGraphics graphics, float age) {
        graphics.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var mesh = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        Matrix4f matrix = graphics.pose().last().pose();
        float width = graphics.guiWidth(), height = graphics.guiHeight();
        if (age < Chronostasis.DURATION) {
            float progress = (age - Chronostasis.CRACK_AT) / (Chronostasis.DURATION - Chronostasis.CRACK_AT);
            cracks(mesh, matrix, width, height, progress);
        } else {
            shatter(mesh, matrix, width, height, age - Chronostasis.DURATION);
        }
        var finished = mesh.build();
        if (finished != null) { BufferUploader.drawWithShader(finished); }
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static float arrival(Point p) {
        float soonest = 1;
        for (int focus = 0; focus < LAYOUT.starts.size(); focus++) {
            Point start = LAYOUT.starts.get(focus);
            float x = p.x - start.x, y = p.y - start.y;
            float distance = (float) Math.sqrt(x * x * .82 + y * y * 1.16 + x * y * .22);
            soonest = Math.min(soonest, distance * 1.12F + focus * .105F);
        }
        return soonest;
    }

    private static void cracks(BufferBuilder mesh, Matrix4f matrix, float width, float height, float progress) {
        int index = 0;
        for (var seam : LAYOUT.seams) {
            float from = arrival(seam.a), to = arrival(seam.b);
            boolean forward = from <= to;
            float delay = (index++ % 5) * .009F;
            float reveal = Mth.clamp((progress - Math.min(from, to) - delay) / (.07F + Math.abs(from - to)), 0, 1);
            if (reveal <= 0) { continue; }
            Point root = forward ? seam.a : seam.b, end = forward ? seam.b : seam.a;
            Point head = root.towards(end, reveal);
            float weight = .53F + (index % 7) * .114F;
            Point a = pixel(root, width, height), b = pixel(head, width, height);
            edge(mesh, matrix, a, b, weight, .77F);
        }
    }

    private static Point pixel(Point point, float width, float height) {
        return new Point(point.x * width, point.y * height);
    }

    private static void shatter(BufferBuilder mesh, Matrix4f matrix, float width, float height, float elapsed) {
        float t = Mth.clamp((elapsed - 1) / (Chronostasis.SHARD_TICKS - 1), 0, 1);
        float impulse = ProceduralPlayerPose.outCubic(t * 3.7F);
        float span = Math.max(width, height);
        for (var panel : LAYOUT.panels) {
            Point center = panel.center;
            float x = center.x - .5F, y = center.y - .5F;
            float distance = (float) Math.sqrt(x * x + y * y);
            float priority = 1 - Mth.clamp(distance * 3.1F, 0, 1);
            float retreat = impulse * (.14F + .49F * priority);
            float direction = x < 0 ? -1 : 1;
            float shiftX = (x * .58F + direction * priority * .13F) * retreat * width;
            float shiftY = y * retreat * height + t * t * height * panel.gravity;
            var rotation = new Quaternionf().rotationXYZ(panel.spinX * t, panel.spinY * t, panel.spinZ * t);
            float alpha = (1 - t) * (1 - t) * (1 - priority * t * .82F);
            Point pivot = new Point(center.x * width + shiftX, center.y * height + shiftY);
            var transformed = new ArrayList<Point>(panel.points.size());
            for (var point : panel.points) {
                var vertex = new Vector3f((point.x - center.x) * width, (point.y - center.y) * height, 0);
                rotation.transform(vertex);
                float scale = span / (span + vertex.z * .72F);
                transformed.add(new Point(pivot.x + vertex.x * scale, pivot.y + vertex.y * scale));
            }
            for (int i = 0; i < transformed.size(); i++) {
                Point a = transformed.get(i), b = transformed.get((i + 1) % transformed.size());
                vertex(mesh, matrix, pivot, 0xA4A3A0, .11F * alpha);
                vertex(mesh, matrix, a, 0xD9D7CF, .21F * alpha);
                vertex(mesh, matrix, b, 0xBAC4CF, .17F * alpha);
                edge(mesh, matrix, a, b, .78F, alpha * (.55F + .25F * Math.abs(panel.spinY) / 1.64F));
            }
        }
    }

    private static void edge(BufferBuilder mesh, Matrix4f matrix, Point a, Point b, float width, float alpha) {
        float dx = b.x - a.x, dy = b.y - a.y;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < .01F) { return; }
        float nx = -dy / length, ny = dx / length;
        strip(mesh, matrix, a, b, nx, ny, -.40F * width, 1.27F * width, 0x202735, alpha * .66F);
        strip(mesh, matrix, a, b, nx, ny, -.86F * width, .17F * width, 0xFAF9EF, alpha);
        strip(mesh, matrix, a, b, nx, ny, .15F * width, .66F * width, 0xABBCCF, alpha * .82F);
    }

    private static void strip(BufferBuilder mesh, Matrix4f matrix, Point a, Point b, float nx, float ny,
                              float left, float right, int color, float alpha) {
        Point a0 = new Point(a.x + nx * left, a.y + ny * left), a1 = new Point(a.x + nx * right, a.y + ny * right);
        Point b0 = new Point(b.x + nx * left * .64F, b.y + ny * left * .64F);
        Point b1 = new Point(b.x + nx * right * .64F, b.y + ny * right * .64F);
        vertex(mesh, matrix, a0, color, alpha);
        vertex(mesh, matrix, a1, color, alpha);
        vertex(mesh, matrix, b0, color, alpha * .78F);
        vertex(mesh, matrix, b0, color, alpha * .78F);
        vertex(mesh, matrix, a1, color, alpha);
        vertex(mesh, matrix, b1, color, alpha * .78F);
    }

    private static void vertex(BufferBuilder mesh, Matrix4f matrix, Point p, int rgb, float alpha) {
        mesh.addVertex(matrix, p.x, p.y, 0).setColor((int) (Mth.clamp(alpha, 0, 1) * 255) << 24 | rgb);
    }
}
