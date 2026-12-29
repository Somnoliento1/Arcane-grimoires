package com.arcanegrimoires.client.vfx;

import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.BlockGetter;

interface CinemaScript {
    int caster();

    float age(float var1);

    default int cameraEntry() { return 0; }

    int cameraReturn();

    int cameraEnd();

    ChronostasisCamera.Shot frame(LocalPlayer var1, BlockGetter var2, float var3, float var4);

    default void cues(LocalPlayer player, float from, float to) {
    }
}
