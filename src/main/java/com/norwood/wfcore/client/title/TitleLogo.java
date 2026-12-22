package com.norwood.wfcore.client.title;

import java.io.IOException;
import java.io.Reader;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import com.norwood.wfcore.WFCore;

/** Layered logo from {@code wfcore:title/logo.json}: planetary gear, ring fixed, carrier at constant speed. */
@EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TitleLogo {
    private static final ResourceLocation DEFINITION = WFCore.id("title/logo.json");
    private static final float HEIGHT = 0.285f;
    private static final float MAX_WIDTH = 0.5f;
    private static final float TOP = 0.011f;

    private record Teeth(int ring, int sun, int planet) {
    }

    private record Layer(String texture, float[] planet, boolean sun) {
    }

    private record Definition(int[] canvas, float[] pivot, float carrier_deg_per_s, Teeth teeth, Layer[] layers) {
    }

    private static final class MipmappedTexture extends SimpleTexture {
        private static final int LEVELS = 4;
        private static final float LOD_BIAS = -0.5f;

        private MipmappedTexture(ResourceLocation location) {
            super(location);
        }

        @Override
        public void load(ResourceManager manager) throws IOException {
            super.load(manager);
            if (RenderSystem.isOnRenderThreadOrInit()) {
                generate();
            } else {
                RenderSystem.recordRenderCall(this::generate);
            }
        }

        private void generate() {
            bind();
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, LEVELS);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, LEVELS);
            GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, LOD_BIAS);
            GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        }
    }

    private static Definition definition;
    private static ResourceLocation[] textures;

    private TitleLogo() {
    }

    @SubscribeEvent
    static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) TitleLogo::load);
    }

    private static void load(ResourceManager manager) {
        try (Reader reader = manager.openAsReader(DEFINITION)) {
            Definition loaded = new Gson().fromJson(reader, Definition.class);
            ResourceLocation[] ids = new ResourceLocation[loaded.layers.length];
            for (int i = 0; i < ids.length; i++) {
                ids[i] = WFCore.id("textures/gui/title/logo/" + loaded.layers[i].texture + ".png");
                manager.getResourceOrThrow(ids[i]);
                Minecraft.getInstance().getTextureManager().register(ids[i], new MipmappedTexture(ids[i]));
            }
            definition = loaded;
            textures = ids;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + DEFINITION, e);
        }
    }

    public static void render(GuiGraphics graphics, int width, int height, float seconds) {
        Definition d = definition;
        int canvasW = d.canvas[0];
        int canvasH = d.canvas[1];
        float pixelsHigh = Math.min(HEIGHT * height, MAX_WIDTH * width * canvasH / canvasW);
        float scale = pixelsHigh / canvasH;
        float carrier = d.carrier_deg_per_s * seconds;
        float sun = carrier * (1 + (float) d.teeth.ring / d.teeth.sun);
        float planetSpin = -carrier * d.teeth.ring / d.teeth.planet;
        float px = d.pivot[0];
        float py = d.pivot[1];

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(1, 1, 1, 1);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate((width - canvasW * scale) / 2, TOP * height, 0);
        pose.scale(scale, scale, 1);
        for (int i = 0; i < textures.length; i++) {
            Layer layer = d.layers[i];
            pose.pushPose();
            if (layer.planet != null) {
                pose.translate(px, py, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(carrier));
                pose.translate(-px, -py, 0);
                pose.translate(layer.planet[0], layer.planet[1], 0);
                pose.mulPose(Axis.ZP.rotationDegrees(planetSpin));
                pose.translate(-layer.planet[0], -layer.planet[1], 0);
            } else if (layer.sun) {
                pose.translate(px, py, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(sun));
                pose.translate(-px, -py, 0);
            }
            Minecraft.getInstance().getTextureManager().getTexture(textures[i]).setFilter(true, true);
            graphics.blit(textures[i], 0, 0, 0, 0, canvasW, canvasH, canvasW, canvasH);
            pose.popPose();
        }
        pose.popPose();
    }
}
