package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.boss.ExcaliburItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

/** What the animation of Excalibur made in Blender cannot know: how high the player aims, and how the hand is seen from their own eyes. */
public final class ExcaliburPose {
    private static final int RECOVERY_TICKS = 10;

    private ExcaliburPose() {}

    public static void aim(PlayerModel<?> model, Player player, float partial) {
        float aims = ExcaliburWielder.aiming(player, partial);
        if (aims <= 0) return;
        float pitch = player.getViewXRot(partial) * Mth.DEG_TO_RAD * aims;
        model.rightArm.xRot += pitch;
        model.leftArm.xRot += pitch;
    }

    public static boolean firstPerson(Player player, PoseStack stack, float partial) {
        boolean charging = ExcaliburItem.isCharging(player);
        float release = releaseAge(player, partial);
        if (!charging && release < 0) return false;
        float side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        float lift = charging
                ? ProceduralPlayerPose.outCubic(Mth.clamp((player.getTicksUsingItem() + partial) / 10, 0, 1))
                : 1 - ProceduralPlayerPose.outCubic(Mth.clamp(release / 5, 0, 1));
        float recoil = charging ? 0 : Mth.sin(Mth.PI * Mth.clamp(release / RECOVERY_TICKS, 0, 1));
        stack.translate(side * (.13 * lift + .03 * recoil), .30 * lift - .11 * recoil, -.10 * lift + .09 * recoil);
        stack.mulPose(Axis.XP.rotationDegrees(13 * lift - 19 * recoil));
        stack.mulPose(Axis.ZP.rotationDegrees(-side * 17 * lift));
        return true;
    }

    private static float releaseAge(Player player, float partial) {
        if (!(player.getMainHandItem().getItem() instanceof ExcaliburItem)) return -1;
        float age = ArcaneScene.excaliburReleaseAge(player.getId(), partial);
        return age < 0 || age >= RECOVERY_TICKS ? -1 : age;
    }
}
