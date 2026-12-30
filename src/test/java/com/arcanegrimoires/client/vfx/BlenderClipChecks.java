package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.magic.GravityWell;
import com.arcanegrimoires.magic.Imbue;
import com.arcanegrimoires.magic.Plunge;
import com.arcanegrimoires.magic.RaisedGround;
import com.arcanegrimoires.magic.Weight;
import com.arcanegrimoires.magic.StoneOrbit;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;

/** The animations exported from Blender, so that a bad export fails here and not in the middle of a game. */
public final class BlenderClipChecks {
    /** Pixels or radians that nobody notices when an animation starts again. */
    private static final float SMALL = .03F;
    /** Each one with a renderer that asks for it by name. */
    private static final List<String> OWN = List.of("goblin", "mago_corrupto", "saber", "saber_desarmada", "gnome_engineer", "skeleton_gladiator", "horned_yeti", "wyvern");

    private BlenderClipChecks() {}

    public static void verify() {
        require(Weight.COLLAPSE > 5 && Weight.COLLAPSE < Weight.KNEEL && Weight.KNEEL < Weight.HEAVY, "first it gives in, then it is held, then it gets up but heavy");
        var index = read("weight/index");
        require(index.size() > 80, "every model of the game has its fall");
        var clips = new HashMap<String, BlenderClip>();
        index.asMap().forEach((model, name) -> clips.computeIfAbsent(name.getAsString(), key -> new BlenderClip(read("weight/" + key))));
        OWN.forEach(name -> clips.computeIfAbsent(name, key -> new BlenderClip(read("weight/" + key))));
        clips.forEach((name, clip) -> {
            require(clip.mark("cae") == 0 && clip.mark("cae") < clip.mark("aguanta") && clip.mark("aguanta") < clip.mark("se levanta")
                    && clip.mark("se levanta") < clip.mark("fin"), name + " has its marks in order");
            same(name, clip, 0, clip.mark("fin"));
            same(name, clip, clip.mark("aguanta"), clip.mark("se levanta"));
            float most = 0;
            for (var track : clip.parts().values()) {
                for (int i = 0; i < BlenderClip.CHANNELS; i++) { most = Math.max(most, Math.abs(track.at(i, clip.mark("aguanta")) - track.at(i, 0))); }
            }
            require(most > .2F, name + " shows the weight");
        });

        OWN.forEach(name -> attached(name, clips.get(name)));

        var flight = new BlenderClip(read("flight/vuelo"));
        for (var name : List.of("root", "hips", "right_block", "left_block", "body", "head", "right_leg", "left_leg", "right_arm", "left_arm")) {
            require(flight.part(name) != null, "the flight moves " + name);
        }
        for (var loop : List.of("quieto", "avanza", "retrocede", "costado", "sube", "baja", "tiembla", "cae", "desciende")) {
            require(flight.mark(loop + " fin") > flight.mark(loop), loop + " lasts");
            same(loop, flight, flight.mark(loop), flight.mark(loop + " fin"));
        }
        for (var leg : List.of("right_leg", "left_leg")) { require(flight.part(leg).knee() > 0, leg + " has a knee"); }

        var orbit = new BlenderClip(read("orbit/orbita"));
        for (var name : List.of("hips", "body", "head", "right_leg", "left_leg", "right_arm", "left_arm", "ring")) { require(orbit.part(name) != null, "the orbit moves " + name); }
        for (int i = 0; i < StoneOrbit.STONES; i++) {
            var stone = orbit.part("stone_" + i);
            require(stone != null && stone.at(BlenderClip.Y, 0) / 16 < -StoneOrbit.HEIGHT - .15F, "stone " + i + " starts under the ground");
            for (var loop : List.of("gira", "tiembla")) {
                float[] first = new float[BlenderClip.CHANNELS], last = new float[BlenderClip.CHANNELS];
                stone.sample(orbit.mark(loop), first);
                stone.sample(orbit.mark(loop + " fin"), last);
                BlenderClip.nearest(last, first[BlenderClip.RX], first[BlenderClip.RY], first[BlenderClip.RZ]);
                for (int k = 0; k < BlenderClip.CHANNELS; k++) { require(Math.abs(first[k] - last[k]) < .1F, "stone " + i + " jumps when " + loop + " repeats"); }
            }
        }
        require(orbit.mark("arranca fin") - orbit.mark("arranca") == StoneOrbit.RISE, "the stones take as long to rise as the game expects");
        require(Math.abs(-orbit.part("ring").at(BlenderClip.RY, orbit.mark("arranca fin")) - StoneOrbit.turned(StoneOrbit.RISE)) < .02, "the ring has turned as much as the game expects");
        for (var leg : List.of("right_leg", "left_leg")) { require(orbit.part(leg).knee() > 0, leg + " has a knee"); }

        var rise = new BlenderClip(read("inversion/inversion"));
        for (var name : List.of("hips", "body", "head", "right_leg", "left_leg", "right_arm", "left_arm", "island")) { require(rise.part(name) != null, "the raised ground moves " + name); }
        for (var name : RiseView.TRACKS) { require(rise.part(name) != null, "the raised ground has " + name); }
        for (int i = 0; i < RiseView.KINDS; i++) { require(rise.part("shard_" + i) != null, "there is a splinter " + i); }
        require(rise.mark("levanta fin") - rise.mark("levanta") == RaisedGround.RAISED && rise.mark("sostiene fin") - rise.mark("sostiene") == 20
                && RaisedGround.HELD % 20 == 0 && rise.mark("tira fin") - rise.mark("tira") == RaisedGround.STILL, "the ground takes as long as the game expects");
        same("sostiene", rise, rise.mark("sostiene"), rise.mark("sostiene fin"));
        same("sostiene", rise, rise.mark("levanta fin"), rise.mark("sostiene"));
        same("tira", rise, rise.mark("sostiene fin"), rise.mark("tira"));
        for (int age = 0; age <= RaisedGround.FALL + RaisedGround.STILL; age++) {
            double drawn = rise.part("island").at(BlenderClip.Y, RiseView.frame(rise, age, RaisedGround.FALL)) / 16 / RaisedGround.LIFT;
            require(Math.abs(drawn - RaisedGround.height(age, RaisedGround.FALL)) < .01, "on tick " + age + " the ground is where the game expects, not at " + drawn);
        }
        // The real ground is seen before and after, so nothing can be out of its place.
        for (var name : RiseView.TRACKS) {
            for (int frame : new int[]{rise.mark("levanta"), rise.mark("tira fin")}) {
                for (int i = 0; i <= BlenderClip.RZ; i++) { require(Math.abs(rise.part(name).at(i, frame)) < SMALL, name + " starts and ends where it was"); }
            }
        }
        require(RaisedGround.height(3, 1000) == 0 && RaisedGround.height(RaisedGround.UP, 1000) == 1 && RaisedGround.height(12 + RaisedGround.IMPACT, 12) == 0
                && Math.abs(RaisedGround.height(12, 12) - RaisedGround.height(12, 1000)) < 1E-9, "it can be told to come down at any moment");

        plunge();
        planet();
        well();
        saber();

        var places = StoneOrbit.places();
        int left = (1 << StoneOrbit.STONES) - 1;
        for (int gone : new int[]{2, 5, 0, 3}) {
            left &= ~(1 << gone);
            StoneOrbit.spread(places, left);
            int count = Integer.bitCount(left);
            for (int i = 0; i < StoneOrbit.STONES; i++) {
                if ((left >> i & 1) == 0) { continue; }
                double closest = Math.TAU;
                for (int k = 0; k < StoneOrbit.STONES; k++) {
                    if (k != i && (left >> k & 1) != 0) { closest = Math.min(closest, Math.abs(Math.IEEEremainder(places[i] - places[k], Math.TAU))); }
                }
                require(Math.abs(closest - Math.TAU / count) < 1E-6, count + " stones share out the ring");
            }
        }
    }

