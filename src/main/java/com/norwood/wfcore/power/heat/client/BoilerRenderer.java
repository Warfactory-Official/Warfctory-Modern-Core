package com.norwood.wfcore.power.heat.client;

import com.gregtechceu.gtceu.GTCEu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.power.heat.BoilerKind;
import com.norwood.wfcore.power.heat.BoilerMachine;

import java.util.EnumMap;
import java.util.Map;

/** Draws the {@link BoilerShell} over a formed boiler and its heat over that. */
public class BoilerRenderer implements BlockEntityRenderer<BoilerMachine> {

    private static final Map<BoilerKind, BoilerShell> SHELLS = new EnumMap<>(BoilerKind.class);

    public BoilerRenderer(BlockEntityRendererProvider.Context context) {}

    private static BoilerShell shell(BoilerKind kind) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite trim = atlas.apply(GTCEu.id("block/casings/solid/" + kind.sheet + "_ctm"));
        BoilerShell shell = SHELLS.get(kind);
        if (shell == null || shell.sprites.trim() != trim) {
            shell = new BoilerShell(kind, new BoilerShell.Sprites(trim, atlas.apply(GTCEu.id("block/material_sets/shiny/block")),
                    atlas.apply(GTCEu.id("block/casings/pipe/machine_casing_pipe_" + kind.pipeSheet)),
                    atlas.apply(ResourceLocation.withDefaultNamespace("block/white_concrete"))));
            SHELLS.put(kind, shell);
        }
        return shell;
    }

    private static float heat(float glow, float rise) {
        return Mth.clamp(1.7F * glow - 0.9F * rise, 0, 1);
    }

    @Override
    public void render(BoilerMachine machine, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!machine.isFormed()) return;
        BoilerShell shell = shell(machine.kind);
        float glow = machine.getGlow(partialTick);
        BlockPos from = machine.getBlockPos(), middle = machine.base();
        pose.pushPose();
        pose.translate(middle.getX() - from.getX() + 0.5, middle.getY() - from.getY(), middle.getZ() - from.getZ() + 0.5);
        ShellPainter.draw(shell, machine.isBurst() ? shell.burst : shell.whole, machine.getLevel(), middle, machine.kind.casing.get(), rise -> heat(glow, rise), glow, pose, buffers);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(BoilerMachine machine) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(BoilerMachine machine) {
        return machine.structureBounds().inflate(1);
    }
}
