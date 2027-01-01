package com.norwood.wfcore.pressuretank.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.FastColor;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.client.render.gltf.MachineModel;
import com.norwood.wfcore.pressuretank.PressureTank;
import com.wf.gemrender.direct.GemRenderItemRenderer;
import com.wf.gemrender.direct.ItemAppearance;
import com.wf.gemrender.gltf.GemRenderGltfModel;

import java.util.Map;
import java.util.WeakHashMap;

public final class PressureTankRenderer extends GemRenderItemRenderer {

    private static final MachineModel BODY = new MachineModel(WFCore.id("model/pressure_tank.glb"));
    private static final MachineModel STRIP = new MachineModel(WFCore.id("model/pressure_tank_strip.glb"));
    private static final float STRIP_FOOT = -4.75F / 16, STRIP_LENGTH = 7F / 16;
    private static final int UNTINTED = 0xFFFFFF;

    private static final Map<TextureAtlasSprite, Integer> SPRITE_COLOURS = new WeakHashMap<>();

    private final GemRenderItemRenderer strip = new GemRenderItemRenderer(new ItemAppearance() {

        @Override
        public GemRenderGltfModel model(ItemStack stack, ItemDisplayContext context) {
            return STRIP.model();
        }

        @Override
        public void transform(ItemStack stack, ItemDisplayContext context, PoseStack pose) {
            pose.translate(0, STRIP_FOOT, 0);
            pose.scale(1, STRIP_LENGTH * PressureTank.contents(stack).getAmount() / PressureTank.CAPACITY, 1);
        }

        @Override
        public int tint(ItemStack stack, ItemDisplayContext context) {
            return colour(PressureTank.contents(stack).copy());
        }
    });

    public PressureTankRenderer() {
        super(new ItemAppearance() {

            @Override
            public GemRenderGltfModel model(ItemStack stack, ItemDisplayContext context) {
                return BODY.model();
            }
        });
    }

    /** Starts the model import before the first tank is drawn. */
    public static void init() {}

    @Override
    public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers,
                             int light, int overlay) {
        super.renderByItem(stack, context, pose, buffers, light, overlay);
        if (!PressureTank.contents(stack).isEmpty()) {
            strip.renderByItem(stack, context, pose, buffers, LightTexture.FULL_BRIGHT, overlay);
        }
    }

    private static int colour(FluidStack fluid) {
        IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(fluid.getFluid());
        int tint = look.getTintColor(fluid);
        if ((tint & UNTINTED) != UNTINTED) {
            return FastColor.ARGB32.opaque(tint);
        }
        return SPRITE_COLOURS.computeIfAbsent(Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(look.getStillTexture(fluid)), PressureTankRenderer::mean);
    }

    private static int mean(TextureAtlasSprite sprite) {
        NativeImage image = sprite.contents().getOriginalImage();
        long r = 0, g = 0, b = 0, n = 0;
        for (int y = 0; y < sprite.contents().height(); y++) {
            for (int x = 0; x < sprite.contents().width(); x++) {
                int abgr = image.getPixelRGBA(x, y);
                r += FastColor.ABGR32.red(abgr);
                g += FastColor.ABGR32.green(abgr);
                b += FastColor.ABGR32.blue(abgr);
                n++;
            }
        }
        return FastColor.ARGB32.color(255, (int) (r / n), (int) (g / n), (int) (b / n));
    }
}