    /** The blocks that are crushed into a point, and the zone that it opens. */
    private static void well() {
        var clip = new BlenderClip(read("singularity/singularidad"));
        for (var name : List.of("hips", "body", "head", "right_leg", "left_leg", "right_arm", "left_arm", "core", "disc")) { require(clip.part(name) != null, "the singularity moves " + name); }
        require(clip.mark("arranca fin") - clip.mark("arranca") == WellView.RISE && WellView.CRUSHED < GravityWell.OPEN && GravityWell.OPEN < WellView.RISE, "the zone opens once the point is ready");
        for (int i = 0; i < WellView.STONES; i++) {
            var stone = clip.part("stone_" + i);
            require(stone != null && stone.at(BlenderClip.Y, 0) / 16 < -.2F, "block " + i + " starts under the ground");
            require(stone.at(BlenderClip.SX, WellView.CRUSHED) < .05F, "block " + i + " is crushed when the game stops drawing it");
        }
        var core = clip.part("core");
        for (var loop : List.of("flota", "tiembla", "hunde")) {
            for (int i = 0; i < 3; i++) { require(Math.abs(core.at(i, clip.mark(loop)) - core.at(i, clip.mark(loop + " fin"))) < .1F, "the point jumps when " + loop + " ends"); }
        }
        require(core.at(BlenderClip.SX, clip.mark("apaga fin")) < .05F, "nothing is left of the point");
        for (double radius : new double[]{GravityWell.RADIUS, GravityWell.HEAVY}) {
            require(GravityWell.reach(GravityWell.OPEN, radius) == 0 && GravityWell.reach(GravityWell.OPEN + GravityWell.SPREAD, radius) == radius, "the zone opens from the caster outwards");
        }
        var middle = new Vec3(0, 1, 0);
        require(Math.abs(GravityWell.entry(new Vec3(9, 1, 0), new Vec3(-9, 1, 0), middle, 6) - 1 / 6.) < 1E-9, "what crosses the whole zone in one tick is caught at the edge");
        require(GravityWell.entry(new Vec3(3, 1, 0), new Vec3(9, 1, 0), middle, 6) == 0, "what is already inside is caught at once");
        require(GravityWell.entry(new Vec3(9, 1, 0), new Vec3(12, 1, 0), middle, 6) > 1 && GravityWell.entry(new Vec3(9, 1, 7), new Vec3(-9, 1, 7), middle, 6) > 1
                && GravityWell.entry(new Vec3(12, 1, 0), new Vec3(9, 1, 0), middle, 6) > 1, "what goes away, passes by or is still far is left alone");
    }

