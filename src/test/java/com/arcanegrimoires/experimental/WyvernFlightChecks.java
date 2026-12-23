package com.arcanegrimoires.experimental;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.phys.Vec3;

public final class WyvernFlightChecks {
    private static final Vec3 FORWARD = new Vec3(0, 0, 1);

    private WyvernFlightChecks() {}

    public static void verify() {
        Vec3 straight = sustained(Vec3.ZERO, 0, 0, FORWARD, true, false);
        check(straight.z > .7 && Math.abs(straight.x) < .001, "Held W reaches a stable forward speed");
        Vec3 turn = WyvernFlightMotion.steer(straight, 90, 0, FORWARD, true, false, false, 0);
        check(turn.x < -.25 && turn.z > .2 && turn.z < straight.z, "Mouse turns immediately with continuous momentum");
        Vec3 turned = sustained(straight, 90, 0, FORWARD, true, false);
        check(turned.x < -.7 && Math.abs(turned.z) < .01, "Held W follows the new mouse direction");

        Vec3 climb = sustained(Vec3.ZERO, 0, -45, FORWARD, true, false);
        Vec3 descent = sustained(climb, 0, 45, FORWARD, true, false);
        check(climb.y > .4 && descent.y < -.5, "Mouse pitch controls ascending and descending while holding W");
        Vec3 dive = sustained(Vec3.ZERO, 0, 70, FORWARD, true, true);
        check(dive.y < -1.35 && dive.length() <= 1.50 + .001, "Boosted steep dive is fast and bounded");
        Vec3 drifting = sustained(Vec3.ZERO, 0, 35, Vec3.ZERO, true, false);
        check(drifting.z > .2 && drifting.y < -.1, "Looking down without W enters a gradual glide");
        Vec3 hovering = sustained(Vec3.ZERO, 0, 0, Vec3.ZERO, true, false);
        check(Math.abs(hovering.z) < .001 && hovering.y < 0, "Neutral view and released W stop forward acceleration");
        check(sustained(Vec3.ZERO, 0, 0, new Vec3(1, 0, 0), true, false).x > .4, "A strafes to rider's left");
        check(sustained(Vec3.ZERO, 0, 0, new Vec3(-1, 0, 0), true, false).x < -.4, "D strafes to rider's right");
        check(sustained(Vec3.ZERO, 0, 0, new Vec3(0, 0, -1), true, false).z < -.25, "S reverses smoothly");
        check(sustained(Vec3.ZERO, 0, 0, new Vec3(1, 0, 1), true, false).length() <= straight.length() + .001,
                "Diagonal input respects the normal speed limit");

        Vec3 boosted = sustained(Vec3.ZERO, 0, 0, FORWARD, true, true);
        Vec3 braking = WyvernFlightMotion.steer(boosted, 0, 0, FORWARD, true, false, false, 0);
        check(boosted.z > 1.16 && boosted.z > straight.z && braking.z < boosted.z && braking.z > straight.z,
                "Ctrl accelerates and releasing it decelerates without a speed snap");
        Vec3 level = WyvernFlightMotion.steer(descent, 0, 0, FORWARD, true, false, false, 0);
        check(level.y > descent.y && level.z > descent.z, "Levelling out redirects the descent into flight");
        for (int angle = -88; angle <= 88; angle += 4) {
            for (boolean saddle : new boolean[]{false,true}) {
                Vec3 velocity = sustained(Vec3.ZERO, 60, angle, FORWARD, saddle, true);
                check(velocity.length() <= (saddle ? 1.501 : 1.161), "Maximum dive speed");
                check(Math.abs(angle) < 4 || velocity.y * angle < 0, "Flight follows the rider's vertical aim");
            }
        }
        Vec3 rough = WyvernFlightMotion.steer(Vec3.ZERO, 0, 0, FORWARD, false, false, false, 0);
        Vec3 precise = WyvernFlightMotion.steer(Vec3.ZERO, 0, 0, FORWARD, true, false, false, 0);
        check(rough.z > 0 && rough.z < precise.z, "Unsaddled flight has more inertia");

        var flap = WyvernFlightMotion.Style.FLAP;
        var glide = WyvernFlightMotion.Style.GLIDE;
        var diveStyle = WyvernFlightMotion.Style.DIVE;
        check(WyvernFlightMotion.style(flap, 20, 1, false, false, -.2) == glide, "Descending enters glide");
        check(WyvernFlightMotion.style(glide, 10, 1, false, false, -.1) == glide, "Glide hysteresis holds near its entry angle");
        check(WyvernFlightMotion.style(glide, 48, 1, false, false, -.4) == diveStyle, "Steep descent enters dive");
        check(WyvernFlightMotion.style(diveStyle, 36, 1, false, false, -.4) == diveStyle, "Dive hysteresis holds near its entry angle");
        check(WyvernFlightMotion.style(diveStyle, -20, 1, false, false, .1) == flap, "Pulling up resumes flapping immediately");
        check(WyvernFlightMotion.style(flap, 7, 1, true, false, -.05) == glide, "Boost supports shallow glide");
        checkDiveRecovery();
        checkFlocks();
        checkAnimations();
        checkRiding();
        WyvernBreathChecks.verify();
        System.out.println("Verificados los controles, picada, planeo, variantes y grupos de Wyverns.");
    }

