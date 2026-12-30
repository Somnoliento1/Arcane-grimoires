package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.client.vfx.AbyssWater.Frame;
import com.arcanegrimoires.magic.EdenGarden;
import com.arcanegrimoires.magic.EdenHarvest;
import com.arcanegrimoires.magic.EdenTree;
import com.arcanegrimoires.magic.ThornWoodSpecies;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The golden fruits of the Sacred Tree, from the bud to the explosion, and the leaves that it sheds when it dries. */
final class EdenFruits {
    private static final Vec3 UP = new Vec3(0, 1, 0), EAST = new Vec3(1, 0, 0), SOUTH = new Vec3(0, 0, 1);
    private static final int GOLD = 0xFFB021, PALE = 0xFFE894;
    /** The model is a little over a block tall, and a ripe fruit is almost four. */
    private static final double SIZE = 3.2, TALL = 19 / 16.0 * SIZE;
    /** Where they would like to hang, below the lowest leaves of the tree. */
    private static final double[][] SPOTS = {{-14, -20}, {22, 6}, {-21, -6}, {9, 21}, {-7, -14}, {15, 11}};
    private static final int LITTER_LIFE = 26;

    /** @param top the leaves that it hangs from @param at the end of its stalk */
    private record Spot(Vec3 top, Vec3 at) {}
    private static final class Places {
        static final List<Spot> HANGING = java.util.Arrays.stream(SPOTS).map(spot -> spot((int) spot[0], (int) spot[1])).toList();
        static final List<EdenTree.Voxel> LEAVES = EdenTree.tree().voxels().stream().filter(voxel -> (voxel.noise() >>> 5) % (voxel.material().wood() ? 9 : 17) == 0).toList();
    }

    private EdenFruits() {}