    /** Everything that Saber does in her duel. The game takes the time of each blow from these files. */
    private static void saber() {
        var marks = java.util.Map.of(
                "combo", List.of("corte 1", "corte 2", "corte 3", "encadena"), "estocada", List.of("sale", "llega", "encadena"),
                "martillo", List.of("suelta", "encadena"), "avalon", List.of("aparece", "abre"), "quiebra", List.of("cae", "levanta"),
                "excalibur", List.of("alza", "fija", "suelta", "termina"), "llegada", List.of("levanta", "ojos", "guardia"),
                "derrota", List.of("rodilla", "alza", "disuelve"), "esquiva", List.of("salta", "cae"), "vaina_abre", List.of("abre"));
        var bones = new java.util.HashSet<String>();
        read("geo/saber.geo").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones")
                .forEach(bone -> bones.add(bone.getAsJsonObject().get("name").getAsString()));
        for (var name : SaberRig.clips()) {
            var clip = new BlenderClip(read("saber/" + name));
            var game = com.arcanegrimoires.boss.SaberClip.of(name);
            require(game.ticks() == clip.mark("fin"), name + " lasts the same for the game and for who sees it");
            int before = 0;
            for (var mark : marks.getOrDefault(name, List.of())) {
                require(game.mark(mark) > before && game.mark(mark) < game.ticks(), name + " has its marks in order: " + mark);
                before = game.mark(mark);
            }
            clip.parts().keySet().forEach(part -> require(bones.contains(part) || part.equals("avance"), name + " moves " + part + ", which the model does not have"));
            boolean plates = name.startsWith("vaina");
            clip.parts().keySet().forEach(part -> require(part.startsWith(SaberRig.PLATE) == plates, name + " moves " + part + ", which is of the other animation"));
            if (plates) { for (int i = 0; i < 10; i++) { require(clip.part(SaberRig.PLATE + i) != null, name + " moves the plate " + i); } }
            else { attached("saber", clip, 1); }
            for (float tick = 0; tick <= game.ticks(); tick += .25F) {
                float drawn = clip.part("avance") == null ? 0 : clip.part("avance").at(BlenderClip.Z, tick) / 16;
                require(Math.abs(game.ahead(tick) - drawn) < 1E-3, name + " takes her as far as it is drawn");
            }
        }
        for (var loop : List.of("guardia", "reposo", "avanza", "costado", "corre", "vaina")) {
            var clip = new BlenderClip(read("saber/" + loop));
            same(loop, clip, 0, clip.mark("fin"));
        }
        for (var walk : List.of("avanza", "costado", "corre")) { require(new BlenderClip(read("saber/" + walk)).mark("zancada") > 0, walk + " says how long its stride is"); }
        // The guard is where everything starts and ends, so no attack begins with a jump.
        var guard = new BlenderClip(read("saber/guardia"));
        for (var name : List.of("combo", "estocada", "martillo", "excalibur", "avalon", "quiebra", "esquiva")) {
            var clip = new BlenderClip(read("saber/" + name));
            for (var part : List.of("torso", "head", "right-arm", "left-arm", "right-leg", "left-leg", "excalibur")) {
                float[] still = new float[BlenderClip.CHANNELS], pose = new float[BlenderClip.CHANNELS];
                for (int frame : new int[]{0, clip.mark("fin")}) {
                    guard.part(part).sample(0, still);
                    clip.part(part).sample(frame, pose);
                    BlenderClip.nearest(pose, still[BlenderClip.RX], still[BlenderClip.RY], still[BlenderClip.RZ]);
                    for (int i = BlenderClip.RX; i <= BlenderClip.RZ; i++) { require(Math.abs(pose[i] - still[i]) < .2F, name + ": " + part + " is not in guard on frame " + frame); }
                }
            }
        }
    }

