package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import net.minecraft.world.phys.Vec3;

public final class RunicSeal {
    private static final double TURN = Math.PI * 2;
    private static final float[][][] MOTIFS = {
            {{-.48F,.51F,-.76F,-.04F,-.45F,-.58F,-.19F,-.27F,.07F,-.91F,.62F,-.32F,.73F,.21F,.39F,.64F,-.48F,.51F},
                    {-.22F,.49F,-.06F,-.11F,.18F,.18F,.36F,-.19F,.47F,.56F}},
            {{-.79F,.04F,-.38F,-.27F,.44F,-.27F,.71F,-.47F,.56F,-.68F,.30F,-.58F},
                    {-.68F,.45F,-.33F,.15F,.34F,.15F,.53F,.35F,.38F,.57F,.10F,.50F}},
            {{-.81F,.53F,-.49F,-.19F,-.23F,.07F,.21F,-.65F,.53F,-.21F,.83F,.53F,-.81F,.53F},
                    {-.26F,.53F,.10F,.09F,.52F,.13F}},
            {{0,-.82F,.62F,.03F,.50F,.50F,0,.74F,-.50F,.51F,-.62F,.03F,0,-.82F},
                    {-.53F,.19F,-.27F,.03F,.02F,.28F,.33F,.16F,.52F,.17F}},
            {{.22F,-.86F,-.51F,.10F,-.08F,.10F,-.29F,.85F,.53F,-.15F,.12F,-.15F,.22F,-.86F},
                    {-.70F,-.28F,-.49F,-.40F,-.40F,-.63F}},
            {{-.60F,.68F,.49F,-.70F,.68F,-.34F,.61F,.07F,.19F,.35F,-.28F,.25F,-.47F,-.17F,.07F,-.61F,.49F,-.70F},
                    {-.28F,.25F,-.52F,.14F,-.77F,.28F}},
            {{0,-.91F,.53F,-.33F,.45F,.45F,0,.79F,-.45F,.45F,-.53F,-.33F,0,-.91F},
                    {-.53F,-.33F,0,-.15F,.53F,-.33F},{0,-.91F,0,.79F}},
            {{0,-.86F,.36F,-.24F,.10F,.40F,-.10F,.40F,-.36F,-.24F,0,-.86F},
                    {-.58F,.39F,.58F,.39F},{0,.40F,0,.78F}},
            {{.57F,-.57F,.08F,-.74F,-.55F,-.43F,-.73F,.09F,-.39F,.53F,.22F,.69F,.59F,.44F,.04F,.38F,-.19F,.09F,.04F,-.30F,.57F,-.57F}},
            {{-.72F,.44F,-.39F,-.37F,.10F,-.13F,.52F,-.67F,.77F,.34F,.18F,.61F,-.72F,.44F},
                    {-.39F,-.37F,.18F,.61F},{.10F,-.13F,.77F,.34F}},
            {{-.42F,-.61F,.42F,-.61F,.25F,-.33F,0,0,.25F,.34F,.42F,.63F,-.42F,.63F,-.25F,.34F,0,0,-.25F,-.33F,-.42F,-.61F},
                    {-.59F,-.61F,.59F,-.61F},{-.59F,.63F,.59F,.63F}},
            {{-.79F,.0F,-.45F,-.44F,.43F,-.45F,.79F,0,.44F,.45F,-.44F,.44F,-.79F,0},
                    {-.41F,0,0,-.23F,.41F,0,0,.23F,-.41F,0}}
    };

    private RunicSeal() {}

    public static void draw(ArcaneMesh mesh, AbstractGrimoire book, Vec3 center, Vec3 u, Vec3 v,
                            double radius, double time, float opacity) {
        int element = SpellVisual.get(book, 0).element();
        int light = SpellVisual.get(book, 0).accent();
        draw(mesh, center, u, v, radius, time, opacity, element, book.color, light);
    }

    public static void ritual(ArcaneMesh mesh, Vec3 center, Vec3 u, Vec3 v, double radius, double time, float opacity) {
        draw(mesh, center, u, v, radius, time, opacity, 10, 0xC79258, 0xFFE2AC);
    }

    static void incendiary(ArcaneMesh mesh, Vec3 center, Vec3 u, Vec3 v, double radius, double time, float opacity) {
        draw(mesh, center, u, v, radius, time, opacity, 0, 0xFF7D1A, 0xFFD66C);
    }

