package com.norwood.wfcore.reactor.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.crane.Gantry;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.wf.wflib.carry.api.client.CarryLook;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Fuel rods at full size, from their item models. */
public final class RodModels {

    /** Rods stand half a block apart. */
    private static final float WIDE = 0.47F;
    /** Fists on a carried rod: height on it, half their distance. */
    private static final float FIST = 0.18F, APART = 0.3F;
    private static final Map<BakedModel, float[]> EXTENTS = new WeakHashMap<>();

    private RodModels() {}

    /**
     * @param top where the rod's upper end hangs
     * @return false if the item has only a flat picture
     */
    public static boolean draw(Item item, Matrix4f top, float length, int light, MultiBufferSource buffers) {
        ItemRenderer items = Minecraft.getInstance().getItemRenderer();
        BakedModel mesh = items.getItemModelShaper().getItemModel(item);
        if (mesh == null || !mesh.isGui3d()) return false;
        float[] extent = EXTENTS.computeIfAbsent(mesh, RodModels::extent);
        float high = length / (extent[1] - extent[0]), wide = WIDE / extent[2];
        PoseStack pose = new PoseStack();
        pose.mulPose(top);
        pose.translate(0, (0.5F - extent[1]) * high, 0);
        pose.scale(wide, high, wide);
        items.render(item.getDefaultInstance(), ItemDisplayContext.NONE, false, pose, buffers, light, OverlayTexture.NO_OVERLAY, mesh);
        return true;
    }

    /** {@code rods} lie across the body when carried. */
    static void carried(List<ItemEntry<?>> rods) {
        Map<Item, CarryLook.Load> loads = new IdentityHashMap<>();
        for (ItemEntry<?> rod : rods) {
            Item item = rod.get();
            loads.put(item, new CarryLook.Load(new Vector3f(0, FIST, APART), new Vector3f(0, FIST, -APART), (pose, buffers, light, hand) ->
                    draw(item, new Matrix4f(pose.last().pose()).translate(0, 0, Gantry.ROD / 2F).rotateX(Mth.HALF_PI), Gantry.ROD, light, buffers)));
        }
        CarryLook.LOOKS.register(WFCore.id("fuel_rod"), 0, stack -> loads.get(stack.getItem()));
    }

    /** Lowest and highest point, width. */
    private static float[] extent(BakedModel mesh) {
        float low = Float.MAX_VALUE, high = -Float.MAX_VALUE, half = 0;
        RandomSource random = RandomSource.create();
        for (int side = 0; side <= 6; side++) {
            for (BakedQuad quad : mesh.getQuads(null, side == 6 ? null : Direction.from3DDataValue(side), random)) {
                int[] vertices = quad.getVertices();
                for (int at = 0; at < vertices.length; at += vertices.length / 4) {
                    float y = Float.intBitsToFloat(vertices[at + 1]);
                    low = Math.min(low, y);
                    high = Math.max(high, y);
                    half = Math.max(half, Math.abs(Float.intBitsToFloat(vertices[at]) - 0.5F));
                }
            }
        }
        return new float[] { low, high, 2 * half };
    }
}
