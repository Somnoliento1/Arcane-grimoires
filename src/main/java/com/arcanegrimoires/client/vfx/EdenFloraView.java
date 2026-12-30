package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.EdenFlora;
import com.arcanegrimoires.magic.EdenGarden;
import com.arcanegrimoires.magic.ThornWoodSpecies;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.List;

/** Small flora meshes and short-lived, client-only botanical effects. */
final class EdenFloraView {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Vec3 EAST = new Vec3(1, 0, 0);
    private static final double GOLDEN_ANGLE = 2.399963;
    private static final int GREEN = 0x36CB72;
    private static final int GOLD = 0xF8D276;

    // Emission points match the five platforms of the existing mega tree.
    private static final Vec3[] PLATFORMS = {
            new Vec3(-11, 34, -16), new Vec3(19, 44, 8), new Vec3(-18, 54, -4),
            new Vec3(8, 64, 18), new Vec3(0, 78, 1)
    };

    private EdenFloraView() {}

    static void render(PoseStack stack, Matrix4f projection, ArcaneMesh glow, ArcaneMesh body, Vec3 eye, Vec3 center,
                       List<EdenFlora.Site> sites, List<EdenFlora.Roots> roots, float age, float withering, ClientLevel world,
                       ThornWoodSpecies.Blend palette) {
        if (age < EdenGarden.GROWTH_PLANE_END || withering >= EdenGarden.TREE_WITHER) return;
        float fade = 1 - ease(withering / EdenGarden.TREE_WITHER);
        int treeIndex = 0, bushIndex = 0;
        for (var site : sites) {
            int index = site.kind() == EdenFlora.Kind.TREE ? treeIndex++ : bushIndex++;
            var wood = index % 2 == 0 ? palette.primary() : palette.secondary();
            if (site.birth() > age || site.position().distanceToSqr(eye) > 116 * 116) continue;
            EdenTreeVoxels.renderFlora(stack, projection, glow, site, age, withering, wood);
            if (site.kind() == EdenFlora.Kind.TREE) mist(glow, eye, site, age, fade * ease((age - site.birth()) / 12), wood);
        }
        for (EdenFlora.Roots root : roots) {
            float elapsed = age - root.start();
            if (elapsed < 0 || elapsed >= EdenFlora.ROOT_DURATION) continue;
            var entity = world.getEntity(root.targetId());
            Vec3 feet = entity == null ? root.target() : entity.position();
            snare(glow, body, root.origin(), feet, elapsed, fade);
        }
        falling(glow, body, eye, center, age, withering, fade, palette);
    }

    private static void mist(ArcaneMesh mesh, Vec3 eye, EdenFlora.Site site, float age, float alpha,
                             ThornWoodSpecies.Palette palette) {
        if (alpha < .005F || eye.distanceToSqr(site.position()) > 60 * 60) return;
        Vec3 center = site.position();
        int spores = palette.species().netherWood() ? palette.species().fallingColor(palette.foliageTint()) : GREEN;
        double seed = site.variant() * 2.79 + center.x * .08 + center.z * .13;
        for (int i = 0; i < 10; i++) {
            double phase = i * GOLDEN_ANGLE + seed + age * (.004 + .001 * (i % 3));
            double radius = 1.35 + (i % 6) * .86;
            double height = .20 + (i % 4) * .29 + .15 * Math.sin(age * .037 + i);
            Vec3 point = center.add(Math.cos(phase) * radius, height, Math.sin(phase) * radius);
            Vec3 across = eye.subtract(point).cross(UP).normalize();
            if (across.lengthSqr() < .01) across = EAST;
            mesh.glowDisc(point, across, UP, 1.22 + i % 3 * .38, i % 3 == 0 ? GOLD : spores, alpha * .12F);
            for (int j = 0; j < 3; j++) {
                double drift = phase + j * 2.1;
                Vec3 mote = point.add(Math.cos(drift) * (.35 + j * .30),
                        .45 + (j + 1) * .26 + .12 * Math.sin(age * .09 + i * 2 + j),
                        Math.sin(drift) * (.35 + j * .30));
                double radiusMote = .06 + (i % 3) * .022;
                float light = alpha * (.25F + .18F * Mth.sin(age * .08F + i + j));
                mesh.quad(mote.add(across.scale(-radiusMote)).add(0, -radiusMote, 0),
                        mote.add(across.scale(radiusMote)).add(0, -radiusMote, 0),
                        mote.add(across.scale(radiusMote)).add(0, radiusMote, 0),
                        mote.add(across.scale(-radiusMote)).add(0, radiusMote, 0),
                        j == 0 ? GOLD : spores, light);
            }
        }
    }