    static void solar(ArcaneMesh mesh, Vec3 center, Vec3 u, Vec3 v, double radius, double time, float opacity) {
        draw(mesh, center, u, v, radius, time, opacity, 0, 0xFF4704, 0xFF9C14);
    }

    private static void draw(ArcaneMesh mesh, Vec3 center, Vec3 u, Vec3 v, double radius, double time, float opacity,
                             int element, int color, int light) {
        if (radius < .04 || opacity <= .02F) { return; }
        Vec3 normal = u.cross(v).normalize();
        Vec3 second = center.add(normal.scale(radius * .036));
        double spin = time * .037;
        double width = Math.min(.13, .011 + radius * .028);
        mesh.ring(center, u, v, radius, spin, 64, width * 3.4, color, opacity * .14F);
        mesh.ring(center, u, v, radius, spin, 64, width, light, opacity * .81F);
        mesh.ring(second, u, v, radius * .83, -spin, 56, width *.79, color, opacity * .79F);
        if (element == 10) {
            for (int tooth = 0; tooth < 16; tooth++) {
                double turn = spin + TURN * tooth / 16;
                Vec3 a = ArcaneMesh.radial(center, u, v, radius, turn - .045);
                Vec3 b = ArcaneMesh.radial(center, u, v, radius * 1.065, turn - .045);
                Vec3 c = ArcaneMesh.radial(center, u, v, radius * 1.065, turn + .045);
                Vec3 d = ArcaneMesh.radial(center, u, v, radius, turn + .045);
                mesh.line(a, b, normal, width * .77, color, opacity * .75F);
                mesh.line(b, c, normal, width * .77, light, opacity * .72F);
                mesh.line(c, d, normal, width * .77, color, opacity * .75F);
            }
        }
        int lattice = switch (element) {
            case 1, 3, 11 -> 36;
            case 2, 6 -> 6;
            case 4, 7, 8 -> 8;
            default -> 12;
        };
        mesh.ring(second, u, v, radius * .595, spin * .7, lattice, width * .62, light, opacity * .66F);
        for (int i = 0; i < 12; i++) {
            double turn = -spin * .88 + TURN * i / 12;
            Vec3 at = ArcaneMesh.radial(second, u, v, radius * .911, turn);
            glyph(mesh, at, u, v, normal, radius * (i % 3 == 0 ? .055 : .044), turn + Math.PI / 2,
                    MOTIFS[element], width * .62, i % 3 == 0 ? light : color, opacity * .72F);
        }
        for (int i = 0; i < 4; i++) {
            double turn = spin * 1.44 + TURN * i / 4;
            Vec3 marker = ArcaneMesh.radial(center, u, v, radius * .67, turn);
            mesh.ring(marker, u, v, radius * .085, turn, 12, width * .62, light, opacity *.82F);
            Vec3 inner = ArcaneMesh.radial(center, u, v, radius * .52, turn + .24);
            Vec3 outer = ArcaneMesh.radial(center, u, v, radius * .81, turn - .18);
            mesh.line(inner, marker, normal, width, color, opacity * .69F);
            mesh.line(marker, outer, normal, width, color, opacity * .69F);
        }
        glyph(mesh, second.add(normal.scale(radius * .033)), u, v, normal, radius * .415, -spin * .63,
                MOTIFS[element], width * 1.32, light, opacity);
    }

    private static void glyph(ArcaneMesh mesh, Vec3 at, Vec3 u, Vec3 v, Vec3 normal, double size, double angle,
                              float[][] strokes, double width, int color, float opacity) {
        Vec3 x = u.scale(Math.cos(angle) * size).add(v.scale(Math.sin(angle) * size));
        Vec3 y = u.scale(-Math.sin(angle) * size).add(v.scale(Math.cos(angle) * size));
        for (float[] stroke : strokes) {
            Vec3 previous = at.add(x.scale(stroke[0])).add(y.scale(stroke[1]));
            for (int i = 2; i < stroke.length; i += 2) {
                Vec3 next = at.add(x.scale(stroke[i])).add(y.scale(stroke[i + 1]));
                mesh.line(previous, next, normal, width, color, opacity);
                previous = next;
            }
        }
    }
}
