package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.AdvancedSpells;
import net.minecraft.world.phys.Vec3;

final class AgingHourglass {
    private static final int[] ROWS = {13, 13, 11, 11, 9, 7, 5, 3, 5, 7, 9, 11, 11, 13, 13};
    private static final double PIXEL = .052;
    private static final int OUTLINE = 0x3D220F, BRASS = 0xA26321, GOLD = 0xFFC65B, PALE = 0xFFE0A1;
    private static final int GLASS = 0x563518, SAND = 0xE99D30;

    private final ArcaneMesh mesh;
    private final Vec3 origin, right, down;

    private AgingHourglass(ArcaneMesh mesh, Vec3 origin, Vec3 right, Vec3 up, double angle) {
        this.mesh = mesh;
        this.origin = origin;
        this.right = right.scale(Math.cos(angle)).add(up.scale(Math.sin(angle)));
        down = right.scale(Math.sin(angle)).subtract(up.scale(Math.cos(angle)));
    }

    static void render(ArcaneMesh mesh, Vec3 head, Vec3 right, Vec3 up, float ticksLeft) {
        float age = AdvancedSpells.AGE_RAY_TICKS - ticksLeft;
        float cycle = (age % 55) / 55;
        float sand = Math.min(1, cycle / .84F);
        double angle = Math.PI * (Math.floor(age / 55) + ProceduralPlayerPose.inOutSine((cycle - .84F) / .16F));
        var hourglass = new AgingHourglass(mesh, head.add(0, .54 + .048 * Math.sin(age * .18), 0), right, up, angle);
        hourglass.paint(sand, age);
    }

    private void paint(float sand, float age) {
        int draining = 2 + (int) (sand * 6);
        int filling = 13 - (int) (sand * 6);
        int falling = sand < 1 ? 8 + (int) (age / 2) % 4 : -1;
        for (int row = 0; row < ROWS.length; row++) {
            int width = ROWS[row];
            int edge = (13 - width) / 2;
            int runStart = 0;
            int color = OUTLINE;
            for (int col = 1; col < width; col++) {
                int next = pixelColor(row, col, width, draining, filling, falling);
                if (next != color) {
                    rect(edge + runStart, row, col - runStart, color);
                    runStart = col;
                    color = next;
                }
            }
            rect(edge + runStart, row, width - runStart, color);
        }
    }

    private static int pixelColor(int row, int col, int width, int draining, int filling, int falling) {
        if (row == 0 || row == 14 || col == width - 1) { return OUTLINE; }
        if (row == 1 || row == 13) { return col >= 2 && col <= 5 ? PALE : GOLD; }
        if (col == width / 2 && row == 7 && falling >= 0) { return PALE; }
        if (col == 1 || col == width - 2) { return BRASS; }
        boolean filled = row < 7 ? row >= draining : row >= filling;
        if (filled) { return col == 2 || col == width - 3 ? SAND : GOLD; }
        if (row == falling && col == width / 2) { return GOLD; }
        return col == 2 ? 0x956B36 : GLASS;
    }

    private void rect(double x, double y, double width, int color) {
        mesh.quad(pixel(x, y), pixel(x + width, y), pixel(x + width, y + 1), pixel(x, y + 1), color, 1);
    }

    private Vec3 pixel(double x, double y) {
        return origin.add(right.scale((x - 6.5) * PIXEL)).add(down.scale((y - 7.5) * PIXEL));
    }
}
