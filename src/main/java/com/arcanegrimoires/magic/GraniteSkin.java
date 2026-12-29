package com.arcanegrimoires.magic;

import com.arcanegrimoires.net.StoneCue;
import com.arcanegrimoires.net.StoneCue.Kind;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Piel de Granito: plates that absorb blows. Clients wear them on the body and see them crack as the absorption runs out. */
public final class GraniteSkin {
    public static final int DURATION = 200;
    static final int SYNC = 20;
    /** What the absorption effect grants: four hearts per level, amplifier 3. */
    static final float SHELL = 16;
    private static final BlockState GRANITE = Blocks.GRANITE.defaultBlockState();

    private GraniteSkin() {}

    public static void cast(Cast c) {
        c.buff(new MobEffectInstance(MobEffects.ABSORPTION, DURATION, 3));
        c.buff(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, DURATION, 1));
        MagicRuntime.granite(c.player, DURATION);
        c.sound(SoundEvents.DEEPSLATE_BREAK, c.player.position(), 0.9F, 0.8F);
        Pillars.dust(c.level, GRANITE, c.player.position().add(0, .5, 0), 26, .45);
        float[] left = {c.player.getAbsorptionAmount()};
        send(c, left[0], DURATION, false);
        c.schedule(DURATION, age -> {
            float now = c.player.getAbsorptionAmount();
            boolean struck = now < left[0];
            left[0] = now;
            if (struck) {
                Pillars.dust(c.level, GRANITE, chest(c), 14, .28);
                c.sound(SoundEvents.DEEPSLATE_HIT, chest(c), 1.1F, 0.75F);
            }
            if (struck || age % SYNC == SYNC - 1) { send(c, now, DURATION - age, struck); }
            // The plates bite into place one after another.
            if (age < 16 && age % 3 == 2) { c.sound(SoundEvents.STONE_PLACE, chest(c), 0.7F, 0.6F + age * .02F); }
            return true;
        }, () -> {
            send(c, 0, 0, false);
            Pillars.dust(c.level, GRANITE, chest(c), 30, .35);
            c.sound(SoundEvents.DEEPSLATE_BREAK, chest(c), 0.9F, 0.9F);
        }, true);
    }

    /** How cracked the plates look: 0 whole, 1 cracked, 2 about to give in. */
    public static int wear(float absorption) { return absorption > SHELL * .66F ? 0 : absorption > SHELL * .25F ? 1 : 2; }

    private static Vec3 chest(Cast c) { return c.player.position().add(0, c.player.getBbHeight() * .65, 0); }

    private static void send(Cast c, float absorption, int remaining, boolean struck) {
        StoneCue.send(c, Kind.SKIN, c.visualSequence, c.player.position(), new Vec3(wear(absorption), 0, 0), GRANITE, remaining, struck ? 1 : 0);
    }
}
