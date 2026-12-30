package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.client.vfx.AbyssWater.Frame;
import com.arcanegrimoires.magic.SurfBoardEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.arcanegrimoires.client.vfx.AbyssWater.*;
import static com.arcanegrimoires.client.vfx.TideBlocks.*;
import static com.arcanegrimoires.client.vfx.TideBlocks.WATER;
import static com.arcanegrimoires.client.vfx.TideBlocks.FOAM;

public final class SurfBoardRenderer extends EntityRenderer<SurfBoardEntity> {
    private static final ResourceLocation TEXTURE = ArcaneGrimoires.id("textures/entity/tabla.png");

    public SurfBoardRenderer(EntityRendererProvider.Context context) { super(context); shadowRadius = .35F; }

    @Override public ResourceLocation getTextureLocation(SurfBoardEntity board) { return TEXTURE; }

    /** The board is drawn later, over the water that carries it. */
    @Override
    public void render(SurfBoardEntity board, float yaw, float partial, PoseStack stack, MultiBufferSource buffers, int light) {
        ArcaneScene.show(board);
        super.render(board, yaw, partial, stack, buffers, light);
    }

    static void draw(TideBlocks water, SurfBoardEntity board, float partial) {
        float angle = Mth.rotLerp(partial, board.yRotO, board.getYRot());
        float age = board.tickCount + partial;
        Vec3 at = board.getPosition(partial);
        water.lightAt(at.add(0, .5, 0));
        if (board.emergence() > 0) {
            // It jumps out of a puddle, standing on its tail, and drops flat on the water.
            double t = Mth.clamp((12 - board.emergence() + partial) / 12, 0, 1), rise = out(t * 1.5), lie = in((t - .5) / .4);
            var floor = at.add(0, .02, 0);
            double pool = out(t * 3) * (1 - .5 * ease((t - .7) / .3));
            water.seal(floor.add(0, .02, 0), EAST, SOUTH, 1.3 * pool, age * .09, t < .85 ? 1 : 0);
            water.ring(floor, EAST, SOUTH, 1.1 * pool, .5, .25, .8, FOAM, board.getId());
            water.crown(floor, .9, 1.3, t * 12, 13, .25, board.getId());
            Vec3 heading = Vec3.directionFromRotation((float) (-80 * (1 - lie)), angle);
            SurfModels.board(water, at.add(0, -.75 + .86 * rise + .6 * Math.sin(Math.PI * Math.min(1, t * 1.1)) * (1 - lie), 0), heading, 0, 0, 1);
            return;
        }
        double bob = .0625 * Math.round(.6 * Math.sin(age * .12)), bank = board.bank(partial);
        var heading = Vec3.directionFromRotation(0, angle);
        SurfModels.board(water, at.add(0, .15 + bob, 0), heading, bank, -board.pitch(partial), 1);
        double fast = ease(board.speed(partial) * 3.2);
        if (fast < .5) { water.ring(at.add(0, .03, 0), EAST, SOUTH, .9 + .15 * (beat(age, 4) % 3), .3, .25, .55 * (1 - fast), FOAM, board.getId()); }
        if (fast > .02) { wake(water, Frame.of(at, heading, UP, 1), fast, bank, age, board.getId()); }
    }

    /** The board opens the water: steps of it at each side, higher on the outside of a turn, and the foam that stays behind. */
    private static void wake(TideBlocks water, Frame f, double fast, double bank, double age, int seed) {
        for (int side = -1; side < 2; side += 2) {
            double high = fast * (.45 + 1.7 * Math.max(0, -side * bank));
            for (int i = 0; i < 8; i++) {
                // The blocks go back along the board and grow, then they fall behind it.
                double t = Mth.frac(age * .16 + i / 8.0), z = .75 - 2.6 * t, x = side * (.36 + .85 * t * t) + bend(bank, z);
                double tall = snap(high * Math.sin(Math.PI * Math.pow(t, .6)), 1 / 16.0), half = .125 + .05 * (i % 2);
                if (tall < .06) { continue; }
                water.box(f, x - half, 0, z - .19, x + half, Math.max(.06, tall - .125), z + .19, i % 2 == 0 ? WATER : PALE);
                water.box(f, x - half - .02, Math.max(0, tall - .125), z - .21, x + half + .02, tall, z + .21, FOAM);
            }
            for (int i = 0; i < 12; i++) {
                double t = Mth.frac(age * .09 + i / 12.0), z = -1 - 5 * t * fast, x = side * (.14 + .75 * t) + bend(bank, z), half = .19 * (1 - .75 * Math.floor(t * 4) / 4) * fast;
                water.box(f, x - half, 0, z - half, x + half, .0625, z + half, i % 3 == 0 ? PALE : FOAM);
            }
        }
        for (int i = 0; i < 16; i++) {
            double t = Mth.frac(age * (.06 + .03 * AbyssWater.noise(i)) + AbyssWater.noise(i + 60)), out = i % 2 == 0 ? 1 : -1, z = .4 - 2.6 * t - .8 * AbyssWater.noise(i + 9);
            Vec3 p = f.point(out * (.3 + .9 * t * (.4 + AbyssWater.noise(i + 3))) + bend(bank, z), .1 + fast * (1.7 * t - 2.0 * t * t) * (.4 + AbyssWater.noise(i + 5)), z);
            if (i % 3 == 0) { water.particle(p, .14, SPLASH + i % 2, CLEAR, fast); } else { water.cube(new Frame(p, f.x(), f.y(), f.z(), .125 * (1 - .5 * t) * fast), i % 2 == 0 ? FOAM : PALE); }
        }
    }

    /** The trail stays on the curve that the board has drawn. */
    private static double bend(double bank, double z) { return z < 0 ? bank * .42 * z * z : 0; }
}
