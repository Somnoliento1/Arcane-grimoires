package com.arcanegrimoires.client.vfx;

import com.arcanegrimoires.ArcaneGrimoires;
import com.arcanegrimoires.book.AbstractGrimoire;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.Mth;

/** The grimoire of the codex, the ritual and the player's shoulder. Each of the twelve has its own shape. */
public final class ArcaneBookArt {
    private ArcaneBookArt() {}

    static void register() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public ResourceLocation getFabricId() { return ArcaneGrimoires.id("grimoire_shapes"); }
            @Override public void onResourceManagerReload(ResourceManager manager) { GrimoireShape.forget(); }
        });
    }

    public static ResourceLocation texture(AbstractGrimoire book) { return GrimoireShape.of(book.id).texture(); }

    /**
     * The middle of the book is the origin. As in every entity model, up is -Y; the front cover looks to +X.
     * awake is how much it shines and energy how much it is casting, both from 0 to 1.
     */
    public static void centered(PoseStack stack, MultiBufferSource buffers, AbstractGrimoire book, float opening, float page,
                                float age, float alpha, int light, float awake, float energy) {
        GrimoireShape.of(book.id).render(stack, buffers, new GrimoireShape.Mood(Mth.clamp(opening, 0, 1), page, awake, energy, age), alpha, light, false);
    }

    /** For the ritual, where up is +Y. */
    public static void upright(PoseStack stack, MultiBufferSource buffers, AbstractGrimoire book, float age, float page,
                               float opening, float alpha, float awake, float energy) {
        stack.pushPose();
        stack.mulPose(Axis.XP.rotation(Mth.PI));
        stack.scale(.66F, .66F, .66F);
        centered(stack, buffers, book, opening, Mth.sin(page * Mth.TWO_PI), age, alpha, LightTexture.FULL_BRIGHT, awake, energy);
        stack.popPose();
    }

    /** The closed book on a screen, showing its cover. The size is the height of the cover, in pixels. */
    public static void preview(GuiGraphics graphics, AbstractGrimoire book, int x, int y, float size, float age) {
        graphics.flush();
        var stack = graphics.pose();
        stack.pushPose();
        stack.translate(x, y + Math.sin(age * .08), 90);
        stack.scale(size, size, -size);
        stack.mulPose(Axis.XP.rotationDegrees(6));
        stack.mulPose(Axis.YP.rotationDegrees(90 - 20 + Mth.sin(age * .045F) * 22));
        Lighting.setupForEntityInInventory();
        GrimoireShape.of(book.id).render(stack, graphics.bufferSource(), new GrimoireShape.Mood(0, 0, 1, 0, age), 1, LightTexture.FULL_BRIGHT, true);
        graphics.flush();
        Lighting.setupFor3DItems();
        stack.popPose();
    }
}
