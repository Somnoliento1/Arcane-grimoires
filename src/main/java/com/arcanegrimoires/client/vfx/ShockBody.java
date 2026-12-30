package com.arcanegrimoires.client.vfx;

import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Lays a convulsion over a body. A clip only knows roles, like "head" or "arm_r", and how much each one turns compared
 * to the whole; where every part ends up is worked out with the joints of the body itself, so long legs or a flat
 * model, whose parts do not hang from each other, move as well as the rig that was animated.
 */
final class ShockBody {
    /** How a body is built, and with that, which clip it uses. */
    enum Build {
        BIPED("biped", "torso", 12), JOINTED("jointed", "torso", 12), RESIST("resist", "torso", 12), HEAVY("heavy", "torso", 12),
        QUADRUPED("quadruped", "body", 12), CREEPER("creeper", "torso", 6), SPIDER("spider", "body", 9), WINGED("winged", "body", 0),
        SWIMMER("swimmer", "body", 0), BLOB("blob", "body", 0);

        final String clip, trunk;
        /** Height of the hips in the rig that was animated, or 0 if the body does not stand on its legs. */
        final float hips;

        Build(String clip, String trunk, float hips) {
            this.clip = clip;
            this.trunk = trunk;
            this.hips = hips;
        }

        boolean upright() { return trunk.equals("torso"); }
    }

    /** One part of a model, in pixels and with y going down. */
    interface Joint {
        String name();
        /** Its position in the list, before this one, or -1. */
        int parent();
        /** Right is negative, as in vanilla models. */
        float side();
        void read(Quaternionf current, Quaternionf rest, Vector3f position);
        void write(Quaternionf turn, Vector3f position);
    }

    private static final class Node {
        final Joint joint;
        final int parent;
        String role;
        /** Another part before it with the same role, to which it is stuck. */
        int leader = -1;
        final Quaternionf current = new Quaternionf(), rest = new Quaternionf(), base = new Quaternionf(), turn = new Quaternionf();
        final Vector3f at = new Vector3f(), pivot = new Vector3f(), moved = new Vector3f();

        Node(Joint joint, int parent) {
            this.joint = joint;
            this.parent = parent;
        }
    }

    final Build build;
    private final List<Node> nodes = new ArrayList<>();
    private final Map<String, Node> leaders = new HashMap<>();
    private final Vector3f centre = new Vector3f(), point = new Vector3f();
    private final Quaternionf delta = new Quaternionf(), spare = new Quaternionf();
    private boolean measured;
    /** Legs of this body compared to those of the rig. */
    private float size = 1;

    ShockBody(List<? extends Joint> joints, boolean strong, boolean creeper) {
        var names = joints.stream().map(joint -> joint.name().toLowerCase(java.util.Locale.ROOT)).toList();
        build = creeper ? Build.CREEPER : build(names, strong);
        for (var joint : joints) { nodes.add(new Node(joint, joint.parent())); }
        for (int i = 0; i < nodes.size(); i++) {
            var node = nodes.get(i);
            node.role = role(names.get(i), side(node), build, names);
            // Of a chain with the same role only the first one turns.
            for (int up = node.parent; up >= 0 && node.role != null; up = nodes.get(up).parent) {
                if (node.role.equals(nodes.get(up).role)) { node.role = null; }
            }
            if (node.role == null) { continue; }
            var leader = leaders.putIfAbsent(node.role, node);
            if (leader != null && !names.get(i).contains("tentacle")) { node.leader = nodes.indexOf(leader); }
        }
    }

    private float side(Node node) {
        for (var up = node; ; up = nodes.get(up.parent)) {
            float side = up.joint.side();
            if (Math.abs(side) > .3F || up.parent < 0) { return side; }
        }
    }

    // ---------------------------------------------------------------- what every part is

    private static final Pattern LEFT = Pattern.compile("(^|[_-])(left|izq|l|i|izquierda)([_-]|$)"), RIGHT = Pattern.compile("(^|[_-])(right|der|dere|r|d)([_-]|$)");

    static Build build(List<String> names, boolean strong) {
        boolean middle = any(names, "middle_(hind|front)_leg"), wings = any(names, "wing"), four = any(names, "hind_leg|haunch|croaking|leg_fl$|leg_bl$"),
                legs = any(names, "leg|pierna|thigh"), arms = any(names, "(^|[_-])arms?|brazo|vine_arm"), elbows = any(names, "antebrazo|forearm|fore_[rl]$|vine_arm");
        if (middle) { return Build.SPIDER; }
        if (four) { return Build.QUADRUPED; }
        if (wings) { return Build.WINGED; }
        if (elbows) { return strong ? Build.RESIST : Build.JOINTED; }
        if (arms || legs || any(names, "ribcage")) { return strong ? Build.HEAVY : Build.BIPED; }
        if (any(names, "fin|segment|tentacle|tail")) { return any(names, "tentacle8") ? Build.BLOB : Build.SWIMMER; }
        return any(names, "head|cabeza") ? Build.WINGED : Build.BLOB;
    }

