package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.duel.ScribeEntity;
import com.arcanegrimoires.duel.ScribeMoves.Pose;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * The spectral sword that she takes up for her cuts. As Saber does with hers, she hides it in the wind until the last blow.
 * While her body is drawn the layer only takes note of where her hand is: the sword needs buffers of its own, later in the frame.
 */
public final class ScribeSword extends GeoRenderLayer<ScribeEntity> {
    /** When the wind leaves the blade. */
    private static final int SHOWN = 31;
    private static final double SCALE = 1.15;
    /** The hand is at the end of the forearm, and the blade goes ahead of the knuckles. */
    private static final Vector3f HAND = new Vector3f(6 / 16F, 12.6F / 16, 0), WAY = new Vector3f(0, -.86F, -.5F).normalize(), FLAT = new Vector3f(1, 0, 0);

    /** Seen from the camera. */
    private record Grip(Vec3 hand, Vec3 way, Vec3 flat) {}

    private static final Map<Integer, Grip> GRIPS = new HashMap<>();
    private static final Vector3f RIGHT_EYE = new Vector3f(.12F, 28 / 16F, -.29F), LEFT_EYE = new Vector3f(-.12F, 28 / 16F, -.29F);
    /** Her eyes, when they are what gives her away in the dark. */
    private static final Map<Integer, Vec3[]> FACES = new HashMap<>();

    /** Seen from the camera, or null. */
    static Vec3[] eyes(ScribeEntity scribe) { return FACES.remove(scribe.getId()); }

    public ScribeSword(GeoRenderer<ScribeEntity> renderer) { super(renderer); }

    @Override
    public void renderForBone(PoseStack stack, ScribeEntity scribe, GeoBone bone, RenderType type, MultiBufferSource buffers, VertexConsumer vertices,
                              float partial, int light, int overlay) {
        if (!armed(scribe.pose()) || ScribeBooks.imagining() || ScribeBooks.shade > 0) { return; }
        Matrix4f pose = stack.last().pose();
        if (bone.getName().equals("head") && scribe.pose() != Pose.SLASHES) { FACES.put(scribe.getId(), new Vec3[]{new Vec3(pose.transformPosition(RIGHT_EYE, new Vector3f())), new Vec3(pose.transformPosition(LEFT_EYE, new Vector3f()))}); }
        if (!bone.getName().equals("right-forearm")) { return; }
        GRIPS.put(scribe.getId(), new Grip(new Vec3(pose.transformPosition(HAND, new Vector3f())), new Vec3(pose.transformDirection(WAY, new Vector3f())).normalize(),
                new Vec3(pose.transformDirection(FLAT, new Vector3f())).normalize()));
    }

    private static boolean armed(Pose pose) { return pose == Pose.SLASHES || pose == Pose.LURK || pose == Pose.LUNGE || pose == Pose.LOCKED || pose == Pose.PARRIED; }

    static void render(ScribeEntity scribe, float partial, Vec3 eye, ArcaneMesh solid, ArcaneMesh wind, ArcaneMesh light) {
        Grip grip = GRIPS.remove(scribe.getId());
        if (grip == null) { return; }
        double age = scribe.actAge(partial);
        double born = AshFire.ease(age / 5), gone = AshFire.smooth((age - 52) / 9);
        boolean ambush = scribe.pose() != Pose.SLASHES;
        // When she comes out of the dark she no longer hides it.
        if (ambush) { born = scribe.pose() == Pose.LURK ? AshFire.ease(age / 5) : 1; gone = 0; }
        float shown = ambush ? (float) born : (float) (AshFire.smooth((age - SHOWN) / 4) * (1 - gone)), there = (float) (born * (1 - gone));
        if (there < .02F) { return; }
        Vec3 hand = eye.add(grip.hand), way = grip.way, flat = grip.flat, up = way.cross(flat);
        SteelArmory.draw(solid, light, SteelArmory.Model.LONGSWORD, hand.subtract(way.scale(.26)), way, flat, SCALE, shown, shown);
        float veil = there * (1 - .7F * shown);
        for (int lane = 0; lane < (ambush ? 0 : 5); lane++) {
            Vec3 before = null;
            for (int i = 0; i <= 18; i++) {
                double k = i / 18.0, angle = lane * Math.PI * .4 + k * 8 - age * 1.1, open = .06 + .13 * Math.sin(Math.PI * Math.min(1, k * 1.1 + .1)) + .15 * shown;
                Vec3 at = hand.add(way.scale(.12 + 1.65 * k * born)).add(flat.scale(Math.cos(angle) * open)).add(up.scale(Math.sin(angle) * open));
                if (before != null) { wind.cross(before, at, .045, lane % 2 == 0 ? 0xF6F9FF : 0x8FA8EE, veil * (float) (.35 + .65 * Math.sin(Math.PI * k))); }
                before = at;
            }
        }
        light.cross(hand.add(way.scale(.2)), hand.add(way.scale(1.7 * born)), .10, 0x8FA8EE, .45F * there);
    }
}
