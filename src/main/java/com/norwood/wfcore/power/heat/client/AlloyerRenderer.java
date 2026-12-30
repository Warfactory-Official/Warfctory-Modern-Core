package com.norwood.wfcore.power.heat.client;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.common.data.GTBlocks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;

import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.norwood.wfcore.power.heat.PrimitiveAlloyerMachine;

/** Draws the {@link CrucibleMesh} over a formed alloyer and the melt in it. */
public class AlloyerRenderer implements BlockEntityRenderer<PrimitiveAlloyerMachine> {

    /** Of a cold crust. */
    private static final float CRUST = 0.22F;
    private static CrucibleMesh mesh;

    public AlloyerRenderer(BlockEntityRendererProvider.Context context) {}

    /** Iron on firebrick. */
    static ShellMesh.Sprites sprites() {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite trim = atlas.apply(GTCEu.id("block/casings/solid/machine_casing_solid_steel_ctm"));
        return new ShellMesh.Sprites(trim, atlas.apply(GTCEu.id("block/casings/solid/machine_primitive_bricks")), trim,
                atlas.apply(ResourceLocation.withDefaultNamespace("block/white_concrete")));
    }

    private static CrucibleMesh mesh() {
        ShellMesh.Sprites sprites = sprites();
        if (mesh == null || !mesh.sprites.equals(sprites)) mesh = new CrucibleMesh(sprites);
        return mesh;
    }

    @Override
    public void render(PrimitiveAlloyerMachine machine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!machine.isFormed()) return;
        BlockPos from = machine.getBlockPos(), middle = machine.base();
        float hot = machine.needles.at(PrimitiveAlloyerMachine.GLOW, partialTick), glow = 0.4F * hot;
        pose.pushPose();
        pose.translate(middle.getX() - from.getX() + 0.5, 0, middle.getZ() - from.getZ() + 0.5);
        ShellPainter.draw(mesh(), mesh().whole, machine.getLevel(), middle, GTBlocks.CASING_PRIMITIVE_BRICKS.get(), rise -> Mth.clamp(1.7F * glow - 0.9F * rise, 0, 1), glow,
                pose, buffers);
        Fluid metal = machine.metal();
        if (metal != null) melt(metal, machine.needles.at(PrimitiveAlloyerMachine.MELT, partialTick), Math.min(1, 2.5F * hot), light, pose, buffers);
        pose.popPose();
    }

    private static void melt(Fluid metal, float share, float hot, int light, PoseStack pose, MultiBufferSource buffers) {
        IClientFluidTypeExtensions look = IClientFluidTypeExtensions.of(metal);
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(look.getStillTexture());
        int tint = FastColor.ARGB32.lerp(Mth.lerp(hot, CRUST, 1), 0xFF000000, 0xFF000000 | look.getTintColor());
        int shine = LightTexture.pack(Math.max(LightTexture.block(light), Math.round(15 * hot)), LightTexture.sky(light));
        float y = Mth.lerp(share, CrucibleMesh.FLOOR + 0.2F, CrucibleMesh.TOP - 0.25F), wide = CrucibleMesh.WALL * mesh.width, narrow = CrucibleMesh.WALL / 2;
        VertexConsumer out = buffers.getBuffer(RenderType.solid());
        float[] lines = { -wide, -narrow, narrow, wide };
        for (int i = 0; i < 3; i++) {
            for (int k = 0; k < 3; k++) {
                float x0 = lines[i], x1 = lines[i + 1], z0 = lines[k], z1 = lines[k + 1];
                float[][] corners = { { x0, z0 }, { x0, z1 }, { x1, z1 }, { x1, z0 } };
                if (i != 1 && k != 1) corners[i == 0 ? k == 0 ? 0 : 1 : k == 0 ? 3 : 2] = corners[i == 0 ? k == 0 ? 1 : 2 : k == 0 ? 0 : 3];
                for (float[] corner : corners) {
                    out.addVertex(pose.last(), corner[0], y, corner[1]).setColor(tint).setUv(sprite.getU(corner[0] - x0), sprite.getV(corner[1] - z0))
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(shine).setNormal(pose.last(), 0, 1, 0);
                }
            }
        }
    }

    @Override
    public boolean shouldRenderOffScreen(PrimitiveAlloyerMachine machine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(PrimitiveAlloyerMachine machine) {
        return new AABB(machine.base()).inflate(2, 0, 2).expandTowards(0, 2.5, 0);
    }
}