    /** Every body against the wall, and the caster and the ground that stands up. */
    private static void plunge() {
        var index = read("plunge/index");
        require(index.keySet().equals(read("weight/index").keySet()), "whoever can be weighed down can fall sideways too");
        var clips = new HashMap<String, BlenderClip>();
        index.asMap().forEach((model, name) -> clips.computeIfAbsent(name.getAsString(), key -> new BlenderClip(read("plunge/" + key))));
        OWN.forEach(name -> clips.computeIfAbsent(name, key -> new BlenderClip(read("plunge/" + key))));
        clips.forEach((name, clip) -> {
            same(name, clip, clip.mark("vuela"), clip.mark("vuela fin"));
            for (var side : List.of("frente", "espalda")) {
                if (side.equals("espalda") && !clip.has("espalda choca")) { continue; }
                int hit = clip.mark(side + " choca"), hold = clip.mark(side + " aguanta"), rise = clip.mark(side + " suelta");
                require(hit < hold && rise - hold == 4 * Plunge.BEAT && rise + PlungeView.STAND_UP <= clip.mark("fin"), name + " moves with every beat of the weight");
                // The ones on their feet do it as in Pulso de Peso, and the others need the last frame to land.
                same(name, clip, hold, clip.has("espalda choca") ? rise - 1 : rise);
                same(name, clip, 0, rise + PlungeView.STAND_UP);
            }
        });
        OWN.forEach(name -> attached(name, clips.get(name)));
        require(clips.get("saber").parts().containsKey("excalibur") && clips.get("saber").has("espalda choca"), "Saber is crushed like everyone else, with her sword");

        var cast = new BlenderClip(read("plunge/plunge"));
        require(cast.mark("levanta fin") - cast.mark("levanta") == Plunge.STAND, "the ground stands up as fast as the game expects");
        for (var name : List.of("levanta", "baja")) { require(cast.mark(name + " fin") > cast.mark(name), name + " lasts"); }
        same("aguanta", cast, cast.mark("aguanta"), cast.mark("aguanta fin"));
        for (var way : List.of("lanza", "alza", "hunde")) {
            int hold = cast.mark("aprieta " + way), over = cast.mark("aprieta " + way + " fin");
            same(way, cast, cast.mark(way + " fin"), hold);
            same(way, cast, hold, over);
            same(way, cast, over, cast.mark("suelta " + way));
        }
        require(cast.part("slab") != null, "the ground has a hinge");
        for (int row = 0; row < PlungeView.ROWS; row++) {
            for (var side : List.of("l", "m", "r")) {
                var track = cast.part("r" + row + "_" + side);
                require(track != null, "there is a piece of ground " + row + side);
                for (int i = 0; i <= BlenderClip.RZ; i++) {
                    require(Math.abs(track.at(i, cast.mark("levanta"))) < SMALL && Math.abs(track.at(i, cast.mark("baja fin"))) < SMALL, "the ground starts and ends where it was");
                }
            }
        }
        for (float pull : new float[]{1, Plunge.HEAVY}) {
            for (float far : new float[]{.2F, 3, 9, 18}) {
                var body = new Plunge.Body(0, Vec3.ZERO, new Vec3(0, 0, 1), far, Direction.SOUTH, 0, new float[]{0, .5F, .5F}, .6F, 1.8F, pull);
                require(body.along(Plunge.YANK) == 0 && body.along(body.hit() - 2) < far && Math.abs(body.along(body.hit()) - far) < 1E-4 && Math.abs(body.place(999).z - far) < 1E-4, "it hits when it gets there");
            }
        }
    }

