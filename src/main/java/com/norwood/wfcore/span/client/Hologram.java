package com.norwood.wfcore.span.client;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Span-laying preview primitives, world space (pose already camera-relative). */
public final class Hologram {

    public static final int VALID = 0x40C8FF, INVALID = 0xFF4040, LOOSE = 0xFFB030;
    public static final float INFLATE = 0.03f;
    /** Label glyph px -> radians: constant on-screen size. */
    private static final float LABEL_RAD = 0.003f;
    private static final float LABEL_LIFT = 24;

    private Hologram() {}

    public static float alpha(long gameTime, float partialTick) {
        return 0.18f + 0.12f * (0.5f + 0.5f * Mth.sin((gameTime + partialTick) * 0.2f));
    }

    /** Box of half-width {@code r} along {@code a -> b}; {@code rings} = segment boundaries drawn; caps = end faces. */
    public static void box(Matrix4f m, MultiBufferSource buffers, Vec3 a, Vec3 b, float r, int rings, int rgb,
                           float alpha, boolean caps) {
        Vec3 d = b.subtract(a);
        float len = (float) d.length();
        if (len < 1e-3f) return;
        Vector3f f = new Vector3f((float) d.x, (float) d.y, (float) d.z).div(len);
        Vector3f x = new Vector3f(0, 1, 0).cross(f);
        if (x.lengthSquared() < 1e-6f) x.set(1, 0, 0);
        x.normalize().mul(r);
        Vector3f y = new Vector3f(f).cross(x).normalize().mul(r);
        Vector3f o = new Vector3f((float) a.x, (float) a.y, (float) a.z), e = new Vector3f((float) b.x, (float) b.y, (float) b.z);
        Vector3f[] c0 = corners(o, x, y), c1 = corners(e, x, y);
        float cr = (rgb >> 16 & 255) / 255f, cg = (rgb >> 8 & 255) / 255f, cb = (rgb & 255) / 255f;

        VertexConsumer q = buffers.getBuffer(RenderType.debugQuads());
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            quad(q, m, c0[i], c0[j], c1[j], c1[i], cr, cg, cb, alpha);
        }
        if (caps) {
            quad(q, m, c0[0], c0[1], c0[2], c0[3], cr, cg, cb, alpha);
            quad(q, m, c1[0], c1[1], c1[2], c1[3], cr, cg, cb, alpha);
        }

        VertexConsumer l = buffers.getBuffer(RenderType.lines());
        for (int i = 0; i < 4; i++) {
            line(l, m, c0[i], c1[i], f, cr, cg, cb);
            ring(l, m, c0, i, cr, cg, cb);
            ring(l, m, c1, i, cr, cg, cb);
        }
        for (int k = 1; k < rings; k++) {
            Vector3f at = new Vector3f(o).lerp(e, (float) k / rings);
            Vector3f[] ck = corners(at, x, y);
            for (int i = 0; i < 4; i++) ring(l, m, ck, i, cr, cg, cb);
        }
    }

    /** Cube of half-width {@code r} centred on {@code c}. */
    public static void cube(Matrix4f m, MultiBufferSource buffers, Vec3 c, float r, int rgb, float alpha) {
        box(m, buffers, c.add(0, -r, 0), c.add(0, r, 0), r, 0, rgb, alpha, true);
    }

    public static void label(PoseStack pose, MultiBufferSource buffers, Camera camera, Vec3 at, Component text,
                             int rgb) {
        Font font = Minecraft.getInstance().font;
        pose.pushPose();
        float k = LABEL_RAD * (float) at.distanceTo(camera.getPosition());
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(camera.rotation());
        pose.scale(k, -k, k);
        float w = -font.width(text) / 2f;
        font.drawInBatch(text, w, -LABEL_LIFT, 0xFF000000 | rgb, false, pose.last().pose(), buffers,
                Font.DisplayMode.SEE_THROUGH, 0x60000000, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    public static void flush(MultiBufferSource.BufferSource buffers) {
        buffers.endBatch(RenderType.debugQuads());
        buffers.endBatch(RenderType.lines());
        buffers.endBatch();
    }

    private static Vector3f[] corners(Vector3f c, Vector3f x, Vector3f y) {
        return new Vector3f[] {
                new Vector3f(c).add(x).add(y), new Vector3f(c).sub(x).add(y),
                new Vector3f(c).sub(x).sub(y), new Vector3f(c).add(x).sub(y) };
    }

    private static void quad(VertexConsumer q, Matrix4f m, Vector3f a, Vector3f b, Vector3f c, Vector3f d,
                             float r, float g, float bl, float alpha) {
        for (Vector3f v : new Vector3f[] { a, b, c, d }) q.addVertex(m, v.x, v.y, v.z).setColor(r, g, bl, alpha);
    }

    private static void ring(VertexConsumer l, Matrix4f m, Vector3f[] c, int i, float r, float g, float b) {
        Vector3f p = c[i], q = c[(i + 1) % 4];
        line(l, m, p, q, new Vector3f(q).sub(p).normalize(), r, g, b);
    }

    private static void line(VertexConsumer l, Matrix4f m, Vector3f a, Vector3f b, Vector3f n, float r, float g,
                             float bl) {
        l.addVertex(m, a.x, a.y, a.z).setColor(r, g, bl, 0.9f).setNormal(n.x, n.y, n.z);
        l.addVertex(m, b.x, b.y, b.z).setColor(r, g, bl, 0.9f).setNormal(n.x, n.y, n.z);
    }
}
