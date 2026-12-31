package com.arcanegrimoires.magic;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Geometry in Bedrock pixels, timing in game ticks. The idle bob is suppressed on contact. */
public final class SpiritGestures {
    private SpiritGestures() {}
    public static final int PET = 22, STILL = 200, LAND = 22;
    public static final float SCALE = .61F, CLOSE = .46F;

    public static float reach(float t) {
        return BoundSpirit.smooth(t/4)*BoundSpirit.smooth((PET-t)/4);
    }

    /** Three compact strokes with a brief hold between them. */
    public static float tap(float t) {
        return BoundSpirit.smooth(1 - Math.min(Math.abs(t-6), Math.min(Math.abs(t-11), Math.abs(t-16)))/2.5F);
    }

    public static float sole(String book) {
        return switch (book) {
            case "abyssal_tides", "phantom_steel" -> .5F;
            case "crimson_lightning" -> -2F;
            case "shadow_eclipse" -> 2F;
            case "stellar_void" -> 1F;
            case "ash_flame", "cutting_gale", "eternal_clock", "eternal_winter", "primordial_stone",
                    "sovereign_gravity", "thornwood" -> 0F;
            default -> 0F;
        };
    }

    // Contact at the forehead, below projecting ears, fins and horns.
    public static float crown(String book) {
        return switch (book) {
            case "abyssal_tides", "cutting_gale", "eternal_winter" -> 15;
            case "ash_flame" -> 12.5F;
            case "crimson_lightning", "eternal_clock", "stellar_void" -> 17;
            case "phantom_steel", "sovereign_gravity" -> 16;
            case "primordial_stone", "thornwood" -> 12;
            case "shadow_eclipse" -> 14;
            default -> 15;
        };
    }

    public static final float LIMIT = 32;

    public static int slipDirection(float pitch) {
        return pitch > LIMIT ? 1 : pitch < -LIMIT ? -1 : 0;
    }

    /** Rotate the helmet crown and the model's sole about the same neck pivot. */
    public static Vec3 perch(Player player, String book, float yaw, float pitch) {
        double angle = Math.toRadians(Mth.clamp(pitch,-LIMIT,LIMIT));
        double helmet = player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 0 : 1;
        double neck = player.isCrouching() ? 19.8 : 24;
        double pivot = (neck*.9375/16 - (player.isCrouching() ? .125 : 0))*player.getScale();
        double length = (8+helmet)*.9375/16*player.getScale() - sole(book)*SCALE/16;
        return Vec3.directionFromRotation(0,yaw).scale(length*Math.sin(angle))
                .add(0,pivot+length*Math.cos(angle),0);
    }

    public static Vec3 petOffset(String book, float yaw, float pitch) {
        return Vec3.directionFromRotation(Mth.clamp(pitch,-28,40),yaw).scale(.79)
                .add(Vec3.directionFromRotation(0,yaw+90).scale(.14))
                .add(0,-.14-crown(book)*CLOSE/16,0);
    }
}