    /** The fist that is pulled out of the ground, the blow and how the enemy goes in and out. */
    private static List<ForceView.Piece> gauntlet() {
        try (var reader = new java.io.InputStreamReader(BlenderClipChecks.class.getResourceAsStream("/assets/arcane_grimoires/planet/guantelete.json"), java.nio.charset.StandardCharsets.UTF_8)) { return ForceView.read(reader); }
        catch (java.io.IOException broken) { throw new java.io.UncheckedIOException(broken); }
    }

    private static void planet() {
        var clip = new BlenderClip(read("planet/planetario"));
        for (var name : List.of("root", "hips", "body", "head", "right_leg", "left_leg", "right_arm", "left_arm", "victim", "camera", "aim")) { require(clip.part(name) != null, "the blow moves " + name); }
        require(clip.mark("golpe fin") - clip.mark("golpe") == Imbue.SCENE && clip.mark("golpe bajo fin") - clip.mark("golpe bajo") == Imbue.SCENE, "the scene lasts what the game expects");
        for (var name : List.of("body", "right_arm", "left_leg")) {
            for (int i = 0; i <= BlenderClip.RZ; i++) { require(Math.abs(clip.part(name).at(i, clip.mark("imbuye")) - clip.part(name).at(i, clip.mark("imbuye fin"))) < 4 * SMALL, "the caster ends as it began: " + name); }
        }
        var gauntlet = gauntlet();
        require(gauntlet.stream().allMatch(piece -> piece.corners().length > 0 && piece.corners().length % (3 * ForceView.Piece.SIZE) == 0), "the gauntlet is made of triangles");
        require(gauntlet.stream().allMatch(piece -> ForceView.CLOSING.containsKey(piece.from()) && piece.from() < Imbue.TAKE), "every piece closes when the game says, before the first blow");
        var root = clip.part("root");
        for (var way : List.of("golpe", "golpe bajo")) {
            int first = clip.mark(way), blow = first + Imbue.BLOW;
            float most = 0;
            for (int i = 0; i <= Imbue.BLOW; i++) { most = Math.max(most, root.at(BlenderClip.Y, first + i)); }
            require(most > 24 && Math.abs(root.at(BlenderClip.Z, first)) < SMALL && Math.abs(root.at(BlenderClip.Z, first + Imbue.SCENE)) < SMALL && Math.abs(root.at(BlenderClip.Y, first + Imbue.SCENE)) < SMALL,
                    "the caster jumps and comes back to where it was");
            require(root.at(BlenderClip.Y, blow) < most, "the blow comes down");
        }
        var victim = clip.part("victim");
        int nail = clip.mark("clavado"), over = clip.mark("clavado fin");
        require(Math.abs(victim.at(BlenderClip.Y, nail)) < SMALL && Math.abs(victim.at(BlenderClip.Y, over)) < SMALL, "the enemy goes in and out");
        for (int i = 5; i < Imbue.NAILED - 10; i++) { require(Math.abs(victim.at(BlenderClip.Y, nail + i) + 16) < 2.5F, "the enemy is a block into the ground"); }
    }