    private static void checkDiveRecovery() {
        for (boolean saddled : new boolean[]{true, false}) {
            for (boolean boost : new boolean[]{true, false}) {
                double energy = 0;
                Vec3 velocity = Vec3.ZERO;
                Vec3 cruise = sustained(Vec3.ZERO, 0, 0, FORWARD, saddled, boost);
                for (int tick = 0; tick < 40; tick++) {
                    velocity = WyvernFlightMotion.steer(velocity, 0, 80, FORWARD, saddled, boost, false, 0, energy);
                    energy = WyvernFlightMotion.diveEnergy(energy, velocity.y, 80, 1, false, false);
                    check(velocity.length() < 1.901, "Charged dive remains bounded");
                }
                check(energy == 1 && -velocity.y > cruise.z * 1.45, "Altitude lost builds dive speed");
                for (int tick = 1; tick <= 55; tick++) {
                    velocity = WyvernFlightMotion.steer(velocity, 0, 0, FORWARD, saddled, boost, false, 0, energy);
                    energy = WyvernFlightMotion.diveEnergy(energy, velocity.y, 0, 1, false, false);
                    if (tick == 6) {
                        check(velocity.z > cruise.z + .1 && Math.abs(velocity.y) < .09, "Pull-out carries speed");
                        var style = WyvernFlightMotion.glideOut(WyvernFlightMotion.Style.FLAP, 0, 1, false,
                                velocity.z, saddled, boost);
                        check(style == WyvernFlightMotion.Style.GLIDE, "Open wings before beating again");
                    }
                }
                check(energy == 0 && velocity.distanceTo(cruise) < .015, "Return to steady flight");
            }
        }
        check(WyvernFlightMotion.diveEnergy(0, 0, 80, 1, false, false) == 0, "No charge on the ground");
        check(WyvernFlightMotion.diveEnergy(1, -1, 80, 1, false, true) == 0, "Collision cancels momentum");
    }

    private static JsonObject asset(String file) {
        try (var stream = WyvernFlightChecks.class.getResourceAsStream("/assets/arcane_grimoires/" + file)) {
            check(stream != null, "Missing " + file);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new AssertionError(file, e);
        }
    }

