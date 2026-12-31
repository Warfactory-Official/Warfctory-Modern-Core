package com.norwood.wfcore.gunworks.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.gunworks.PowderShape;
import com.norwood.wfcore.gunworks.StampingPressMachine;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.StaticMesh;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.texture.VariantUv;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import static com.norwood.wfcore.gunworks.client.StampingPressRenderer.*;

/**
 * Stamping Press on powder: the shoe pushes the last compacts off and fills the die behind it, the slide presses, the lower
 * punches lift the compacts out.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class PowderSet {

    /** As in tools/gunworks_models.py. */
    static final float PINION = 0.085F;
    private static final float SHOE = 0.67F, PARKED = 1.42F, HOPPER = 1.66F, IN_SHOE = 2.335F, IN_HOPPER = 3.3F, DIE_FOOT = 2.11F;
    private static final float LOW = -SHOE;
    /** Of a pressing. */
    private static final float OVER = 0.2F, SHAKEN = 0.28F, BACK = 0.48F, SLIDES = 0.3F, DROPS = 0.06F, LIFTS = 0.8F, LIFTED = 0.89F;
    private static final float DEPTH = 0.075F, PUNCH = 0.078F;
    private static final int STATIONS = 4, ABREAST = 3;
    private static final int STEEL = 0xFF9298A0, TOOL = 0xFFB4BAC4;
    private static final float GRAIN = 0.035F;

    private enum Part {
        PIECE, ROW, PRESSING, HEAP, HEAP_ROW, DIE, LOWER, UPPER, FILL, SHOE_POWDER, HOPPER_POWDER
    }

    private record Key(Part part, PowderShape shape, int place, int row) {}

    private static final Map<Key, GemRenderGltfModel> MESHES = new HashMap<>();
    private static final Map<PowderShape, Tooling> TOOLINGS = new HashMap<>();

    /**
     * @param x, z rim of a piece about its middle, by rising angle
     * @param rows by stroke direction; first = next to the shoe
     */
    private record Tooling(float[] x, float[] z, float hole, float high, int rows, int across) {

        static Tooling of(PowderShape shape) {
            return switch (shape) {
                case BILLET -> slab(0.09F, 0.062F, 0.045F, 1, 1);
                case PLATE -> slab(0.095F, 0.095F, 0.016F, 1, 1);
                case ROD -> slab(0.026F, 0.095F, 0.036F, 2, 1);
                case RING -> round(20, 0.05F, 0.031F, 0.028F, 2, 2);
                case ROUND -> round(12, 0.03F, 0, 0.045F, 3, 3);
                case SMALL_GEAR -> gear(10, 0.066F, 0.084F, 0.024F, 0.034F);
                case GEAR -> gear(14, 0.085F, 0.106F, 0.034F, 0.042F);
            };
        }

        private static Tooling slab(float x, float z, float high, int along, int across) {
            float c = 0.012F;
            return new Tooling(new float[] { x, x, x - c, c - x, -x, -x, c - x, x - c }, new float[] { c - z, z - c, z, z, z - c, c - z, -z, -z },
                    0, high, STATIONS * along, ABREAST * across);
        }

        private static Tooling round(int sides, float r, float hole, float high, int along, int across) {
            float[] x = new float[sides], z = new float[sides];
            for (int i = 0; i < sides; i++) {
                x[i] = r * Mth.cos(Mth.TWO_PI * i / sides);
                z[i] = r * Mth.sin(Mth.TWO_PI * i / sides);
            }
            return new Tooling(x, z, hole, high, STATIONS * along, ABREAST * across);
        }

        private static Tooling gear(int teeth, float root, float tip, float hole, float high) {
            float[] x = new float[teeth * 4], z = new float[x.length], at = { 0.14F, 0.36F, 0.64F, 0.86F };
            for (int i = 0; i < x.length; i++) {
                float a = Mth.TWO_PI * (i / 4 + at[i % 4]) / teeth, r = i % 4 == 1 || i % 4 == 2 ? tip : root;
                x[i] = r * Mth.cos(a);
                z[i] = r * Mth.sin(a);
            }
            return new Tooling(x, z, hole, high, STATIONS, ABREAST);
        }

        float wide() {
            float most = 0;
            for (float v : x) {
                most = Math.max(most, v);
            }
            return 2 * most;
        }

        float pitchX() {
            return STATIONS * PITCH / rows;
        }

        float pitchZ() {
            return ABREAST * StampingPressRenderer.ROW / across;
        }

        float inDie(int row) {
            return STATIONS * PITCH / 2 - (row + 0.5F) * pitchX();
        }

        float abreast(int n) {
            return (n + 0.5F) * pitchZ() - across * pitchZ() / 2;
        }

        /** Rim along a direction. */
        float reach(float a) {
            float dx = Mth.cos(a), dz = Mth.sin(a);
            for (int i = 0; i < x.length; i++) {
                int j = (i + 1) % x.length;
                float ex = x[j] - x[i], ez = z[j] - z[i], over = dx * ez - dz * ex;
                float r = (x[i] * ez - z[i] * ex) / over, s = (x[i] * dz - z[i] * dx) / over;
                if (over != 0 && r > 0 && s >= -1e-4F && s <= 1.0001F) {
                    return r;
                }
            }
            return x[0];
        }
    }

    private PowderSet() {}

    @SubscribeEvent
    static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            MESHES.values().forEach(DirectRenderer::release);
            MESHES.clear();
        });
    }

    /** Middle of the shoe from the middle of the die. */
    static float shoe(float stroke) {
        float shaken = stroke > OVER && stroke < SHAKEN ? 0.012F * (1 - Mth.cos(Mth.TWO_PI * 2 * (stroke - OVER) / (SHAKEN - OVER))) : 0;
        return PARKED * (1 - GunworksRenderer.ease(stroke, 0, OVER) * (1 - GunworksRenderer.ease(stroke, SHAKEN, BACK))) + shaken;
    }

    /** @param punch foot of the slide */
    static void draw(StampingPressMachine press, float stroke, float punch, Matrix4f model, int light) {
        PowderShape shape = press.getShape();
        Tooling cut = tooling(shape);
        Matrix4f die = new Matrix4f(model).translate(0, BED, DIE_Z);
        submit(new Key(Part.DIE, shape, 0, 0), die, STEEL, light);
        submit(new Key(Part.UPPER, shape, 0, 0), new Matrix4f(model).translate(0, punch, DIE_Z), TOOL, light);
        boolean shut = press.isShut();
        float lift = shut ? DEPTH * (GunworksRenderer.ease(stroke, LIFTS, LIFTED) - 1) : 0;
        boolean powder = PowderShape.ofCompact(press.getMaking()) != null;
        int colour = powder ? press.getColour() : 0;
        if (powder && !shut && stroke >= OVER) {
            submit(new Key(Part.FILL, shape, 0, 0), new Matrix4f(die).translate(0, -0.003F, 0), colour, light);
        } else {
            submit(new Key(Part.LOWER, shape, 0, 0), new Matrix4f(die).translate(0, lift - 0.001F, 0), TOOL, light);
        }
        if (powder) {
            submit(new Key(Part.SHOE_POWDER, shape, 0, 0), new Matrix4f(model).translate(shoe(stroke), IN_SHOE, DIE_Z), colour, light);
            submit(new Key(Part.HOPPER_POWDER, shape, 0, 0), new Matrix4f(model).translate(HOPPER, IN_HOPPER, DIE_Z), colour, light);
        }

        float front = stroke >= OVER ? LOW : shoe(stroke) - SHOE, before = 0, first = 0;
        StampingPressMachine.Batch[] batches = press.getBatches();
        for (int b = 0; b < batches.length; b++) {
            StampingPressMachine.Batch batch = batches[b];
            if (batch == null) {
                continue;
            }
            Tooling piece = tooling(batch.shape());
            if (b == 0) {
                first = piece.rows * piece.wide();
                if (shut || stroke == 0) {
                    submit(new Key(Part.PRESSING, batch.shape(), 0, 0), new Matrix4f(die).translate(0, lift, 0), batch.colour(), light);
                    continue;
                }
            }
            if (b > 0 && LOW - before - piece.wide() / 2 < EDGE) {
                submit(new Key(Part.HEAP, batch.shape(), batch.place(), 0), model, batch.colour(), light);
                continue;
            }
            for (int row = 0; row < piece.rows; row++) {
                float along = before + (row + 0.5F) * piece.wide(), rests = b == 0 ? piece.inDie(row) : LOW - along;
                // The pressing in the die is not in the queue on the table yet.
                float x = shut ? rests : Math.min(rests, front - along - (b == 0 ? 0 : first));
                if (x >= EDGE) {
                    submit(new Key(Part.ROW, batch.shape(), 0, row), new Matrix4f(die).translate(x, 0, 0), batch.colour(), light);
                } else if (rests < EDGE) {
                    submit(new Key(Part.HEAP_ROW, batch.shape(), batch.place(), row), model, batch.colour(), light);
                } else {
                    float edge = OVER * unease((PARKED - SHOE - EDGE - along - (b == 0 ? 0 : first)) / PARKED);
                    leave(piece, batch, row, (stroke - edge) / SLIDES, (stroke - edge - SLIDES) / DROPS, model, light);
                }
            }
            before += b == 0 ? 0 : piece.rows * piece.wide();
        }
        for (StampingPressMachine.Batch batch : press.getHeap()) {
            if (batch != null) {
                submit(new Key(Part.HEAP, batch.shape(), batch.place(), 0), model, batch.colour(), light);
            }
        }
    }

    /** Inverse of the smoothstep. */
    private static float unease(float y) {
        return 0.5F - (float) Math.sin(Math.asin(1 - 2 * Math.clamp(y, 0, 1)) / 3);
    }

    private static void leave(Tooling piece, StampingPressMachine.Batch batch, int row, float slides, float falls, Matrix4f model, int light) {
        if (falls >= 1) {
            submit(new Key(Part.HEAP_ROW, batch.shape(), batch.place(), row), model, batch.colour(), light);
            return;
        }
        float on = SLIDE * Mth.square(Math.clamp(slides, 0, 1));
        Matrix4f at = new Matrix4f().translation(EDGE - on * Mth.cos(SLOPE), BED - on * Mth.sin(SLOPE), DIE_Z).rotateZ(SLOPE * Math.min(1, on / PITCH));
        if (falls <= 0) {
            submit(new Key(Part.ROW, batch.shape(), 0, row), new Matrix4f(model).mul(at), batch.colour(), light);
            return;
        }
        Matrix4f[] lands = landing(batch.shape(), batch.place(), row);
        for (int n = 0; n < lands.length; n++) {
            Matrix4f from = new Matrix4f(at).translate(0, 0, piece.abreast(n));
            Quaternionf turn = from.getUnnormalizedRotation(new Quaternionf()).slerp(lands[n].getUnnormalizedRotation(new Quaternionf()), falls);
            Vector3f to = from.getTranslation(new Vector3f()).lerp(lands[n].getTranslation(new Vector3f()), falls);
            submit(new Key(Part.PIECE, batch.shape(), 0, 0), new Matrix4f(model).translate(to).rotate(turn), batch.colour(), light);
        }
    }

    private static Matrix4f[] landing(PowderShape shape, int place, int row) {
        Tooling piece = tooling(shape);
        RandomSource random = RandomSource.create(31L * place + row);
        random.nextFloat();
        Matrix4f[] lands = new Matrix4f[piece.across];
        float half = piece.wide() / 2;
        for (int n = 0; n < lands.length; n++) {
            lands[n] = new Matrix4f().translation(-3.8F + Mth.randomBetween(random, -0.44F + half, 0.44F - half),
                    0.505F + 0.03F * (place + random.nextFloat()), DIE_Z + Mth.randomBetween(random, -0.54F + half, 0.54F - half))
                    .rotateY(random.nextFloat() * Mth.TWO_PI).rotateX(Mth.randomBetween(random, -0.2F, 0.2F)).rotateZ(Mth.randomBetween(random, -0.2F, 0.2F));
        }
        return lands;
    }

    private static Tooling tooling(PowderShape shape) {
        return TOOLINGS.computeIfAbsent(shape, Tooling::of);
    }

    private static void submit(Key key, Matrix4f at, int colour, int light) {
        GemRenderGltfModel mesh = MESHES.computeIfAbsent(key, PowderSet::build);
        DirectRenderer.submit(mesh, null, 0, at, light, OverlayTexture.NO_OVERLAY, colour, DirectPass.LEVEL, VariantUv.NONE, Workpiece.PLAIN, DrawLook.BODY);
    }

    //////////////////// meshes ////////////////////

    private static GemRenderGltfModel build(Key key) {
        StaticMesh.Builder mesh = StaticMesh.builder("powder_" + key.part.name().toLowerCase(java.util.Locale.ROOT));
        mesh.section("metal", StaticMesh.Alpha.OPAQUE, false);
        Tooling cut = tooling(key.shape);
        switch (key.part) {
            case PIECE -> piece(new Sink(mesh, new Matrix4f()), cut);
            case ROW -> row(mesh, cut, 0);
            case PRESSING -> {
                for (int r = 0; r < cut.rows; r++) {
                    row(mesh, cut, cut.inDie(r));
                }
            }
            case HEAP_ROW -> heap(mesh, key, key.row);
            case HEAP -> {
                for (int r = 0; r < cut.rows; r++) {
                    heap(mesh, key, r);
                }
            }
            case LOWER, FILL -> {
                RandomSource random = RandomSource.create(5);
                for (Matrix4f at : cavities(cut)) {
                    cap(new Sink(mesh, at), cut, 0, 0, true, key.part == Part.FILL ? random : null, 0.86F);
                }
            }
            case UPPER -> {
                for (Matrix4f at : cavities(cut)) {
                    Sink sink = new Sink(mesh, at);
                    walls(sink, cut, 0, -PUNCH, 0, 0, 0.8F);
                    cap(sink, cut, 0, -PUNCH, false, null, 1);
                }
            }
            case DIE -> die(mesh, cut);
            case SHOE_POWDER -> grains(mesh, SHOE - 0.031F, 0.359F);
            case HOPPER_POWDER -> grains(mesh, 0.389F, 0.389F);
        }
        return mesh.build();
    }

    private record Sink(StaticMesh.Builder mesh, Matrix4f at) {

        int vertex(float x, float y, float z, float nx, float ny, float nz, float shade) {
            Vector3f p = at.transformPosition(x, y, z, new Vector3f()), n = at.transformDirection(nx, ny, nz, new Vector3f()).normalize();
            int c = (int) (255 * Math.clamp(shade, 0, 1));
            return mesh.vertex(p.x, p.y, p.z, 0.5F, 0.5F, n.x, n.y, n.z, FastColor.ARGB32.color(255, c, c, c));
        }

        /** Flat, corners anticlockwise from outside. */
        void flat(float shade, float... p) {
            Vector3f a = new Vector3f(p[6] - p[0], p[7] - p[1], p[8] - p[2]), n = new Vector3f(p[9] - p[3], p[10] - p[4], p[11] - p[5]);
            a.cross(n, n);
            int[] v = new int[4];
            for (int i = 0; i < 4; i++) {
                v[i] = vertex(p[3 * i], p[3 * i + 1], p[3 * i + 2], n.x, n.y, n.z, shade);
            }
            mesh.quad(v[0], v[1], v[2], v[3]);
        }
    }

    private static void row(StaticMesh.Builder mesh, Tooling cut, float x) {
        for (int n = 0; n < cut.across; n++) {
            piece(new Sink(mesh, new Matrix4f().translation(x, 0, cut.abreast(n))), cut);
        }
    }

    private static void heap(StaticMesh.Builder mesh, Key key, int row) {
        for (Matrix4f at : landing(key.shape, key.place, row)) {
            piece(new Sink(mesh, at), tooling(key.shape));
        }
    }

    private static List<Matrix4f> cavities(Tooling cut) {
        List<Matrix4f> all = new ArrayList<>();
        for (int r = 0; r < cut.rows; r++) {
            for (int n = 0; n < cut.across; n++) {
                all.add(new Matrix4f().translation(cut.inDie(r), 0, cut.abreast(n)));
            }
        }
        return all;
    }

    private static void piece(Sink sink, Tooling cut) {
        float bevel = Math.min(0.005F, cut.high / 4);
        walls(sink, cut, 0, 0, cut.high - bevel, 0, 0.8F);
        walls(sink, cut, 0, cut.high - bevel, cut.high, bevel, 1);
        cap(sink, cut, bevel, cut.high, true, null, 0.92F);
        cap(sink, cut, 0, 0, false, null, 0.7F);
    }

    /** @param narrow taken off the radius at the top */
    private static void walls(Sink sink, Tooling cut, float inset, float low, float high, float narrow, float shade) {
        int sides = cut.x.length;
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            float ri = (float) Mth.length(cut.x[i], cut.z[i]), rj = (float) Mth.length(cut.x[j], cut.z[j]);
            float a0 = 1 - inset / ri, a1 = 1 - (inset + narrow) / ri, b0 = 1 - inset / rj, b1 = 1 - (inset + narrow) / rj;
            sink.flat(shade, cut.x[j] * b0, low, cut.z[j] * b0, cut.x[i] * a0, low, cut.z[i] * a0,
                    cut.x[i] * a1, high, cut.z[i] * a1, cut.x[j] * b1, high, cut.z[j] * b1);
            if (cut.hole > 0) {
                float hi = cut.hole / ri, hj = cut.hole / rj;
                sink.flat(shade * 0.7F, cut.x[i] * hi, low, cut.z[i] * hi, cut.x[j] * hj, low, cut.z[j] * hj,
                        cut.x[j] * hj, high, cut.z[j] * hj, cut.x[i] * hi, high, cut.z[i] * hi);
            }
        }
    }

    private static void cap(Sink sink, Tooling cut, float inset, float y, boolean up, RandomSource grain, float shade) {
        int sides = cut.x.length;
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            float ri = (float) Mth.length(cut.x[i], cut.z[i]), rj = (float) Mth.length(cut.x[j], cut.z[j]), ai = 1 - inset / ri, aj = 1 - inset / rj, hi = cut.hole / ri, hj = cut.hole / rj;
            float s = grain == null ? shade : shade * Mth.randomBetween(grain, 0.8F, 1.1F);
            int a = up ? i : j, b = up ? j : i;
            float ka = up ? ai : aj, kb = up ? aj : ai, ha = up ? hi : hj, hb = up ? hj : hi, ny = up ? 1 : -1;
            sink.mesh.quad(sink.vertex(cut.x[a] * ka, y, cut.z[a] * ka, 0, ny, 0, s), sink.vertex(cut.x[a] * ha, y, cut.z[a] * ha, 0, ny, 0, s),
                    sink.vertex(cut.x[b] * hb, y, cut.z[b] * hb, 0, ny, 0, s), sink.vertex(cut.x[b] * kb, y, cut.z[b] * kb, 0, ny, 0, s));
        }
    }

    /** Plate with a cavity a piece, core pins standing in the holes. */
    private static void die(StaticMesh.Builder mesh, Tooling cut) {
        float hx = cut.pitchX() / 2, hz = cut.pitchZ() / 2;
        TreeSet<Float> turns = new TreeSet<>();
        for (int i = 0; i < cut.x.length; i++) {
            turns.add((float) Mth.positiveModulo((float) Math.atan2(cut.z[i], cut.x[i]), Mth.TWO_PI));
        }
        for (int i = 0; i < 4; i++) {
            turns.add(Mth.positiveModulo((float) Math.atan2(i < 2 ? hz : -hz, i % 2 == 0 ? hx : -hx), Mth.TWO_PI));
        }
        Float[] at = turns.toArray(Float[]::new);
        for (Matrix4f place : cavities(cut)) {
            Sink sink = new Sink(mesh, place);
            for (int i = 0; i < at.length; i++) {
                float a = at[i], b = at[(i + 1) % at.length], ca = Mth.cos(a), sa = Mth.sin(a), cb = Mth.cos(b), sb = Mth.sin(b);
                float oa = Math.min(hx / Math.max(Math.abs(ca), 1e-5F), hz / Math.max(Math.abs(sa), 1e-5F)), ob = Math.min(hx / Math.max(Math.abs(cb), 1e-5F), hz / Math.max(Math.abs(sb), 1e-5F));
                float ia = cut.reach(a), ib = cut.reach(b);
                sink.mesh.quad(sink.vertex(ca * oa, 0, sa * oa, 0, 1, 0, 1), sink.vertex(ca * ia, 0, sa * ia, 0, 1, 0, 1),
                        sink.vertex(cb * ib, 0, sb * ib, 0, 1, 0, 1), sink.vertex(cb * ob, 0, sb * ob, 0, 1, 0, 1));
                sink.flat(0.4F, ca * ia, -DEPTH, sa * ia, cb * ib, -DEPTH, sb * ib, cb * ib, 0, sb * ib, ca * ia, 0, sa * ia);
                if (cut.hole > 0) {
                    float h = cut.hole;
                    sink.flat(0.5F, cb * h, -DEPTH, sb * h, ca * h, -DEPTH, sa * h, ca * h, -0.001F, sa * h, cb * h, -0.001F, sb * h);
                    sink.mesh.quad(sink.vertex(ca * h, -0.001F, sa * h, 0, 1, 0, 0.9F), sink.vertex(0, -0.001F, 0, 0, 1, 0, 0.9F),
                            sink.vertex(0, -0.001F, 0, 0, 1, 0, 0.9F), sink.vertex(cb * h, -0.001F, sb * h, 0, 1, 0, 0.9F));
                }
            }
        }
        Sink sink = new Sink(mesh, new Matrix4f());
        float x = STATIONS * PITCH / 2, z = ABREAST * StampingPressRenderer.ROW / 2, x0 = -0.66F, x1 = 0.62F, z1 = 0.42F, low = DIE_FOOT - BED;
        for (float[] r : new float[][] { { x0, -z1, x1, -z }, { x0, z, x1, z1 }, { x0, -z, -x, z }, { x, -z, x1, z } }) {
            sink.flat(0.85F, r[0], 0, r[1], r[0], 0, r[3], r[2], 0, r[3], r[2], 0, r[1]);
        }
        sink.flat(0.7F, x1, low, -z1, x0, low, -z1, x0, 0, -z1, x1, 0, -z1);
        sink.flat(0.7F, x0, low, z1, x1, low, z1, x1, 0, z1, x0, 0, z1);
        sink.flat(0.7F, x0, low, -z1, x0, low, z1, x0, 0, z1, x0, 0, -z1);
        sink.flat(0.7F, x1, low, z1, x1, low, -z1, x1, 0, -z1, x1, 0, z1);
    }

    private static void grains(StaticMesh.Builder mesh, float x, float z) {
        int along = Math.round(2 * x / GRAIN), across = Math.round(2 * z / GRAIN);
        RandomSource random = RandomSource.create(11);
        float[][] high = new float[along + 1][across + 1];
        for (int i = 0; i <= along; i++) {
            for (int k = 0; k <= across; k++) {
                high[i][k] = Mth.randomBetween(random, -0.009F, 0.009F);
            }
        }
        Sink sink = new Sink(mesh, new Matrix4f());
        for (int i = 0; i < along; i++) {
            for (int k = 0; k < across; k++) {
                float x0 = x * (2F * i / along - 1), x1 = x * (2F * (i + 1) / along - 1), z0 = z * (2F * k / across - 1), z1 = z * (2F * (k + 1) / across - 1);
                sink.flat(Mth.randomBetween(random, 0.7F, 0.95F), x0, high[i][k], z0, x0, high[i][k + 1], z1, x1, high[i + 1][k + 1], z1, x1, high[i + 1][k], z0);
            }
        }
    }
}