    /** Bones turn around their joints. Only what hangs straight from the root may move away, like a skirt that stays on the ground. */
    private static void attached(String name, BlenderClip clip) { attached(name, clip, .5F); }

    private static void attached(String name, BlenderClip clip, float most) {
        var parents = new HashMap<String, String>();
        read("geo/" + name.replace("_desarmada", "") + ".geo").getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject().getAsJsonArray("bones").forEach(bone -> {
            var parent = bone.getAsJsonObject().get("parent");
            if (parent != null) { parents.put(bone.getAsJsonObject().get("name").getAsString(), parent.getAsString()); }
        });
        clip.parts().forEach((part, track) -> {
            if (!parents.containsKey(parents.get(part))) { return; }
            for (int frame = 0; frame <= clip.mark("fin"); frame++) {
                for (int i = BlenderClip.X; i <= BlenderClip.Z; i++) {
                    float gap = Math.abs(track.at(i, frame));
                    require(gap < most, name + ": " + part + " comes off " + parents.get(part) + " by " + gap + " on frame " + frame);
                }
            }
        });
    }

    private static void same(String name, BlenderClip clip, int first, int second) {
        clip.parts().forEach((part, track) -> {
            var start = new float[BlenderClip.CHANNELS];
            var end = new float[BlenderClip.CHANNELS];
            track.sample(first, start);
            track.sample(second, end);
            BlenderClip.nearest(end, start[BlenderClip.RX], start[BlenderClip.RY], start[BlenderClip.RZ]);
            for (int i = 0; i < BlenderClip.CHANNELS; i++) {
                float jump = Math.abs(start[i] - end[i]);
                require(jump < (i < BlenderClip.RX ? 4 : 1) * SMALL, name + ": " + part + " jumps " + jump + " on channel " + i + " between " + first + " and " + second);
            }
        });
    }

    private static JsonObject read(String path) {
        try (var file = BlenderClipChecks.class.getResourceAsStream("/assets/arcane_grimoires/" + path + ".json")) {
            require(file != null, path + " is missing");
            return JsonParser.parseReader(new InputStreamReader(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException broken) {
            throw new AssertionError(path, broken);
        }
    }

    private static void require(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
