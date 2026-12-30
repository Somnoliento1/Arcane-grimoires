package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.BubblePrison;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.util.List;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Every kind of body has its own convulsion and its own way of drowning, and they start and end at rest. */
public final class ShockChecks {
    private ShockChecks() {}

    public static void verify() {
        expect(ShockBody.Build.BIPED, List.of("head", "body", "right_arm", "left_arm", "right_leg", "left_leg"));
        expect(ShockBody.Build.QUADRUPED, List.of("head", "body", "right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg"));
        expect(ShockBody.Build.SPIDER, List.of("head", "body0", "body1", "right_hind_leg", "right_middle_hind_leg", "right_middle_front_leg", "right_front_leg"));
        expect(ShockBody.Build.SWIMMER, List.of("body", "head", "tail_fin", "right_fin", "left_fin"));
        expect(ShockBody.Build.BLOB, List.of("cube"));
        check(ShockBody.build(List.of("head", "body", "right_arm", "left_leg"), true) == ShockBody.Build.HEAVY, "Strong bodies hold on");
        var names = List.of("head", "body", "right_arm", "left_arm", "right_leg", "left_leg");
        for (String side : List.of("right", "left")) {
            check(ShockBody.role(side + "_arm", 0, ShockBody.Build.BIPED, names).equals("arm_" + side.charAt(0))
                    && ShockBody.role(side + "_leg", 0, ShockBody.Build.BIPED, names).equals("leg_" + side.charAt(0)), "Every limb plays its own part");
        }
        for (String name : List.of("arm_r", "fl", "hr", "tip_l")) {
            check(!ShockClip.other(name).equals(name) && ShockClip.other(ShockClip.other(name)).equals(name), "Mirrored twice it is itself: " + name);
        }
        check(ShockClip.other("head").equals("head") && ShockClip.other("tail").equals("tail"), "The middle has no other side");
        for (var build : ShockBody.Build.values()) {
            // The discharge only lifts them at the beginning; the prison drops them at 70.
            clip(ShockPose.SHOCK, build, 60, 10);
            clip(ShockPose.DROWN, build, BubblePrison.END - BubblePrison.LAUNCH + 8, 82);
        }
    }

    /** @param lands when its feet have to be on the floor */
    private static void clip(String folder, ShockBody.Build build, int ticks, int lands) {
        String file = "/assets/arcane_grimoires/" + folder + "/" + build.name().toLowerCase(java.util.Locale.ROOT) + ".json";
        try (var in = ShockChecks.class.getResourceAsStream(file)) {
            check(in != null, "Missing clip " + file);
            var json = JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject();
            check(json.get("ticks").getAsInt() == ticks, "Lasts as long as what the technique does: " + file);
            if (build == ShockBody.Build.BIPED || build == ShockBody.Build.HEAVY) { stands(ShockClip.read(json), file, lands); }
            for (var bone : json.getAsJsonObject("bones").entrySet()) {
                var turns = bone.getValue().getAsJsonArray();
                for (int at : new int[]{0, turns.size() - 1}) {
                    var q = turns.get(at).getAsJsonArray();
                    var turn = new Quaternionf(q.get(0).getAsFloat(), q.get(1).getAsFloat(), q.get(2).getAsFloat(), q.get(3).getAsFloat());
                    check(Math.abs(turn.w) > .999F, "Starts and ends at rest: " + file + " " + bone.getKey());
                }
            }
        } catch (java.io.IOException e) { throw new AssertionError(file, e); }
    }

    /** The straight legs of a zombie touch the floor and do not go through it, except while something lifts it. */
    private static void stands(ShockClip clip, String file, int lands) {
        for (int tick = 0; tick <= clip.ticks(); tick++) {
            float[] low = {Float.NEGATIVE_INFINITY};
            for (int side : new int[]{-1, 1}) {
                var move = clip.move(tick, false, new Vector3f());
                var pose = new Matrix4f().translate(move.x, move.y + clip.pivot(), move.z).rotate(clip.turn(tick, false, new Quaternionf()))
                        .translate(side * 1.9F, 12 - clip.pivot(), 0).rotate(clip.bone(side < 0 ? "leg_r" : "leg_l", tick, false, new Quaternionf()));
                ShockFloor.corners(pose, -2, 0, -2, 2, 12, 2, corner -> low[0] = Math.max(low[0], corner.y));
            }
            check(low[0] < 24.1F && (tick < lands || low[0] > 23.5F), "Feet on the floor: " + file + " at " + tick + " reaches " + low[0]);
        }
    }

    private static void expect(ShockBody.Build build, List<String> names) {
        check(ShockBody.build(names, false) == build, "Body of " + names + " is " + ShockBody.build(names, false));
    }

    private static void check(boolean condition, String message) { if (!condition) { throw new AssertionError(message); } }
}
