package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.animation.layered.modifier.MirrorModifier;
import com.zigythebird.playeranimcore.enums.FadeType;
import com.zigythebird.playeranimcore.enums.PlayState;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Poses played with Player Animation Library. The movements are in assets/arcane_grimoires/player_animations,
 * made for a right-handed player.
 */
public enum SpellPose {
    REALITY_RIFT("reality_rift", 152, 4, 24), BIG_BANG("big_bang", 124, 4, 16),
    // Relámpago Carmesí, exported from blender/crimson.py.
    CRIMSON_CHAIN("crimson_chain", 14, 2, 5), CRIMSON_BLINK("crimson_blink", 16, 1, 7), CRIMSON_FIELD("crimson_field", 26, 2, 9),
    CRIMSON_RETURN("crimson_return", 14, 2, 6), CRIMSON_SPEARS("crimson_spears", 22, 3, 8), CRIMSON_THROW("crimson_throw", 12, 1, 5),
    CRIMSON_OVERLOAD("crimson_overload", 26, 2, 9), CRIMSON_GOD("crimson_god", 30, 3, 10), CRIMSON_JUDGMENT("crimson_judgment", 34, 3, 10),
    PLASMA_STORM("plasma_storm", 60, 3, 10);

    static final java.util.List<SpellPose> CRIMSON = java.util.List.of(CRIMSON_CHAIN, CRIMSON_BLINK, CRIMSON_FIELD, CRIMSON_RETURN,
            CRIMSON_SPEARS, CRIMSON_THROW, CRIMSON_OVERLOAD, CRIMSON_GOD, CRIMSON_JUDGMENT);

    private final ResourceLocation id;
    /** Length of the animation, and how long it takes to come in from the pose the player had and to give it back. */
    private final int length, in, out;

    SpellPose(String name, int length, int in, int out) {
        id = ArcaneGrimoires.id(name);
        this.length = length;
        this.in = in;
        this.out = out;
    }

    public static void register() {
        for (SpellPose pose : values()) {
            PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(pose.id, 1500,
                    player -> new PlayerAnimationController(player, (controller, state, setter) -> PlayState.STOP));
        }
    }

    int length() { return length; }

    void play(AbstractClientPlayer player, float age) {
        if (age >= length || !(PlayerAnimationAccess.getPlayerAnimationLayer(player, id) instanceof PlayerAnimationController controller)) { return; }
        controller.removeAllModifiers();
        if (player.getMainArm() == HumanoidArm.LEFT) { controller.addModifierLast(new MirrorModifier()); }
        controller.addModifierLast(new Blend(age));
        controller.triggerAnimation(id, age);
    }

    void stop(AbstractClientPlayer player) {
        if (PlayerAnimationAccess.getPlayerAnimationLayer(player, id) instanceof PlayerAnimationController controller) {
            controller.stopTriggeredAnimation();
        }
    }

    /** One envelope for both ends, which also holds for somebody who starts watching halfway through. */
    private final class Blend extends AbstractFadeModifier {
        private final float start;

        Blend(float start) {
            super(SpellPose.this.length);
            this.start = start;
        }

        @Override
        protected float calculateProgress(float partial, String bone) {
            float elapsed = time + partial;
            return Math.min(1, Math.min(elapsed / in, (length - start - elapsed) / out));
        }

        @Override protected float getAlpha(String bone, float progress) { return ProceduralPlayerPose.inOutSine(progress); }
        @Override protected FadeType getFadeType() { return FadeType.FADE_OUT; }
    }
}
