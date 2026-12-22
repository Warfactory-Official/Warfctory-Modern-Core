package com.norwood.wfcore.client.title;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.SimpleTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

import com.norwood.wfcore.WFCore;

/**
 * Logo animation {@code wfcore:title/intro.json} + ball chain {@code title/intro_chain.json}. Past the last frame every
 * transform holds and the planetary gear goes on at constant speed: the menu logo is that hold.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class TitleLogo {
    private static final ResourceLocation DEFINITION = WFCore.id("title/intro.json");
    private static final ResourceLocation CHAIN = WFCore.id("title/intro_chain.json");
    private static final float HEIGHT = 0.285f;
    private static final float MAX_WIDTH = 0.5f;
    private static final float TOP = 0.011f;

    /** Canvas px. */
    private static final float SPRITE = 57.5f;
    private static final float LINK_LENGTH = 34.5f;
    private static final float SHADOW = 128;

    private record Layer(String texture, float[] anchor, float[][] pos, float[][] scale, float[] rot, float[] opacity,
            float turn, boolean orbit) {
    }

    private record Definition(int fps, int frames, int[] canvas, float[] pivot, float carrier_deg_per_s, Layer[] layers) {
    }

    private record Chain(int fps, float zoom_z, float[] center, int[] under, int hole, float hole_tint,
            float[][][] beads) {
    }

    static final class MipmappedTexture extends SimpleTexture {
        private static final int LEVELS = 4;
        private static final float LOD_BIAS = -0.5f;

        MipmappedTexture(ResourceLocation location) {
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

    private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();
    private static Definition definition;
    private static Chain chain;
    private static boolean[] under;
    private static float[] x;
    private static float[] y;
    private static float[] z;
    private static int[] order;

    private TitleLogo() {
    }

    @SubscribeEvent
    static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) TitleLogo::load);
    }

    private static void load(ResourceManager manager) {
        Definition loaded = read(manager, DEFINITION, Definition.class);
        chain = read(manager, CHAIN, Chain.class);
        for (Layer layer : loaded.layers) {
            texture(manager, layer.texture, layer.texture.startsWith("gear") ? "logo" : "intro");
        }
        for (String sprite : new String[] {"bead", "link", "shadow"}) {
            texture(manager, sprite, "intro");
        }
        int beads = chain.beads[0].length;
        under = new boolean[beads];
        for (int i : chain.under) {
            under[i] = true;
        }
        x = new float[beads];
        y = new float[beads];
        z = new float[beads];
        order = new int[beads];
        definition = loaded;
    }

    private static void texture(ResourceManager manager, String name, String folder) {
        ResourceLocation id = WFCore.id("textures/gui/title/" + folder + "/" + name + ".png");
        if (manager.getResource(id).isEmpty()) {
            throw new IllegalStateException("Missing " + id);
        }
        TEXTURES.put(name, id);
        Minecraft.getInstance().getTextureManager().register(id, new MipmappedTexture(id));
    }

    private static <T> T read(ResourceManager manager, ResourceLocation id, Class<T> type) {
        try (Reader reader = manager.openAsReader(id)) {
            return new Gson().fromJson(reader, type);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + id, e);
        }
    }

    static boolean ready() {
        return definition != null;
    }

    /** Seconds from the first to the last frame. */
    static float built() {
        return (definition.frames - 1f) / definition.fps;
    }

    /** Canvas fitted into fractions of the window; GUI units per canvas px. */
    static float fit(int width, int height, float maxHeight, float maxWidth) {
        return Math.min(maxHeight * height / definition.canvas[1], maxWidth * width / definition.canvas[0]);
    }

    static float menuScale(int width, int height) {
        return fit(width, height, HEIGHT, MAX_WIDTH);
    }

    static float menuTop(int height) {
        return TOP * height;
    }

    static float topOf(float middle, float scale) {
        return middle - definition.canvas[1] * scale / 2;
    }

    /** Menu place. */
    static void render(GuiGraphics graphics, int width, int height, float seconds) {
        render(graphics, width, menuTop(height), menuScale(width, height), seconds);
    }

    /** Centred across {@code width}; {@code seconds} since the first frame. */
    static void render(GuiGraphics graphics, int width, float top, float scale, float seconds) {
        Definition d = definition;
        float frame = Math.min(seconds * d.fps, d.frames - 1);
        int a = (int) frame;
        int b = Math.min(a + 1, d.frames - 1);
        float k = frame - a;
        float carrier = d.carrier_deg_per_s * Math.max(0, seconds - built());
        float cos = Mth.cos(carrier * Mth.DEG_TO_RAD);
        float sin = Mth.sin(carrier * Mth.DEG_TO_RAD);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate((width - d.canvas[0] * scale) / 2, top, 0);
        pose.scale(scale, scale, 1);
        beads(seconds);
        for (Layer layer : d.layers) {
            if (layer.texture.equals("tag")) {
                chain(graphics, true);
            }
            float alpha = Mth.lerp(k, layer.opacity[a], layer.opacity[b]);
            if (alpha <= 0) {
                continue;
            }
            pose.pushPose();
            float px = Mth.lerp(k, layer.pos[a][0], layer.pos[b][0]);
            float py = Mth.lerp(k, layer.pos[a][1], layer.pos[b][1]);
            if (layer.orbit) {
                float dx = px - d.pivot[0];
                float dy = py - d.pivot[1];
                px = d.pivot[0] + dx * cos - dy * sin;
                py = d.pivot[1] + dx * sin + dy * cos;
            }
            pose.translate(px, py, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(k, layer.rot[a], layer.rot[b]) + carrier * layer.turn));
            pose.scale(Mth.lerp(k, layer.scale[a][0], layer.scale[b][0]),
                    Mth.lerp(k, layer.scale[a][1], layer.scale[b][1]), 1);
            pose.translate(-layer.anchor[0], -layer.anchor[1], 0);
            blit(graphics, layer.texture, d.canvas[0], d.canvas[1], 1, alpha);
            pose.popPose();
        }
        chain(graphics, false);
        graphics.setColor(1, 1, 1, 1);
        pose.popPose();
    }

    private static void beads(float seconds) {
        float frame = Math.min(seconds * chain.fps, chain.beads.length - 1);
        int a = (int) frame;
        float[][] from = chain.beads[a];
        float[][] to = chain.beads[Math.min(a + 1, chain.beads.length - 1)];
        for (int i = 0; i < from.length; i++) {
            x[i] = Mth.lerp(frame - a, from[i][0], to[i][0]);
            y[i] = Mth.lerp(frame - a, from[i][1], to[i][1]);
            z[i] = Math.max(0, Mth.lerp(frame - a, from[i][2], to[i][2]));
            // insertion sort by (height step, index)
            int j = i;
            while (j > 0 && step(order[j - 1]) > step(i)) {
                order[j] = order[j - 1];
                j--;
            }
            order[j] = i;
        }
    }

    private static int step(int bead) {
        return (int) (z[bead] / 20);
    }

    private static void chain(GuiGraphics graphics, boolean below) {
        for (int i = 0; i < x.length; i++) {
            if (under[i] == below && i != chain.hole) {
                float offset = 7 + 0.35f * z[i];
                float radius = 13 + 0.12f * z[i];
                float size = SHADOW * radius / 32;
                sprite(graphics, "shadow", x[i] + offset, y[i] + offset, size, size, 0, 1,
                        (float) Math.pow(13 / radius, 1.5));
            }
        }
        for (int i : order) {
            int n = (i + 1) % x.length;
            if ((under[i] || under[n]) == below) {
                float dx = viewX(i) - viewX(n);
                float dy = viewY(i) - viewY(n);
                sprite(graphics, "link", (viewX(i) + viewX(n)) / 2, (viewY(i) + viewY(n)) / 2,
                        SPRITE * Mth.sqrt(dx * dx + dy * dy) / LINK_LENGTH, SPRITE * zoom(i), (float) Math.atan2(dy, dx),
                        1, 1);
            }
            if (under[i] == below) {
                sprite(graphics, "bead", viewX(i), viewY(i), SPRITE * zoom(i), SPRITE * zoom(i), 0,
                        i == chain.hole ? chain.hole_tint : 1, 1);
            }
        }
    }

    private static float zoom(int bead) {
        return 1 + z[bead] / chain.zoom_z;
    }

    private static float viewX(int bead) {
        return chain.center[0] + (x[bead] - chain.center[0]) * zoom(bead);
    }

    private static float viewY(int bead) {
        return chain.center[1] + (y[bead] - chain.center[1]) * zoom(bead);
    }

    private static void sprite(GuiGraphics graphics, String texture, float x, float y, float w, float h, float angle,
            float tint, float alpha) {
        PoseStack pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y, 0);
        if (angle != 0) {
            pose.mulPose(Axis.ZP.rotation(angle));
        }
        pose.scale(w, h, 1);
        pose.translate(-0.5f, -0.5f, 0);
        blit(graphics, texture, 1, 1, tint, alpha);
        pose.popPose();
    }

    private static void blit(GuiGraphics graphics, String texture, int w, int h, float tint, float alpha) {
        ResourceLocation id = TEXTURES.get(texture);
        Minecraft.getInstance().getTextureManager().getTexture(id).setFilter(true, true);
        graphics.setColor(tint, tint, tint, alpha);
        graphics.blit(id, 0, 0, 0, 0, w, h, w, h);
    }
}
