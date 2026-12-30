package com.norwood.wfcore.power.greenhouse.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;

import com.norwood.wfcore.client.render.gltf.MeshKit;
import com.norwood.wfcore.power.greenhouse.GreenhouseMachine;
import com.norwood.wfcore.power.greenhouse.TrayLoop;
import org.joml.Matrix4f;

import java.util.Collections;

class GreenhouseRenderer implements BlockEntityRenderer<GreenhouseMachine> {

    private static final int WHITE = 0xFFFFFFFF, UNLIT = 0xFF6E5A6A, PINK = 0xFFFF9CF0;
    private static final int LINKS = 48, STEPS = 16;
    private static final float SOIL = -0.3F, PLANT = 0.62F, FRUIT_FROM = 0.6F;
    private static final float[] ROWS = { -1, 0, 1 }, LINES = { -0.32F, 0.32F };

    private final BlockRenderDispatcher blocks;

    GreenhouseRenderer(BlockEntityRendererProvider.Context context) {
        blocks = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(GreenhouseMachine tower, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        MeshKit.Parts kit = GreenhouseClient.KIT.parts();
        if (!tower.isFormed() || kit == null) return;
        BlockPos foot = tower.foot(), from = foot.subtract(tower.getBlockPos());
        int lit = LevelRenderer.getLightColor(tower.getLevel(), foot.above(6).relative(tower.getFrontFacing(), 4));
        float shine = tower.needles.at(GreenhouseMachine.SHINE, partialTick);
        int inside = LightTexture.pack(Math.max(LightTexture.block(lit), Math.round(15 * shine)), LightTexture.sky(lit));
        pose.pushPose();
        pose.translate(from.getX() + 0.5, from.getY(), from.getZ() + 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - tower.getFrontFacing().toYRot()));
        Matrix4f base = pose.last().pose();
        kit.draw(kit.part("shell"), base, lit, WHITE);
        kit.draw(kit.part("lamp"), base, shine > 0.02F ? LightTexture.FULL_BRIGHT : inside, FastColor.ARGB32.lerp(shine, UNLIT, PINK));
        double ride = tower.ride(partialTick);
        float turned = (float) (ride * TrayLoop.LENGTH / TrayLoop.RADIUS % Mth.TWO_PI);
        kit.draw(kit.part("wheels"), new Matrix4f(base).translate(0, TrayLoop.LOW, 0).rotateZ(turned), inside, WHITE);
        kit.draw(kit.part("wheels"), new Matrix4f(base).translate(0, TrayLoop.HIGH, 0).rotateZ(turned), inside, WHITE);
        double pitch = ride * LINKS;
        int step = (int) ((pitch - Math.floor(pitch)) * STEPS);
        kit.draw(kit.shared("chain" + step, chain -> {
            for (int i = 0; i < LINKS; i++) {
                TrayLoop.Spot link = TrayLoop.at((i + step / (double) STEPS) / LINKS);
                chain.put("links", new Matrix4f().translate(link.x(), link.y(), 0).rotateZ(link.angle()));
            }
        }), base, inside, WHITE);
        for (int tray = 0; tray < GreenhouseMachine.TRAYS; tray++) {
            TrayLoop.Spot at = TrayLoop.at(ride + tray / (double) GreenhouseMachine.TRAYS);
            Matrix4f spot = new Matrix4f(base).translate(at.x(), at.y(), 0);
            kit.draw(kit.part("tray"), spot, inside, WHITE);
            kit.draw(kit.part("soil"), spot, inside, GreenhouseDeskPainter.soil(tower.soil(tray)));
            if (!tower.planted(tray)) continue;
            pose.pushPose();
            pose.translate(at.x(), at.y() + SOIL, 0);
            plants(tower.crop(tray), tower.grown(tray), pose, buffers, inside);
            pose.popPose();
        }
        kit.pane("glass", base, lit);
        pose.popPose();
    }

    private void plants(Item seed, float grown, PoseStack pose, MultiBufferSource buffers, int light) {
        if (!(seed instanceof BlockItem item)) return;
        BlockState plant = stage(item.getBlock(), grown);
        float size = plant == item.getBlock().defaultBlockState() ? PLANT * (0.3F + 0.7F * grown) : PLANT;
        for (float z : ROWS) for (float x : LINES) put(plant, x, 0, z * 0.9F, size, pose, buffers, light);
        if (!(item.getBlock() instanceof StemBlock) || grown < FRUIT_FROM) return;
        BlockState fruit = (seed == Items.MELON_SEEDS ? Blocks.MELON : Blocks.PUMPKIN).defaultBlockState();
        float ripe = 0.1F + 0.3F * (grown - FRUIT_FROM) / (1 - FRUIT_FROM);
        for (int i = 0; i < 2; i++) put(fruit, 0, 0, i - 0.5F, ripe, pose, buffers, light);
    }

    private void put(BlockState state, float x, float y, float z, float size, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(x - size / 2, y, z - size / 2);
        pose.scale(size, size, size);
        blocks.renderSingleBlock(state, pose, buffers, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /** Crops whose age changes their looks show it; anything else grows in size. */
    private static BlockState stage(Block block, float grown) {
        BlockState state = block.defaultBlockState();
        if (!(block instanceof CropBlock || block instanceof StemBlock || block instanceof NetherWartBlock || block instanceof SweetBerryBushBlock)) return state;
        for (Property<?> property : state.getProperties()) {
            if (property instanceof IntegerProperty age && age.getName().equals("age")) return state.setValue(age, Math.round(grown * Collections.max(age.getPossibleValues())));
        }
        return state;
    }

    @Override
    public boolean shouldRenderOffScreen(GreenhouseMachine tower) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(GreenhouseMachine tower) {
        return tower.structureBounds().inflate(1);
    }
}
