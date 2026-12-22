package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.boss.ExcaliburItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

public final class ExcaliburPose {
    private static final int RECOVERY_TICKS = 10;
    private static final float RAISED_ARM = -2.18F;

    private ExcaliburPose() {}

    public static boolean thirdPerson(PlayerModel<?> model, Player player, float partial) {
        boolean charging = ExcaliburItem.isCharging(player);
        float release = releaseAge(player, partial);
        if (!charging && release < 0) return false;

        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        float side = right ? 1 : -1;
        var swordArm = right ? model.rightArm : model.leftArm;
        var balanceArm = right ? model.leftArm : model.rightArm;
        float lift = ProceduralPlayerPose.outCubic(Mth.clamp((player.getTicksUsingItem() + partial) / 10, 0, 1));
        float swing = ProceduralPlayerPose.outCubic(Mth.clamp(release / 3, 0, 1));
        float blend = charging ? lift : 1 - ProceduralPlayerPose.outCubic(Mth.clamp((release - 3) / 7, 0, 1));
        float pitch = player.getViewXRot(partial) * Mth.DEG_TO_RAD;
        swordArm.xRot = Mth.lerp(blend, swordArm.xRot, charging ? RAISED_ARM : Mth.lerp(swing, RAISED_ARM, -1.18F + pitch));
        swordArm.yRot = Mth.lerp(blend, swordArm.yRot, -.18F * side);
        swordArm.zRot = Mth.lerp(blend, swordArm.zRot, -.30F * side);
        balanceArm.xRot = Mth.lerp(blend, balanceArm.xRot, charging ? -1.92F : -.73F);
        balanceArm.yRot = Mth.lerp(blend, balanceArm.yRot, .38F * side);
        balanceArm.zRot = Mth.lerp(blend, balanceArm.zRot, .40F * side);
        model.body.xRot += blend * (charging ? -.11F : .22F * swing);
        return true;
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
