package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.book.AbstractGrimoire;
import com.arcanegrimoires.client.model.GrimoireModel;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The grimoire of the codex, the ritual and the player's shoulder: one book, told apart by the gem that is awake. */
public final class ArcaneBookArt {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "textures/entity/grimoire/grimoire.png");
    static final ResourceLocation HALO = ResourceLocation.fromNamespaceAndPath("arcane_grimoires", "textures/entity/grimoire/halo.png");
    private static final int STAR = 0xFFF0A8, STAR_ASLEEP = 0x9A7A48;
    private static GrimoireModel model;
    private static EntityModelSet modelSet;

    /**
     * What shines on a book.
     * @param own    light of its own gem and of the star, from 0 to 1
     * @param search position of the glint that runs over the gems, counted from its own; negative for none
     * @param energy 1 while the book casts
     * @param turn   rotation of the ring, in radians
     */
    public record Lights(float own, float search, float energy, float turn) {
        public static final Lights ASLEEP = new Lights(0, -1, 0, 0), AWAKE = new Lights(1, -1, 0, 0);
    }

    private ArcaneBookArt() {}

    static void register() {
        EntityModelLayerRegistry.registerModelLayer(GrimoireModel.LAYER_LOCATION, GrimoireModel::createBodyLayer);
    }

    /** The middle of the book is the origin. As in every entity model, up is -Y; the front cover looks to +X. */
    public static void centered(PoseStack stack, MultiBufferSource buffers, AbstractGrimoire book, float opening, float page,
                                float age, float alpha, int light, Lights lights) {
        var root = Minecraft.getInstance().getEntityModels();
        if (model == null || root != modelSet) {
            modelSet = root;
            model = new GrimoireModel(root.bakeLayer(GrimoireModel.LAYER_LOCATION));
        }
        model.pose(opening, page);
        int opacity = Math.round(Mth.clamp(alpha, 0, 1) * 255) << 24;
        var solid = buffers.getBuffer(RenderType.entityTranslucent(TEXTURE));
        model.renderBook(stack, solid, light, OverlayTexture.NO_OVERLAY, opacity | 0xFFFFFF);
        int hue = GemRing.color(book);
        int star = GemRing.mix(STAR_ASLEEP, GemRing.mix(STAR, hue, .1F), lights.own());
        for (int side = -1; side <= 1; side += 2) {
            stack.pushPose();
            model.toCover(stack, side);
            model.renderStar(stack, solid, side, lights.own() > .05F ? LightTexture.FULL_BRIGHT : light, OverlayTexture.NO_OVERLAY, opacity | star);
            stack.popPose();
        }
        GemRing.draw(stack, buffers, book, lights, opening, age, alpha, light);
        if (lights.own() < .02F) return;
        var halo = buffers.getBuffer(RenderType.eyes(HALO));
        float pulse = .8F + .2F * Mth.sin(age * .11F);
        float glow = alpha * lights.own() * pulse * (.5F + .3F * lights.energy());
        for (int side = -1; side <= 1; side += 2) {
            stack.pushPose();
            model.toCover(stack, side);
            GemRing.halo(stack.last(), halo, 0, GrimoireModel.starDepth(), .25F, side * 1.3F / 16, GemRing.mix(STAR, hue, .4F), glow);
            stack.popPose();
        }
    }

    /** For the ritual, where up is +Y. */
    public static void upright(PoseStack stack, MultiBufferSource buffers, AbstractGrimoire book, float age, float page,
                               float opening, float alpha, Lights lights) {
        stack.pushPose();
        stack.mulPose(Axis.XP.rotation(Mth.PI));
        stack.scale(.61F, .61F, .61F);
        centered(stack, buffers, book, opening, Mth.sin(page * Mth.TWO_PI), age, alpha, LightTexture.FULL_BRIGHT, lights);
        stack.popPose();
    }

    /** The closed book on a screen, showing its cover. The size is the height of the whole ring, in pixels. */
    public static void preview(GuiGraphics graphics, AbstractGrimoire book, int x, int y, float size, float age) {
        graphics.flush();
        var stack = graphics.pose();
        stack.pushPose();
        stack.translate(x, y + Math.sin(age * .08), 90);
        float scale = size / 1.8F;
        stack.scale(scale, scale, -scale);
        stack.mulPose(Axis.XP.rotationDegrees(6));
        stack.mulPose(Axis.YP.rotationDegrees(90 - 16 + Mth.sin(age * .045F) * 18));
        Lighting.setupForEntityInInventory();
        centered(stack, graphics.bufferSource(), book, 0, 0, age, 1, LightTexture.FULL_BRIGHT, Lights.AWAKE);
        graphics.flush();
        Lighting.setupFor3DItems();
        stack.popPose();
    }
}