    private static boolean any(List<String> names, String pattern) {
        var search = Pattern.compile(pattern);
        return names.stream().anyMatch(name -> search.matcher(name).find());
    }

    /** @param x where the part is, for those whose name does not say on which side */
    static String role(String name, float x, Build build, List<String> names) {
        String side = LEFT.matcher(name).find() ? "l" : RIGHT.matcher(name).find() ? "r" : x > 0 ? "l" : "r";
        boolean head = name.matches("(center_|right_|left_|real_)?head[23]?|head_parts|main_head|hat|nose|beak|red_thing|neck|neck_base|cuello|cabeza|(right|left)_ear");
        String leg = name.matches(".*(pierna|leg|thigh|pants|haunch|hind_foot).*") && !name.contains("shin") ? "leg_" + side : null;
        String arm = name.matches("(right|left)[_-](arm|arm2|sleeve)|brazo_.*|vine_arm.*|arm_[rl]") ? "arm_" + side : name.matches("arms") ? "arms" : null;
        switch (build) {
            case BIPED, JOINTED, RESIST, HEAVY -> {
                if (head) { return "head"; }
                if (name.matches("torso|stem_low|ribcage|shoulders|tail|upper_body|jacket|robe")
                        || name.matches("body|cuerpo") && !names.contains("torso")) { return "torso"; }
                if (name.matches("antebrazo.*|.*forearm|fore_[rl]")) { return "forearm_" + side; }
                if (name.matches("femoral.*|espinilla.*|pantorrilla.*|canilla.*|shin_[rl]|.*kneel?")) { return "shin_" + side; }
                return arm != null ? arm : leg;
            }
            case CREEPER -> {
                if (head) { return "head"; }
                if (name.equals("body")) { return "torso"; }
                return leg == null ? null : (name.contains("hind") ? "h" : "f") + side;
            }
            case QUADRUPED -> {
                if (head || name.equals("jaw")) { return "head"; }
                if (name.matches("(upper_)?body|mane|.*_chest")) { return "body"; }
                if (name.matches("tail1?|tail2")) { return "tail"; }
                if (name.matches("leg_[fb][lr]")) { return (name.charAt(4) == 'f' ? "f" : "h") + name.charAt(5); }
                if (arm != null) { return "f" + side; }     // frogs
                return leg == null ? null : (name.matches(".*(hind|haunch|mid_).*") || name.matches("(right|left)_leg") ? "h" : "f") + side;
            }
            case SPIDER -> {
                if (head) { return "head"; }
                if (name.matches("body[01]")) { return "body"; }
                return leg == null ? null : "leg" + (name.contains("middle_front") ? 1 : name.contains("middle") ? 2 : name.contains("front") ? 0 : 3) + "_" + side;
            }
            case WINGED -> {
                if (head) { return "head"; }
                if (name.matches("body|cuerpo|upper_body")) { return "body"; }
                if (name.matches(".*wing.*(tip|fore)")) { return "tip_" + side; }
                if (name.matches("(right|left)_wing(_base)?|wing_[rl]_upper")) { return "wing_" + side; }
                if (name.matches("tail(_base|_1)?")) { return "tail"; }
                return leg;
            }
            case SWIMMER -> {
                if (name.matches("(right|left)(_blue)?_fin|tentacle\\d")) {
                    return "fin_" + (name.startsWith("tentacle") ? (name.charAt(8) - '0') % 2 == 0 ? "r" : "l" : side);
                }
                if (name.matches("segment[01]|layer2")) { return "head"; }
                if (head) { return names.contains("body") ? "head" : "body"; }   // guardians are all head
                if (name.matches("body|body_front|top_fin|segment[23]|layer0")) { return "body"; }
                if (name.matches("tail|tail0|body_back|segment4|tail_fin|layer1")) { return "tail"; }
                return name.matches("tail2|segment[56]") ? "tail2" : null;
            }
            default -> { return null; }
        }
    }

    // ---------------------------------------------------------------- the pose

    /** Height of the hips compared to those of the rig. */
    float size() { return size; }