    private static void snare(ArcaneMesh glow, ArcaneMesh body, Vec3 origin, Vec3 target, float age, float alpha) {
        float extent = ease(age / 7);
        float fade = alpha * (1 - ease((age - 39) / 11));
        Vec3 delta = target.subtract(origin).multiply(1, 0, 1);
        Vec3 along = delta.normalize();
        if (along.lengthSqr() < .001) along = EAST;
        Vec3 side = new Vec3(-along.z, 0, along.x);
        for (int root = -1; root <= 1; root++) {
            Vec3 before = origin.add(side.scale(root * .30)).add(0, .12, 0);
            for (int part = 1; part <= 12; part++) {
                double t = part / 12.0 * extent;
                Vec3 point = origin.lerp(target, t).add(side.scale(root * .33 + .16 * Math.sin(t * 9 + root)))
                        .add(0, .14 + .13 * Math.sin(t * 7), 0);
                body.cross(before, point, .18 * (1 - t * .48), 0x60452D, fade * .95F);
                glow.cross(before.add(0, .035, 0), point.add(0, .035, 0), .039, GREEN, fade * .80F);
                if (part % 3 == 0) body.cross(point, point.add(side.scale((part % 2 == 0 ? 1 : -1) * .25)).add(0, .28, 0),
                        .095, 0xA2C266, fade);
                before = point;
            }
        }
        if (extent > .96F) {
            for (int i = 0; i < 3; i++) {
                double phase = i * Math.TAU / 3;
                Vec3 previous = null;
                for (int section = 0; section <= 8; section++) {
                    double t = section / 8.0;
                    double angle = phase + t * 4.6;
                    Vec3 point = target.add(Math.cos(angle) * (.36 + .11 * t), .07 + t * .78,
                            Math.sin(angle) * (.36 + .11 * t));
                    if (previous != null) {
                        body.cross(previous, point, .12, 0x4A6735, fade);
                        glow.cross(previous, point, .031, GOLD, fade * .64F);
                    }
                    previous = point;
                }
            }
        }
    }

    private static void falling(ArcaneMesh glow, ArcaneMesh body, Vec3 eye, Vec3 center, float age, float withering, float fade,
                                ThornWoodSpecies.Blend palette) {
        if (eye.distanceToSqr(center) > 115 * 115) return;
        int latest = withering < 0 ? Mth.floor(age) : Mth.floor(age - withering);
        int earliest = Math.max(EdenGarden.GROWTH_PLANE_END, latest - 79);
        for (int born = earliest; born <= latest; born++) {
            float lifetime = age - born;
            if (lifetime < 0 || lifetime >= 80) continue;
            float opacity = fade * ease(lifetime / 8) * (1 - ease((lifetime - 58) / 22));
            for (int i = 0; i < 8; i++) {
                var pad = PLATFORMS[Math.floorMod(born + i * 3, PLATFORMS.length)];
                double turn = (born * 8 + i) * GOLDEN_ANGLE;
                double radius = 2.0 + Math.floorMod(born * 17 + i * 19, 73) * .10;
                var wood = palette.at(pad.x + Math.cos(turn) * radius);
                int leafColor = wood.species().fallingColor(wood.foliageTint());
                boolean netherSpore = wood.species().netherWood();
                float leafWidth = wood.species() == ThornWoodSpecies.SPRUCE ? .42F : 1;
                double fall = lifetime * (.13 + i % 3 * .028);
                Vec3 position = center.add(pad).add(Math.cos(turn) * radius + Math.sin(lifetime * .10 + i) * .62,
                        -fall + (i % 3 - 1) * 1.2, Math.sin(turn) * radius + Math.cos(lifetime * .083 + i) * .62);
                if (position.y < center.y || eye.distanceToSqr(position) > 72 * 72) continue;
                Vec3 across = eye.subtract(position).cross(UP).normalize();
                if (across.lengthSqr() < .01) across = EAST;
                double size = i % 3 == 0 || netherSpore ? .052 : .115;
                Vec3 wing = across.scale(size * (.58 + .42 * Math.cos(lifetime * .14 + i)) * (i % 3 == 0 ? 1 : leafWidth));
                Vec3 vertical = UP.scale(size);
                if (i % 3 == 0) {
                    glow.quad(position.subtract(wing), position.subtract(vertical), position.add(wing), position.add(vertical),
                            GOLD, opacity * .61F);
                } else if (netherSpore) {
                    glow.quad(position.subtract(wing), position.subtract(vertical), position.add(wing), position.add(vertical),
                            leafColor, opacity * .72F);
                } else {
                    body.quad(position.subtract(wing), position.add(vertical), position.add(wing), position.subtract(vertical),
                            leafColor, opacity * .78F);
                    glow.line(position.subtract(vertical), position.add(vertical), across, .021, leafColor, opacity * .34F);
                }
            }
        }
    }

    private static float ease(float value) { return ProceduralPlayerPose.inOutSine(value); }
}