    /** The place near there where the fewest leaves would touch the fruit. */
    private static Spot spot(int x, int z) {
        Spot best = null;
        double least = Double.MAX_VALUE;
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) {
            int top = lowest(x + dx, z + dz);
            if (top > EdenTree.HEIGHT) continue;
            int around = top;
            for (int i = -2; i <= 2; i++) for (int j = -2; j <= 2; j++) around = Math.min(around, lowest(x + dx + i, z + dz + j));
            double cost = (top - around) * 2 + Math.hypot(dx, dz) * .5;
            if (cost >= least) continue;
            least = cost;
            best = new Spot(new Vec3(x + dx, top + .4, z + dz), new Vec3(x + dx, around - .15, z + dz));
        }
        return best == null ? new Spot(new Vec3(x, 40, z), new Vec3(x, 39, z)) : best;
    }

    private static int lowest(int x, int z) {
        for (int y = 12; y < EdenTree.HEIGHT; y++) if (EdenTree.at(x, y, z) != null) return y;
        return 999;
    }

    static void render(EdenBrush brush, ArcaneMesh glow, Vec3 center, List<Integer> births, EdenHarvest.Plan plan, float age) {
        var clip = BlenderClip.of("eden", "fruta");
        if (clip == null) return;
        var fruit = clip.part("fruto");
        int hangs = clip.mark("cuelga"), goes = clip.mark("suelta"), end = clip.mark("fin");
        for (int i = 0; i < births.size() && i < EdenGarden.FRUITS; i++) {
            var spot = Places.HANGING.get(i);
            Vec3 stalk = center.add(spot.at());
            float grown = age - births.get(i);
            if (grown < 0) continue;
            float frame = grown < hangs ? grown : hangs + (grown - hangs) % (goes - hangs);
            float fall = plan == null ? -99 : age - (plan.impact(i) - EdenHarvest.FALL);
            if (fall > EdenHarvest.FALL) {
                burst(brush, glow, plan.drops().get(i), fall - EdenHarvest.FALL, i);
                continue;
            }
            if (fall > goes - end) frame = Math.min(end, end + fall);
            float size = fruit.at(BlenderClip.SX, frame);
            float pitch = fruit.at(BlenderClip.RX, frame), roll = fruit.at(BlenderClip.RZ, frame);
            Vec3 at = stalk;
            if (fall > 0) {
                at = falling(stalk, plan.drops().get(i), fall);
                pitch += .16F * fall * Mth.sin(fall / EdenHarvest.FALL * Mth.PI) * .5F;
                Vec3 behind = at;
                for (int k = 1; k <= 7; k++) {
                    float before = fall - k * .55F;
                    if (before < 0) break;
                    Vec3 next = falling(stalk, plan.drops().get(i), before);
                    float fade = 1 - k / 8F;
                    glow.cross(behind.add(0, -TALL * .55, 0), next.add(0, -TALL * .55, 0), 1.7 * fade, GOLD, .3F * fade);
                    glow.cross(behind.add(0, -TALL * .55, 0), next.add(0, -TALL * .55, 0), .7 * fade, PALE, .5F * fade);
                    behind = next;
                }
            } else {
                // The stalk that ties it to the leaves.
                double reach = spot.top().y - spot.at().y;
                for (double y = 0; y < reach; y += 1) {
                    double tall = Math.min(1, reach - y);
                    brush.box(new Frame(stalk.add(0, y + tall / 2, 0), EAST, SOUTH, UP, 1), .11, .11, tall / 2, vine(), null, 0x8C6B42, brush.light(stalk));
                }
            }
            var f = Frame.of(at, new Vec3(0, -Math.sin(pitch), Math.cos(pitch)), UP, SIZE * size).roll(roll);
            brush.fruit(f, net.minecraft.client.renderer.LightTexture.pack(13, 15));
            Vec3 middle = at.add(0, -TALL * .55 * size, 0), view = brush.eye.subtract(middle).normalize();
            Vec3 across = view.cross(UP).normalize();
            if (across.lengthSqr() < .01) across = EAST;
            Vec3 high = across.cross(view).normalize();
            float beat = .85F + .15F * Mth.sin(age * .12F + i), bloom = grown < hangs + 8 ? Mth.sin(Mth.clamp((grown - 12) / 20, 0, 1) * Mth.PI) : 0;
            Vec3 back = middle.subtract(view.scale(2.2));
            glow.glowDisc(back, across, high, (3.7 + 2.6 * bloom) * size * beat, GOLD, .42F + .3F * bloom);
            glow.glowDisc(back, across, high, 2.7 * size * beat, PALE, .3F);
        }
    }

    private static net.minecraft.client.renderer.texture.TextureAtlasSprite vine() {
        return EdenTreeVoxels.resolveSprites(ThornWoodSpecies.OAK).bark();
    }

    /** It keeps its place in the air for a moment, and then it goes faster and faster. */
    private static Vec3 falling(Vec3 stalk, Vec3 drop, float fall) {
        double t = Mth.clamp(fall / EdenHarvest.FALL, 0, 1), down = t * t, away = t * (.6 + .4 * t);
        Vec3 to = drop.add(0, TALL, 0);
        return new Vec3(Mth.lerp(away, stalk.x, to.x), Mth.lerp(down, stalk.y, to.y), Mth.lerp(away, stalk.z, to.z));
    }

    /** Pieces of peel, a ring that runs over the ground and a flash. */
    private static void burst(EdenBrush brush, ArcaneMesh glow, Vec3 at, float age, int seed) {
        if (age >= 22) return;
        Vec3 middle = at.add(0, 1.4, 0), view = brush.eye.subtract(middle).normalize(), across = view.cross(UP).normalize();
        if (across.lengthSqr() < .01) across = EAST;
        Vec3 high = across.cross(view).normalize();
        float flash = 1 - age / 7;
        if (flash > 0) {
            Vec3 front = middle.add(view.scale(1.5));
            glow.glowDisc(front, across, high, 2.4 + age * .6, GOLD, flash * .8F);
            glow.glowDisc(front, across, high, 1.3 + age * .3, 0xFFFBE0, flash);
        }
        float open = 1 - (1 - Math.min(1, age / 9)) * (1 - Math.min(1, age / 9)), gone = 1 - age / 13;
        if (gone > 0) {
            glow.ring(at.add(0, .12, 0), EAST, SOUTH, 5 * open, 0, 24, .5, GOLD, gone * .7F);
            glow.ring(at.add(0, .14, 0), EAST, SOUTH, 5 * open, 0, 24, .16, PALE, gone);
        }
        var peel = net.minecraft.client.Minecraft.getInstance().getTextureAtlas(net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS);
        var gold = peel.apply(net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/honeycomb_block"));
        var pulp = peel.apply(net.minecraft.resources.ResourceLocation.withDefaultNamespace("block/shroomlight"));
        for (int i = 0; i < 18; i++) {
            double angle = i * 2.399963 + seed, fast = .16 + (i * 7 + seed * 3) % 10 * .028, up = .28 + (i * 5 + seed) % 7 * .055;
            double y = 1.2 + up * age - .035 * age * age;
            double edge = (.17 + i % 3 * .07) * (1 - age / 22);
            Vec3 p = at.add(Math.cos(angle) * fast * age * 1.3, Math.max(edge, y), Math.sin(angle) * fast * age * 1.3);
            double turn = y > edge ? age * .35 + i : i;
            var f = Frame.of(p, new Vec3(Math.cos(turn), .5 * Math.sin(turn * .7), Math.sin(turn)), UP, 1);
            brush.box(f, edge, edge, edge, i % 3 == 0 ? pulp : gold, i % 3 == 0 ? pulp : gold, 0xFFFFFF, net.minecraft.client.renderer.LightTexture.pack(12, 15));
        }
    }

    /** One of every few blocks that disappear comes down as a leaf or a piece of bark. */
    static void litter(EdenBrush brush, Vec3 center, float withering, ThornWoodSpecies.Blend palette) {
        var first = EdenTreeVoxels.resolveSprites(palette.primary().species());
        var second = EdenTreeVoxels.resolveSprites(palette.secondary().species());
        int light = brush.light(center.add(0, 12, 0));
        for (var voxel : Places.LEAVES) {
            float age = EdenTree.MATURE + withering - voxel.end();
            if (age < 0 || age >= LITTER_LIFE) continue;
            boolean wood = voxel.material().wood();
            double phase = voxel.noise() & 63, sway = wood ? .1 : .9;
            double y = voxel.y() + .5 - (wood ? .02 * age * age + .1 * age : .16 * age + .006 * age * age);
            if (y < .1) continue;
            double edge = (wood ? .3 : .34) * (1 - age / LITTER_LIFE);
            Vec3 at = center.add(voxel.x() + Math.sin(age * .16 + phase) * sway, y, voxel.z() + Math.cos(age * .13 + phase) * sway);
            double turn = age * (wood ? .22 : .12) + phase;
            var f = Frame.of(at, new Vec3(Math.cos(turn), .7 * Math.sin(turn * .8), Math.sin(turn)), UP, 1);
            var sprites = voxel.x() < 0 ? first : second;
            var sprite = wood ? sprites.bark() : sprites.foliage();
            int color = wood ? 0xD0B898 : EdenTreeVoxels.autumn(voxel);
            brush.box(f, edge, edge, edge, sprite, sprite, color, light);
        }
    }
}
