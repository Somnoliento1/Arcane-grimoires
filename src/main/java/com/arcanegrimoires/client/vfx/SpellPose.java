package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.zigythebird.playeranim.animation.PlayerAnimationController;
import com.zigythebird.playeranim.api.PlayerAnimationAccess;
import com.zigythebird.playeranim.api.PlayerAnimationFactory;
import com.zigythebird.playeranimcore.animation.layered.modifier.AbstractFadeModifier;
import com.zigythebird.playeranimcore.animation.layered.modifier.AdjustmentModifier;
import com.zigythebird.playeranimcore.animation.layered.modifier.MirrorModifier;
import com.zigythebird.playeranimcore.enums.FadeType;
import com.zigythebird.playeranimcore.enums.PlayState;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import com.arcanegrimoires.duel.ScribeEchoEntity;

import java.util.Optional;
import java.util.function.Function;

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
    PLASMA_STORM("plasma_storm", 60, 3, 10),
    // Mareas Abisales, exported from blender/tide.py.
    TIDE_BURST("tide_burst", 18, 1, 8), TIDE_SURF("tide_surf", 90, 2, 6), TIDE_BOARD("tide_board", 26, 2, 8), TIDE_RIDE("tide_ride", SpellPose.LOOP, 6, 6),
    TIDE_SHELL("tide_shell", 26, 2, 9), TIDE_PRISON("tide_prison", 26, 1, 9), TIDE_BITE("tide_bite", 26, 1, 10), TIDE_MIST("tide_mist", 36, 3, 10),
    TIDE_VORTEX("tide_vortex", 34, 2, 12), TIDE_DELUGE("tide_deluge", 84, 4, 8), TIDE_DELUGE_FALL("tide_deluge_fall", 30, 3, 10),
    // Jardín del Edén Perdido, exported from blender/cosecha.py.
    EDEN_HARVEST("eden_harvest", 40, 2, 8),
    // The ninth techniques, exported from blender/novena_gestos.py.
    NINTH_ASH_FLAME("ninth_ash_flame", 104, 3, 10), NINTH_CUTTING_GALE("ninth_cutting_gale", 152, 3, 10), NINTH_PRIMORDIAL_STONE("ninth_primordial_stone", 92, 3, 10),
    NINTH_ABYSSAL_TIDES("ninth_abyssal_tides", 118, 3, 10), NINTH_CRIMSON_LIGHTNING("ninth_crimson_lightning", 52, 3, 10), NINTH_THORNWOOD("ninth_thornwood", 146, 3, 10),
    NINTH_ETERNAL_WINTER("ninth_eternal_winter", 108, 3, 10), NINTH_PHANTOM_STEEL("ninth_phantom_steel", 106, 3, 10), NINTH_SHADOW_ECLIPSE("ninth_shadow_eclipse", 100, 3, 10),
    NINTH_ETERNAL_CLOCK("ninth_eternal_clock", 134, 3, 10), NINTH_SOVEREIGN_GRAVITY("ninth_sovereign_gravity", 98, 3, 10),
    // The clashes with the corrupted scribe, exported from blender/choques.py.
    CLASH_GUARD("clash_guard", SpellPose.LOOP, 2, 7), CLASH_BEAMS("clash_beams", SpellPose.LOOP, 6, 7), CLASH_BUBBLE("clash_bubble", SpellPose.LOOP, 8, 7), CLASH_INSTANT("clash_instant", SpellPose.LOOP, 3, 7);

    /** The length of a movement that goes on until it is ended. */
    private static final int LOOP = 1 << 20;
    static final java.util.List<SpellPose> CRIMSON = java.util.List.of(CRIMSON_CHAIN, CRIMSON_BLINK, CRIMSON_FIELD, CRIMSON_RETURN,
            CRIMSON_SPEARS, CRIMSON_THROW, CRIMSON_OVERLOAD, CRIMSON_GOD, CRIMSON_JUDGMENT);
    static final java.util.List<SpellPose> TIDE = java.util.List.of(TIDE_BURST, TIDE_SURF, TIDE_BOARD, TIDE_RIDE, TIDE_SHELL, TIDE_PRISON,
            TIDE_BITE, TIDE_MIST, TIDE_VORTEX, TIDE_DELUGE, TIDE_DELUGE_FALL);
    static final java.util.List<SpellPose> NINTH = java.util.Arrays.stream(values()).filter(pose -> pose.name().startsWith("NINTH_")).toList();
    /** The caster sees their own arms, and can walk meanwhile. */
    private static final java.util.List<SpellPose> SEEN = java.util.stream.Stream.concat(TIDE.stream(), NINTH.stream()).toList();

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

    public int length() { return length; }

    /** @return null for the one that has its own cinematic */
    public static SpellPose ninth(com.arcanegrimoires.secret.Secret secret) {
        for (var pose : NINTH) { if (pose.id.getPath().equals("ninth_" + secret.book)) { return pose; } }
        return null;
    }

    /** How they stand while the corrupted scribe has them in front. */
    static SpellPose clash(int kind) {
        return switch (kind) { case ScribeEchoEntity.GUARD -> CLASH_GUARD; case ScribeEchoEntity.BEAMS -> CLASH_BEAMS; case ScribeEchoEntity.BUBBLE -> CLASH_BUBBLE; default -> CLASH_INSTANT; };
    }

    void play(AbstractClientPlayer player, float age) { play(player, age, null); }

    /** @param sway turns that change while it plays, by the name of the bone, or null */
    void play(AbstractClientPlayer player, float age, Function<String, Optional<AdjustmentModifier.PartModifier>> sway) {
        if (age >= length || !(PlayerAnimationAccess.getPlayerAnimationLayer(player, id) instanceof PlayerAnimationController controller)) { return; }
        controller.removeAllModifiers();
        if (player.getMainArm() == HumanoidArm.LEFT) { controller.addModifierLast(new MirrorModifier()); }
        controller.addModifierLast(new Blend(player, age));
        if (sway != null) { controller.addModifierLast(new AdjustmentModifier(sway)); }
        controller.triggerAnimation(id, age);
    }

    /** Lets go before it is over, without a jump. */
    void end(AbstractClientPlayer player, int ticks) {
        if (PlayerAnimationAccess.getPlayerAnimationLayer(player, id) instanceof PlayerAnimationController controller) {
            for (var modifier : controller.getModifiers()) { if (modifier instanceof Blend blend) { blend.cut(ticks); } }
        }
    }

    /** Whether the player is doing something with the hands that they should see themselves. The rides are only a way of standing. */
    static boolean inSight(AbstractClientPlayer player, float partial) {
        for (var pose : SEEN) {
            if (pose == TIDE_SURF || pose == TIDE_RIDE || pose == TIDE_DELUGE
                    || !(PlayerAnimationAccess.getPlayerAnimationLayer(player, pose.id) instanceof PlayerAnimationController controller) || !controller.isActive()) { continue; }
            for (var modifier : controller.getModifiers()) { if (modifier instanceof Blend blend && blend.calculateProgress(partial, "") > 0) { return true; } }
        }
        return false;
    }

    /** Someone who walks meanwhile goes on walking, and only the upper body does the movement. */
    private boolean walks() { return this != TIDE_SURF && this != TIDE_RIDE && SEEN.contains(this); }

    void stop(AbstractClientPlayer player) {
        if (PlayerAnimationAccess.getPlayerAnimationLayer(player, id) instanceof PlayerAnimationController controller) {
            controller.stopTriggeredAnimation();
        }
    }

    /** One envelope for both ends, which also holds for somebody who starts watching halfway through. */
    private final class Blend extends AbstractFadeModifier {
        private final AbstractClientPlayer player;
        private float end, fall = out;

        Blend(AbstractClientPlayer player, float start) {
            super(SpellPose.this.length);
            this.player = player;
            end = length - start;
        }

        void cut(int ticks) {
            if (time + ticks >= end) { return; }
            end = time + ticks;
            fall = ticks;
        }

        @Override
        protected float calculateProgress(float partial, String bone) {
            float elapsed = time + partial;
            return Math.min(1, Math.min(elapsed / in, (end - elapsed) / fall));
        }

        @Override
        protected float getAlpha(String bone, float progress) {
            // The usual hand does not move with it, see TideHands.
            if (ProceduralPlayerPose.firstPersonHand && SEEN.contains(SpellPose.this)) { return 0; }
            boolean low = bone.equals("body") || bone.endsWith("_leg");
            float still = low && walks() ? 1 - Mth.clamp(player.walkAnimation.speed(tickDelta) * 2.4F, 0, 1) : 1;
            return ProceduralPlayerPose.inOutSine(progress) * still;
        }
        @Override protected FadeType getFadeType() { return FadeType.FADE_OUT; }
    }
}
