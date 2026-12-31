package com.arcanegrimoires.client;

import com.arcanegrimoires.magic.BoundSpirit;
import com.arcanegrimoires.magic.SpiritGestures;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

import java.util.WeakHashMap;

/** Both views use the pet's synchronized action clock, including for remote players. */
public final class SpiritPat {
    private SpiritPat() {}

    private record Sample(long tick, float age) {}
    private static final WeakHashMap<Player, Sample> samples = new WeakHashMap<>();

    private static float age(Player player, float partial) {
        long tick = player.level().getGameTime();
        Sample sample = samples.get(player);
        if (sample == null || sample.tick != tick) {
            var pets = player.level().getEntitiesOfClass(BoundSpirit.class,player.getBoundingBox().inflate(3),
                    pet -> pet.ownerId()==player.getId() && pet.mood()==BoundSpirit.Mood.PET);
            sample = new Sample(tick, pets.isEmpty() ? -1 : pets.getFirst().age(0));
            samples.put(player, sample);
        }
        return sample.age + partial;
    }

    public static void pose(PlayerModel<?> model, Player player, float partial) {
        float t = age(player,partial);
        if (t < 0 || t >= SpiritGestures.PET) return;
        float reach = SpiritGestures.reach(t), tap = SpiritGestures.tap(t);
        var arm = model.rightArm;
        float pitch = Mth.clamp(player.getViewXRot(partial),-28,40)*Mth.DEG_TO_RAD;
        float yaw = Mth.wrapDegrees(player.getViewYRot(partial)
                - Mth.rotLerp(partial,player.yBodyRotO,player.yBodyRot))*Mth.DEG_TO_RAD;
        arm.xRot = Mth.lerp(reach,arm.xRot,-2.25F + pitch + .24F*tap);
        arm.yRot = Mth.lerp(reach,arm.yRot,yaw-.28F);
        arm.zRot *= 1-reach;
        arm.z = Mth.lerp(reach,arm.z,-2.9F);
        model.head.xRot += .075F*reach + .035F*tap;
    }

    public static boolean hand(LocalPlayer player, PoseStack pose, MultiBufferSource buffers, int light, float partial) {
        float t = age(player,partial);
        if (t < 0 || t >= SpiritGestures.PET || player.isInvisible()
                || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer))
            return false;
        float reach = SpiritGestures.reach(t), tap = SpiritGestures.tap(t);
        pose.pushPose();
        // Pivot around the palm, keeping the right sleeve and the player's actual skin.
        pose.translate(.55-.41*reach, -.54+.64*reach-.17*tap, -.40-.39*reach);
        pose.scale(-.94F,-.94F,.94F);
        pose.mulPose(Axis.YP.rotationDegrees(-23));
        pose.mulPose(Axis.XP.rotationDegrees(-72-42*reach+12*tap));
        pose.translate(6/16.,-10/16.,0);
        renderer.renderRightHand(pose,buffers,light,player);
        pose.popPose();
        return true;
    }
}