    private static void checkAnimations() {
        var skeleton = asset("geo/wyvern.geo.json").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
        var names = new HashSet<String>();
        skeleton.getAsJsonArray("bones").forEach(bone -> names.add(bone.getAsJsonObject().get("name").getAsString()));
        var animations = asset("animations/wyvern.animation.json").getAsJsonObject("animations");
        var loops = Set.of("idle", "walk", "run", "hover", "glide", "flight", "brake", "rider_dive");
        for (String name : Set.of("idle", "idle_watch", "idle_scent", "idle_stretch", "walk", "run",
                "takeoff", "flight", "glide", "hover", "brake", "land", "bite", "storm_breath", "tail_sweep",
                "roar", "death", "rider_dive", "dive_strike")) {
            var clip = animations.getAsJsonObject("animation.wyvern." + name);
            check(clip != null && clip.get("animation_length").getAsFloat() > 0, "Missing animation " + name);
            boolean loop = loops.contains(name);
            check(clip.get("loop").getAsBoolean() == loop, "Loop mode " + name);
            var bones = clip.getAsJsonObject("bones");
            check(names.containsAll(bones.keySet()), "Unknown bones in " + name);
            for (var bone : bones.entrySet()) {
                for (var track : bone.getValue().getAsJsonObject().entrySet()) {
                    var frames = track.getValue().getAsJsonObject().entrySet();
                    var first = frames.iterator().next().getValue();
                    var last = first;
                    double time = -1;
                    for (var key : frames) {
                        double next = Double.parseDouble(key.getKey());
                        check(next > time && next <= clip.get("animation_length").getAsDouble() + .001, "Timing " + name);
                        time = next;
                        last = key.getValue();
                        var vector = last.getAsJsonObject().getAsJsonArray("vector");
                        check(vector.size() == 3, "Vector " + name);
                        vector.forEach(x -> check(Double.isFinite(x.getAsDouble()), "Non-finite value " + name));
                    }
                    if (loop) check(first.equals(last), "Loop seam " + name + "/" + bone.getKey());
                }
            }
        }
        System.out.println("Verificados los huesos, tiempos y bucles de las 19 animaciones del Wyvern.");
    }

    private static void checkRiding() {
        check(WyvernRiding.climbPitch(.7F, .1F) > 48, "Steep ascent raises the torso");
        check(WyvernRiding.climbPitch(-.7F, .1F) == 0, "No ascent overlay in dives");
        check(WyvernRiding.aim(0, 65).y < -.89 && WyvernRiding.aim(0, -45).y > .69, "Mounted attack direction");
        for (var attack : WyvernRiding.Attack.values()) {
            long start = attack.start(9876543);
            check(WyvernRiding.Attack.from(start) == attack && WyvernRiding.Attack.age(start, 9876543 + attack.hit) == attack.hit,
                    "Mounted attack and impact time");
            check(attack.cooldown >= attack.duration, "No attack overlap");
        }
        for (var variant : WyvernVariant.values()) {
            for (int i = -85; i <= 85; i++) {
                float pitch = (float) Math.toRadians(i), yaw = .25F * (float) Math.sin(i), roll = .43F * (float) Math.cos(i);
                float y = 2.4F * (float) Math.sin(i * .5F);
                var offset = WyvernRiding.seatOffset(0, 18, 1, .3F, y, -.6F, pitch, yaw, roll);
                var saddle = new org.joml.Matrix4f().translation(offset.mul(16))
                        .translate(-.3F, y, -.6F).translate(0, 18, 1).rotateZYX(roll, yaw, pitch)
                        .translate(0, -18, -1).transformPosition(new org.joml.Vector3f(0, 28.2F, 8.5F));
                check(saddle.distance(0, 28.2F, 8.5F) * variant.scale < .0001F, "Mounted seat drift");
            }
        }
    }

    private static void checkFlocks() {
        var random = net.minecraft.util.RandomSource.create(77L);
        var sizes = new java.util.HashSet<Integer>();
        for (int i = 0; i < 1000; i++) {
            var group = WyvernVariant.flock(random);
            check(group.length >= 2 && group.length <= 4, "Pack size");
            sizes.add(group.length);
            check(java.util.Set.of(group).size() == group.length, "Unique colours per pack");
        }
        check(sizes.size() == 3, "All pack sizes possible");
        check(WyvernVariant.fromId("") == WyvernVariant.ASH, "Legacy mount keeps original appearance");
        for (var variant : WyvernVariant.values())
            check(WyvernVariant.fromId(variant.id) == variant, "Variant save round-trip");
    }

    private static Vec3 sustained(Vec3 velocity, float yaw, float pitch, Vec3 input, boolean saddled, boolean boost) {
        for (int tick = 0; tick < 30; tick++) {
            velocity = WyvernFlightMotion.steer(velocity, yaw, pitch, input, saddled, boost, false, 0);
        }
        return velocity;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
