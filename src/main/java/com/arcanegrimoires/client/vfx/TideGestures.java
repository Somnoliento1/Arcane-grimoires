package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.LeviathanDeluge;
import com.arcanegrimoires.magic.SurfBoardEntity;
import com.zigythebird.playeranimcore.animation.layered.modifier.AdjustmentModifier.PartModifier;
import com.zigythebird.playeranimcore.math.Vec3f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/** When the caster of Mareas Abisales does each of the movements of blender/tide.py. */
final class TideGestures {
    /** The hands of tide_deluge_fall reach the ground this many ticks after it starts. */
    private static final int FALL = 9;
    private static final int QUICK = 3;
    /** Who used the technique of the waves, and when. A tick later it is known whether they are riding one or calling the board. */
    private static final Map<Integer, Integer> CALLS = new HashMap<>();
    /** Whose leviathan is still on its way. */
    private static final Set<Integer> WAITING = new HashSet<>();
    private static final List<AbstractClientPlayer> RIDERS = new ArrayList<>();

    private TideGestures() {}

    static boolean draws(SpellVisual.Shape shape) {
        return switch (shape) {
            case PRESSURE_JET, SURF_WAVE, WATER_SHIELD, WATER_PRISON, WATER_DRAGON, MIST, ABYSSAL_VORTEX, INVERTED_SEA -> true;
            default -> false;
        };
    }

    /** Any technique makes the caster drop what they were doing. */
    static void cast(ClientLevel world, int player, SpellVisual.Shape shape, int tick) {
        WAITING.remove(player);
        if (!(world.getEntity(player) instanceof AbstractClientPlayer caster) || surfing(caster)) { return; }
        var pose = switch (shape) {
            case PRESSURE_JET -> SpellPose.TIDE_BURST;
            case WATER_SHIELD -> SpellPose.TIDE_SHELL;
            case WATER_PRISON -> SpellPose.TIDE_PRISON;
            case WATER_DRAGON -> SpellPose.TIDE_BITE;
            case MIST -> SpellPose.TIDE_MIST;
            case ABYSSAL_VORTEX -> SpellPose.TIDE_VORTEX;
            case INVERTED_SEA -> SpellPose.TIDE_DELUGE;
            default -> null;
        };
        if (shape == SpellVisual.Shape.SURF_WAVE) { CALLS.put(player, tick); }
        if (shape == SpellVisual.Shape.INVERTED_SEA) { WAITING.add(player); }
        drop(caster, pose);
        if (pose != null) { pose.play(caster, 0); }
    }

    private static void drop(AbstractClientPlayer caster, SpellPose except) {
        for (var other : SpellPose.TIDE) { if (other != except) { other.end(caster, QUICK); } }
    }

    private static boolean surfing(AbstractClientPlayer player) { return ArcaneScene.surfing(player) || player.getVehicle() instanceof SurfBoardEntity; }

    /** The arms open and close to keep the balance in the turns. */
    static Function<String, Optional<PartModifier>> balance(AbstractClientPlayer player, Function<Float, Float> bank) {
        return bone -> {
            boolean arm = bone.equals("right_arm") || bone.equals("left_arm");
            if (!arm && !bone.equals("head")) { return Optional.empty(); }
            float lean = bank.apply(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(true));
            if (player.getMainArm() == net.minecraft.world.entity.HumanoidArm.LEFT) { lean = -lean; }
            return Optional.of(new PartModifier(new Vec3f(0, 0, arm ? lean * 1.1F : -lean * .4F), Vec3f.ZERO));
        };
    }

    static void deluge(ClientLevel world, int caster, float age) {
        if (age < LeviathanDeluge.DESCENT_TICKS - FALL || !WAITING.remove(caster)) { return; }
        if (age < LeviathanDeluge.DESCENT_TICKS && world.getEntity(caster) instanceof AbstractClientPlayer player && !surfing(player)) {
            drop(player, SpellPose.TIDE_DELUGE_FALL);
            SpellPose.TIDE_DELUGE_FALL.play(player, age - LeviathanDeluge.DESCENT_TICKS + FALL);
        }
    }

    static void tick(ClientLevel world, int tick) {
        CALLS.entrySet().removeIf(call -> {
            if (tick - call.getValue() < 1) { return false; }
            if (world.getEntity(call.getKey()) instanceof AbstractClientPlayer caster && !surfing(caster)) { SpellPose.TIDE_BOARD.play(caster, tick - call.getValue()); }
            return true;
        });
        RIDERS.removeIf(rider -> {
            if (rider.level() == world && !rider.isRemoved() && rider.getVehicle() instanceof SurfBoardEntity) { return false; }
            SpellPose.TIDE_RIDE.end(rider, 6);
            return true;
        });
        for (var player : world.players()) {
            if (player.getVehicle() instanceof SurfBoardEntity board && !RIDERS.contains(player)) {
                RIDERS.add(player);
                drop(player, SpellPose.TIDE_RIDE);
                SpellPose.TIDE_RIDE.play(player, 0, balance(player, board::bank));
            }
        }
    }

    static void clear() {
        CALLS.clear();
        WAITING.clear();
        RIDERS.clear();
    }
}
