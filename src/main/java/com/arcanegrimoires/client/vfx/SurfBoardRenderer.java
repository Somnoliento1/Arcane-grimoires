package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.magic.SurfBoardEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;

public final class SurfBoardRenderer extends EntityRenderer<SurfBoardEntity> {
    private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/effect/abyss_current.png");
    private static final Look WAKE = WATER.tint(DEEP, SHALLOW).tile(4, 1).flow(.10, 0).dense(.46, .92).lit(.8);

    public SurfBoardRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius = .35F; }

    @Override public ResourceLocation getTextureLocation(SurfBoardEntity board) { return TEXTURE; }

    /** The board is drawn later, over the water that carries it. */
    @Override
    public void render(SurfBoardEntity board, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        ArcaneScene.show(board);
        super.render(board, yaw, partial, stack, buffers, light);
    }

    static void draw(AbyssWater water, SurfBoardEntity board, float partial) {
        float angle = Mth.rotLerp(partial, board.yRotO, board.getYRot());
        float age = board.tickCount + partial;
        Vec3 at = board.getPosition(partial);
        water.lightAt(at.add(0, .5, 0));
        if (board.emergence() > 0) {
            // It comes out of a pool that opens in the ground, standing on its tail, and lies down on the water.
            double t = Mth.clamp((12 - board.emergence() + partial) / 12, 0, 1), rise = out(t * 1.3), lie = ease((t - .45) / .55);
            var floor = at.add(0, .04, 0);
            double pool = out(t * 3) * (1 - .5 * ease((t - .7) / .3));
            water.seal(floor, EAST, SOUTH, 1.35 * pool, age * .09, 1 - ease((t - .75) / .25));
            water.ripple(floor, UP, 1.05 * pool, .5, 1 - .6 * t);
            water.crown(floor, UP, .95, 1.1, t * 12, 13, board.getId(), .9);
            Vec3 heading = Vec3.directionFromRotation((float) (-82 * (1 - lie)), (float) (angle - 300 * (1 - rise)));
            SurfModels.board(water, at.add(0, -.75 + .86 * rise + .75 * Math.sin(Math.PI * t) * (1 - lie), 0), heading, 0, 0, SurfModels.BOARD_LENGTH, Math.min(1, t * 5));
            return;
        }
        double bob = .025 * Math.sin(age * .12), bank = board.bank(partial);
        var heading = Vec3.directionFromRotation(0, angle);
        SurfModels.board(water, at.add(0, .15 + bob, 0), heading, bank, -board.pitch(partial), SurfModels.BOARD_LENGTH, 1);
        double fast = ease(board.speed(partial) * 3.2);
        water.ripple(at.add(0, .05, 0), UP, .75 + .06 * Math.sin(age * .15), .32, .5 * (1 - fast));
        if (fast > .02) { wake(water, Frame.of(at, heading, UP, 1), fast, bank, age, board.getId()); }
    }

    /** The board opens the water: a sheet at each side, higher on the outside of a turn, and the foam that stays behind. */
    private static void wake(AbyssWater water, Frame f, double fast, double bank, double age, int seed) {
        for (int side = -1; side < 2; side += 2) {
            int turn = side;
            double high = fast * (.30 + 1.5 * Math.max(0, -turn * bank));
            Patch sheet = (u, v) -> {
                double z = .62 - 3.3 * u * (.4 + .6 * fast), rise = Math.sin(Math.PI * Math.pow(u, .55)) * (1 + .18 * Math.sin(u * 23 - age * .9 + turn));
                double x = .10 + .34 * Math.sqrt(u) + .95 * u * u + v * (.12 + .42 * rise);
                return f.point(turn * x + bend(bank, z), .02 + high * rise * Math.sin(v * 1.9), z);
            };
            water.sheet(18, 5, sheet, WAKE, (u, v) -> fast * ease(u * 9) * ease((1 - u) * 2.2) * (1 - .35 * v));
            water.lace(26, (u, v) -> sheet.at(u, 1 - .55 * v), 6, .16, (u, v) -> fast * ease(u * 7) * (1 - u * u));
            water.lace(26, (u, v) -> sheet.at(u, 1 + .40 * v), 6, .16, (u, v) -> fast * .8 * ease(u * 7) * (1 - u * u));
            // Two bands of foam that open behind it.
            for (int half = -1; half < 2; half += 2) {
                int edge = half;
                water.lace(26, (u, v) -> {
                    double z = -.95 - 5.2 * u * fast, middle = .10 + .42 * u + .05 * Math.sin(u * 19 - age * .5);
                    return f.point(turn * (middle + edge * v * (.10 + .30 * u)) + bend(bank, z), .045, z);
                }, 7, .14, (u, v) -> fast * ease(u * 8) * (1 - u) * .95);
            }
        }
        for (int i = 0; i < 26; i++) {
            double t = Mth.frac(age * (.06 + .03 * noise(i)) + noise(i + 60)), out = i % 2 == 0 ? 1 : -1, z = .4 - 2.6 * t - .8 * noise(i + 9);
            Vec3 p = f.point(out * (.28 + .9 * t * (.4 + noise(i + 3))) + bend(bank, z), .10 + fast * (1.5 * t - 1.9 * t * t) * (.4 + noise(i + 5)), z);
            water.sprite(p, .035 + .05 * noise(i + seed), i % 4 == 0 ? BUBBLE : DROP, i % 3 == 0 ? SHALLOW : FOAM, fast * (1 - t) * 1.3);
        }
    }

    /** The trail stays on the curve that the board has drawn. */
    private static double bend(double bank, double z) { return z < 0 ? bank * .42 * z * z : 0; }
}