    /**
     * @param weight how much of the clip is seen over the pose that the body had
     * @param force how far the body lets itself be bent
     * @param root how the whole body turns around the pivot of the clip, and `lift` where that pivot goes; both are null
     *             where the caller moves the body by itself
     */
    void pose(ShockClip clip, float time, boolean mirrored, float weight, float force, Quaternionf root, Vector3f lift) {
        for (var node : nodes) {
            node.joint.read(node.current, node.rest, node.at);
            var up = node.parent < 0 ? null : nodes.get(node.parent);
            // Legs of spiders get their shape from the game's own animation, and nobody else does.
            var own = node.role == null || build == Build.SPIDER ? node.current : node.rest;
            if (up == null) {
                node.base.set(own);
                node.pivot.set(node.at);
            } else {
                up.base.mul(own, node.base);
                up.base.transform(node.at, node.pivot).add(up.pivot);
            }
        }
        measure();
        for (var node : nodes) {
            var up = node.parent < 0 ? null : nodes.get(node.parent);
            if (node.role == null) {
                if (up == null) {
                    node.turn.set(node.base);
                    node.moved.set(node.pivot);
                } else {
                    up.turn.mul(node.current, node.turn);
                    up.turn.transform(node.at, node.moved).add(up.moved);
                }
                continue;
            }
            turn(clip, node.role, time, mirrored, force, delta);
            delta.mul(node.base, node.turn);
            if (node.leader >= 0) {
                var leader = nodes.get(node.leader);
                delta.transform(node.pivot.sub(leader.pivot, node.moved)).add(leader.moved);
            } else {
                carried(clip, node, time, mirrored, force);
            }
        }
        for (int i = nodes.size() - 1; i >= 0; i--) {
            // From the tips to the root, since each one needs the new place of its parent.
            var node = nodes.get(i);
            var up = node.parent < 0 ? null : nodes.get(node.parent);
            if (up != null) {
                node.moved.sub(up.moved);
                up.turn.conjugate(spare).transform(node.moved);
                spare.mul(node.turn, node.turn);
            } else if (root != null) {
                node.moved.y -= clip.pivot();
                root.transform(node.moved).add(lift);
                root.mul(node.turn, node.turn);
            }
            if (node.current.dot(node.turn) < 0) { node.turn.mul(-1); }
            node.joint.write(node.current.slerp(node.turn, weight), node.at.lerp(node.moved, weight));
        }
    }

    private void turn(ShockClip clip, String role, float time, boolean mirrored, float force, Quaternionf into) {
        clip.bone(role, time, mirrored, into);
        if (force < 1) { into.set(spare.identity().slerp(into, force)); }
    }

    /** The place of a part when its trunk, or its tail, has turned. */
    private void carried(ShockClip clip, Node node, float time, boolean mirrored, float force) {
        boolean grounded = build.upright() && (node.role.startsWith("leg_") || node.role.length() == 2);
        node.moved.set(node.pivot);
        if (grounded) { return; }
        var holder = node.role.startsWith("tip_") ? leaders.get("wing" + node.role.substring(3)) : node.role.equals("tail2") ? leaders.get("tail")
                : node.role.startsWith("forearm_") ? leaders.get(node.role.substring(4)) : node.role.startsWith("shin_") ? leaders.get("leg" + node.role.substring(4)) : null;
        var bend = new Quaternionf();
        if (holder != null && holder != node) {
            turn(clip, holder.role, time, mirrored, force, bend);
            bend.transform(node.moved.sub(holder.pivot)).add(holder.moved);
        } else {
            turn(clip, build.trunk, time, mirrored, force, bend);
            bend.transform(node.moved.sub(centre)).add(centre);
        }
    }

    /** Where a cape, or anything drawn with the trunk but not hung from it, has to go. */
    Vector3f trunk(ShockClip clip, float time, boolean mirrored, float force, Quaternionf into) {
        turn(clip, build.trunk, time, mirrored, force, into);
        return centre;
    }

    private void measure() {
        if (measured) { return; }
        measured = true;
        int legs = 0;
        for (var node : nodes) {
            if (node.role != null && node.leader < 0 && (node.role.startsWith("leg") || node.role.matches("[fh][rl]"))) {
                centre.add(node.pivot);
                legs++;
            }
        }
        var trunk = leaders.get(build.trunk);
        if (legs > 0 && build.hips > 0) {
            centre.div(legs).x = 0;
            size = Mth.clamp((24 - centre.y) / build.hips, 0, 8);
        } else if (trunk != null) {
            centre.set(trunk.pivot);
            // Nothing below the waist: it bends, but does not fall.
            size = build.hips > 0 ? 0 : 1;
        } else {
            centre.set(0, 12, 0);
            size = build.hips > 0 ? 0 : 1;
        }
        if (build.upright() && trunk != null && legs > 0) { centre.z = trunk.pivot.z; }
    }
}
