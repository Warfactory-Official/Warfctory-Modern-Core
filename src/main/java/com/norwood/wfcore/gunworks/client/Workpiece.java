package com.norwood.wfcore.gunworks.client;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

import com.mojang.blaze3d.platform.NativeImage;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.gunworks.Toolpath;
import com.wf.gemrender.direct.DirectPass;
import com.wf.gemrender.direct.DirectRenderer;
import com.wf.gemrender.direct.DrawLook;
import com.wf.gemrender.direct.StaticMesh;
import com.wf.gemrender.direct.TextureSlots;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.gemrender.texture.VariantUv;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Metal on its way from a plain blank to the item being made: relief out of the item's picture, laid along X. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class Workpiece {

    static final TextureSlots PLAIN = TextureSlots.all(ResourceLocation.withDefaultNamespace("textures/misc/white.png"));
    private static final int STEPS = 8, KEPT = 256;
    /** Longest part, m. */
    private static final float LONGEST = 0.26F, FILLS = 0.92F;
    private static final float SPECK = 0.12F, FOOT = 0.45F;
    /** Runs up to this share of the length are round. */
    private static final float ROUND = 0.3F, GROOVED = 0.16F, DRILLED = 0.09F, HOLE = 0.022F;
    private static final int SKIN = 0xFF7E8288, FLOOR = 0xFF9AA1AA, METAL = 0xFFD6DBE2, SHEET = 0xFFA6ACB4;
    private static final Map<Item, Picture> PICTURES = new HashMap<>();
    private static final Map<Key, Workpiece> PIECES = new HashMap<>();
    private static final Map<Stage, GemRenderGltfModel> MESHES = new LinkedHashMap<>(64, 0.75F, true);

    /**
     * @param x    half length, m
     * @param z    half width
     * @param high above the bed
     * @param part highest point of the finished part
     * @param cells of the relief, along x
     */
    record Blank(float x, float z, float high, float part, int cells) {}

    private record Key(Item item, Blank blank) {}

    /**
     * @param path   null = pressed
     * @param copies places of the piece, told apart by identity
     */
    private record Stage(Workpiece piece, @Nullable Toolpath path, int at, Matrix4f[] copies) {}

    private static final Matrix4f[] ONE = { new Matrix4f() };

    /** Strokes from sheet to part: drawn deeper and deeper, then cut free. */
    static final int STROKES = 4;

    private final Blank blank;
    private final int columns, rows;
    /** By cell: height, m, brightness, sideways lean of the surface. */
    private final float[] relief, shade, lean;

    private Workpiece(Picture picture, Blank blank) {
        this.blank = blank;
        columns = blank.cells;
        rows = Math.max(12, Math.round(columns * blank.z / blank.x));
        relief = new float[columns * rows];
        shade = new float[relief.length];
        lean = new float[relief.length];
        Machined part = Machined.of(picture);
        float metre = Math.min(Math.min(LONGEST, 2 * blank.x * FILLS) / picture.length, 2 * blank.z * FILLS / picture.width);
        int wide = Math.round(picture.length * metre / (2 * blank.x) * columns), deep = Math.max(3, Math.round(picture.width * metre / (2 * blank.z) * rows));
        int left = (columns - wide) / 2, back = (rows - deep) / 2;
        for (int s = 0; s < part.levels.length; s++) {
            int from = left + Math.round(part.ends[s] * wide), to = left + Math.round(part.ends[s + 1] * wide);
            float[] level = part.levels[s];
            for (int a = 0, b; a < level.length; a = b + 1) {
                b = a;
                while (b < level.length && level[b] > 0) {
                    b++;
                }
                if (b > a) {
                    run(level, a, b, from, to, back + Math.round((float) a / level.length * deep), back + Math.round((float) b / level.length * deep), wide);
                }
            }
        }
        for (int k = 0; k < rows; k++) {
            for (int i = 0; i < columns; i++) {
                if (relief[index(i, k)] > 0 && (i == 0 || i == columns - 1 || relief[index(i - 1, k)] == 0 || relief[index(i + 1, k)] == 0)) {
                    relief[index(i, k)] *= 0.85F;
                }
            }
        }
    }

    /** One solid stretch across a segment: bands {@code a .. b} on columns {@code from .. to}, rows {@code r0 .. r1}. */
    private void run(float[] level, int a, int b, int from, int to, int r0, int r1, int wide) {
        boolean round = r1 - r0 <= ROUND * wide * blank.x / columns * rows / blank.z;
        float middle = (r0 + r1) / 2F, mean = 0;
        for (int n = a; n < b; n++) {
            mean += level[n] / (b - a);
        }
        float hole = HOLE * wide, cx = (from + to) / 2F;
        boolean drilled = !round && to - from > DRILLED * wide && r1 - r0 > 5 * hole;
        for (int k = r0; k < r1; k++) {
            int band = Mth.clamp(a + (int) ((k + 0.5F - r0) / (r1 - r0) * (b - a)), a, b - 1);
            float side = (k + 0.5F - middle) / ((r1 - r0) / 2F);
            for (int i = from; i < to; i++) {
                int n = index(i, k);
                float high = FOOT + (1 - FOOT) * (round ? mean : level[band]);
                shade[n] = round ? 0.8F + 0.2F * mean : 0.68F + 0.32F * level[band];
                if (round) {
                    boolean groove = to - from > GROOVED * wide && (i - from == 4 || i - from == 5);
                    high *= (0.3F + 0.7F * Mth.sqrt(1 - side * side)) * (groove ? 0.86F : 1);
                    lean[n] = side;
                    shade[n] *= groove ? 0.7F : 1;
                } else if (k == r0 || k == r1 - 1) {
                    high *= 0.85F;
                } else if (drilled && Mth.square(i + 0.5F - cx) + Mth.square((k + 0.5F - middle) * blank.z / rows / blank.x * columns) < hole * hole) {
                    high *= 0.3F;
                    shade[n] = 0.3F;
                }
                relief[n] = blank.part * high;
            }
        }
    }

    static Workpiece of(ItemStack making, Blank blank) {
        return PIECES.computeIfAbsent(new Key(making.getItem(), blank),
                key -> new Workpiece(PICTURES.computeIfAbsent(key.item, item -> Picture.of(making)), blank));
    }

    @SubscribeEvent
    static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> {
            MESHES.values().forEach(DirectRenderer::release);
            MESHES.clear();
            PIECES.clear();
            PICTURES.clear();
        });
    }

    private int index(int i, int k) {
        return k * columns + i;
    }

    private float x(float i) {
        return blank.x * (2 * i / columns - 1);
    }

    private float z(float k) {
        return blank.z * (2 * k / rows - 1);
    }

    /** How low a cutter gets with its middle at a place, m above the bed. */
    private float tip(float along, float across, float radius, float level) {
        float x = along * blank.x, z = across * blank.z, high = level;
        for (int k = 0; k < rows; k++) {
            for (int i = 0; i < columns; i++) {
                if (relief[index(i, k)] > high && Mth.square(x(i + 0.5F) - x) + Mth.square(z(k + 0.5F) - z) < radius * radius) {
                    high = relief[index(i, k)];
                }
            }
        }
        return high;
    }

    float tip(Toolpath path, float share, float radius) {
        return tip(path.along(share), path.across(share), radius, blank.high * (1 - path.depth(share) / path.layers()));
    }

    /** @param at middle of the blank's foot */
    void draw(Toolpath path, float share, Matrix4f at, int light) {
        int stage = share >= 1 ? path.passes() * STEPS : path.pass(share) * STEPS + (int) (path.within(share) * STEPS);
        draw(new Stage(this, path, stage, ONE), at, light);
    }

    /**
     * Sheet {@link Blank#high} thick after a number of strokes.
     *
     * @param copies the same array every time: one mesh each
     */
    void draw(int strokes, Matrix4f[] copies, Matrix4f at, int light) {
        draw(new Stage(this, null, strokes, copies), at, light);
    }

    private void draw(Stage stage, Matrix4f at, int light) {
        GemRenderGltfModel mesh = MESHES.computeIfAbsent(stage, key -> key.path == null ? press(key.at, key.copies) : cut(key.path, key.at));
        if (MESHES.size() > KEPT) {
            Iterator<GemRenderGltfModel> oldest = MESHES.values().iterator();
            DirectRenderer.release(oldest.next());
            oldest.remove();
        }
        DirectRenderer.submit(mesh, null, 0, at, light, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, DirectPass.LEVEL, VariantUv.NONE, PLAIN, DrawLook.BODY);
    }

    private GemRenderGltfModel press(int strokes, Matrix4f[] copies) {
        float[] high = new float[relief.length];
        int[] tint = new int[relief.length];
        float drawn = Math.min(1, strokes / (STROKES - 1F));
        for (int n = 0; n < relief.length; n++) {
            boolean part = relief[n] > 0;
            high[n] = !part && strokes >= STROKES ? 0 : blank.high + drawn * Math.max(0, relief[n] - blank.high);
            tint[n] = FastColor.ARGB32.lerp(part ? drawn : 0, SHEET, scaled(METAL, part ? shade[n] : 1));
        }
        return build(high, strokes == 0 ? new float[relief.length] : lean, tint, copies);
    }

    private GemRenderGltfModel cut(Toolpath path, int stage) {
        float[] high = new float[relief.length], tilt = new float[relief.length];
        int[] tint = new int[relief.length];
        int pass = stage / STEPS;
        float within = (float) (stage % STEPS) / STEPS;
        for (int k = 0; k < rows; k++) {
            for (int i = 0; i < columns; i++) {
                int n = index(i, k), taken = path.taken((2F * i + 1) / columns - 1, (2F * k + 1) / rows - 1, pass, within);
                float level = blank.high * (1 - (float) taken / path.layers());
                boolean done = taken > 0 && relief[n] >= level && relief[n] > 0;
                high[n] = Math.max(level, relief[n]);
                tilt[n] = done ? lean[n] : 0;
                tint[n] = taken == 0 ? SKIN : done ? scaled(METAL, shade[n]) : scaled(FLOOR, k / 2 % 2 == 0 ? 1 : 0.94F);
            }
        }
        return build(high, tilt, tint, ONE);
    }

    private GemRenderGltfModel build(float[] high, float[] tilt, int[] tint, Matrix4f[] copies) {
        StaticMesh.Builder mesh = StaticMesh.builder("workpiece");
        mesh.section("metal", StaticMesh.Alpha.OPAQUE, false);
        for (Matrix4f copy : copies) {
            build(new Shape(mesh, copy), high, tilt, tint);
        }
        return mesh.build();
    }

    private record Shape(StaticMesh.Builder mesh, Matrix4f at) {

        int vertex(float x, float y, float z, float nx, float ny, float nz, int tint) {
            Vector3f p = at.transformPosition(x, y, z, new Vector3f()), n = at.transformDirection(nx, ny, nz, new Vector3f());
            return mesh.vertex(p.x, p.y, p.z, 0.5F, 0.5F, n.x, n.y, n.z, tint);
        }

        void quad(int a, int b, int c, int d) {
            mesh.quad(a, b, c, d);
        }
    }

    private void build(Shape mesh, float[] high, float[] tilt, int[] tint) {
        for (int k = 0; k < rows; k++) {
            for (int i = 0, end; i < columns; i = end) {
                int n = index(i, k);
                end = i + 1;
                while (end < columns && high[index(end, k)] == high[n] && tint[index(end, k)] == tint[n] && tilt[index(end, k)] == tilt[n]) {
                    end++;
                }
                if (high[n] > 0) {
                    float up = Mth.sqrt(1 - tilt[n] * tilt[n]);
                    mesh.quad(mesh.vertex(x(i), high[n], z(k), 0, up, tilt[n], tint[n]), mesh.vertex(x(i), high[n], z(k + 1), 0, up, tilt[n], tint[n]),
                            mesh.vertex(x(end), high[n], z(k + 1), 0, up, tilt[n], tint[n]), mesh.vertex(x(end), high[n], z(k), 0, up, tilt[n], tint[n]));
                }
            }
        }
        for (int k = 0; k <= rows; k++) {
            for (int i = 0, end; i < columns; i = end) {
                float back = k == 0 ? 0 : high[index(i, k - 1)], front = k == rows ? 0 : high[index(i, k)];
                int tinted = front > back ? tint[index(i, k)] : back > 0 ? tint[index(i, k - 1)] : 0;
                float leans = front > back ? tilt[index(i, k)] : back > 0 ? tilt[index(i, k - 1)] : 0;
                end = i + 1;
                while (end < columns && (k == 0 ? 0 : high[index(end, k - 1)]) == back && (k == rows ? 0 : high[index(end, k)]) == front &&
                        (front == back || (front > back ? tint[index(end, k)] : tint[index(end, k - 1)]) == tinted)) {
                    end++;
                }
                // Steps of a round stretch shade as its surface.
                float nz = leans == 0 ? front > back ? -1 : 1 : leans, ny = leans == 0 ? 0 : Mth.sqrt(1 - leans * leans);
                if (front > back) {
                    wall(mesh, x(end), z(k), x(i), z(k), back, front, 0, ny, nz, tinted);
                } else if (back > front) {
                    wall(mesh, x(i), z(k), x(end), z(k), front, back, 0, ny, nz, tinted);
                }
            }
        }
        for (int i = 0; i <= columns; i++) {
            for (int k = 0, end; k < rows; k = end) {
                float left = i == 0 ? 0 : high[index(i - 1, k)], right = i == columns ? 0 : high[index(i, k)];
                int tinted = right > left ? tint[index(i, k)] : left > 0 ? tint[index(i - 1, k)] : 0;
                end = k + 1;
                while (end < rows && (i == 0 ? 0 : high[index(i - 1, end)]) == left && (i == columns ? 0 : high[index(i, end)]) == right &&
                        (left == right || (right > left ? tint[index(i, end)] : tint[index(i - 1, end)]) == tinted)) {
                    end++;
                }
                if (right > left) {
                    wall(mesh, x(i), z(k), x(i), z(end), left, right, -1, 0, 0, tinted);
                } else if (left > right) {
                    wall(mesh, x(i), z(end), x(i), z(k), right, left, 1, 0, 0, tinted);
                }
            }
        }
    }

    /** Left to right as seen from outside. */
    private static void wall(Shape mesh, float x0, float z0, float x1, float z1, float low, float high, float nx, float ny, float nz, int tint) {
        mesh.quad(mesh.vertex(x0, low, z0, nx, ny, nz, tint), mesh.vertex(x1, low, z1, nx, ny, nz, tint),
                mesh.vertex(x1, high, z1, nx, ny, nz, tint), mesh.vertex(x0, high, z0, nx, ny, nz, tint));
    }

    private static int scaled(int colour, float by) {
        return FastColor.ARGB32.color(255, (int) (FastColor.ARGB32.red(colour) * by), (int) (FastColor.ARGB32.green(colour) * by), (int) (FastColor.ARGB32.blue(colour) * by));
    }

    /**
     * A picture as a machinist would cut it: few straight segments along the length, bands of even height across.
     *
     * @param ends   segment borders, 0 .. 1
     * @param levels by segment and band, 0 = nothing, 1 = highest
     */
    private record Machined(float[] ends, float[][] levels) {

        private static final int SEGMENTS = 9, PROBES = 4;
        private static final float LIGHT = 0.3F, LEVELS = 3;

        private record Segment(int from, int to, float[] solid, float[] light) {

            Segment and(Segment next) {
                float[] s = solid.clone(), l = light.clone();
                for (int i = 0; i < s.length; i++) {
                    s[i] += next.solid[i];
                    l[i] += next.light[i];
                }
                return new Segment(from, next.to, s, l);
            }

            float unlike(Segment next) {
                float sum = 0, a = to - from, b = next.to - next.from;
                for (int i = 0; i < solid.length; i++) {
                    sum += Mth.square(solid[i] / a - next.solid[i] / b) + LIGHT * Mth.square(light[i] / a - next.light[i] / b);
                }
                return sum * a * b / (a + b);
            }
        }

        static Machined of(Picture picture) {
            int slices = Math.round(picture.length), bands = Math.max(3, Math.round(picture.width));
            List<Segment> segments = new ArrayList<>();
            for (int i = 0; i < slices; i++) {
                float[] solid = new float[bands], light = new float[bands];
                for (int n = 0; n < bands * PROBES * PROBES; n++) {
                    float u = ((i + (n % PROBES + 0.5F) / PROBES) / slices - 0.5F) * picture.length;
                    float v = ((n / PROBES + 0.5F) / (bands * PROBES) - 0.5F) * picture.width;
                    int band = n / PROBES / PROBES;
                    solid[band] += picture.sample(picture.solid, u, v) / (PROBES * PROBES);
                    light[band] += picture.sample(picture.light, u, v) / (PROBES * PROBES);
                }
                segments.add(new Segment(i, i + 1, solid, light));
            }
            while (segments.size() > SEGMENTS) {
                int best = 0;
                for (int i = 1; i + 1 < segments.size(); i++) {
                    if (segments.get(i).unlike(segments.get(i + 1)) < segments.get(best).unlike(segments.get(best + 1))) {
                        best = i;
                    }
                }
                segments.set(best, segments.get(best).and(segments.remove(best + 1)));
            }
            float[] ends = new float[segments.size() + 1];
            float[][] levels = new float[segments.size()][bands];
            List<Float> found = new ArrayList<>();
            for (int s = 0; s < levels.length; s++) {
                Segment segment = segments.get(s);
                ends[s + 1] = (float) segment.to / slices;
                int most = 0;
                for (int b = 0; b < bands; b++) {
                    most = segment.solid[b] > segment.solid[most] ? b : most;
                }
                for (int b = 0; b < bands; b++) {
                    if (b == most || segment.solid[b] > 0.5F * (segment.to - segment.from)) {
                        levels[s][b] = Math.max(segment.light[b] / Math.max(segment.solid[b], 0.01F), 0.001F);
                        found.add(levels[s][b]);
                    }
                }
            }
            found.sort(null);
            float low = found.get((int) (found.size() * 0.15F)), high = found.get((int) (found.size() * 0.9F));
            for (float[] level : levels) {
                for (int b = 0; b < bands; b++) {
                    if (level[b] > 0) {
                        level[b] = Mth.ceil(Mth.clamp((level[b] - low) / Math.max(high - low, 0.001F), 0.01F, 1) * LEVELS) / LEVELS;
                    }
                }
            }
            return new Machined(ends, levels);
        }
    }

    /** Outline and shading of an item's picture, turned about its middle so that its longest side runs along u; pixels. */
    private record Picture(int size, float[] solid, float[] light, float midX, float midY, float turn, float length, float width) {

        static Picture of(ItemStack stack) {
            ResourceLocation id = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(stack).getParticleIcon().contents().name();
            if (!id.equals(MissingTextureAtlasSprite.getLocation())) {
                try (InputStream in = Minecraft.getInstance().getResourceManager().open(id.withPath(path -> "textures/" + path + ".png"));
                     NativeImage image = NativeImage.read(in)) {
                    return of(image);
                } catch (IOException e) {
                    WFCore.LOGGER.warn("No picture of {} for its workpiece", stack.getItem(), e);
                }
            }
            float[] bar = new float[16 * 16];
            Arrays.fill(bar, 5 * 16, 11 * 16, 1);
            return laid(16, bar, bar.clone());
        }

        private static Picture of(NativeImage image) {
            int size = Math.min(image.getWidth(), image.getHeight());
            float[] solid = new float[size * size], light = new float[size * size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    int c = image.getPixelRGBA(x, y);
                    if (FastColor.ABGR32.alpha(c) > 127) {
                        solid[y * size + x] = 1;
                        light[y * size + x] = (0.3F * FastColor.ABGR32.red(c) + 0.59F * FastColor.ABGR32.green(c) + 0.11F * FastColor.ABGR32.blue(c)) / 255;
                    }
                }
            }
            untag(size, solid);
            despeck(size, solid);
            for (int i = 0; i < solid.length; i++) {
                light[i] *= solid[i];
            }
            return laid(size, solid, light);
        }

        /** Part pictures carry their label in a solid box in the top right corner. */
        private static void untag(int size, float[] solid) {
            int wide = 0, high = 0;
            while (wide < size && solid[size - 1 - wide] > 0) {
                wide++;
            }
            while (high < size && solid[high * size + size - 1] > 0) {
                high++;
            }
            if (wide > 0 && high <= size / 3) {
                for (int y = 0; y < high; y++) {
                    Arrays.fill(solid, y * size + size - wide, (y + 1) * size, 0);
                }
            }
        }

        private static void despeck(int size, float[] solid) {
            int[] group = new int[solid.length], stack = new int[solid.length], count = new int[solid.length + 1];
            int groups = 0;
            for (int from = 0; from < solid.length; from++) {
                if (solid[from] == 0 || group[from] != 0) {
                    continue;
                }
                int top = 0;
                stack[top++] = from;
                group[from] = ++groups;
                while (top > 0) {
                    int at = stack[--top], x = at % size, y = at / size;
                    count[groups]++;
                    for (int ny = Math.max(0, y - 1); ny <= Math.min(size - 1, y + 1); ny++) {
                        for (int nx = Math.max(0, x - 1); nx <= Math.min(size - 1, x + 1); nx++) {
                            int next = ny * size + nx;
                            if (solid[next] > 0 && group[next] == 0) {
                                group[next] = groups;
                                stack[top++] = next;
                            }
                        }
                    }
                }
            }
            int most = Arrays.stream(count).max().orElse(0);
            for (int i = 0; i < solid.length; i++) {
                if (count[group[i]] < most * SPECK) {
                    solid[i] = 0;
                }
            }
        }

        private static Picture laid(int size, float[] solid, float[] light) {
            float n = 0, sx = 0, sy = 0, xx = 0, yy = 0, xy = 0;
            for (int i = 0; i < solid.length; i++) {
                float x = i % size, y = (float) (i / size), w = solid[i];
                n += w;
                sx += w * x;
                sy += w * y;
                xx += w * x * x;
                yy += w * y * y;
                xy += w * x * y;
            }
            float mx = sx / n, my = sy / n;
            float turn = 0.5F * (float) Mth.atan2(2 * (xy / n - mx * my), xx / n - mx * mx - yy / n + my * my), c = Mth.cos(turn), s = Mth.sin(turn);
            float u0 = Float.MAX_VALUE, u1 = -Float.MAX_VALUE, v0 = Float.MAX_VALUE, v1 = -Float.MAX_VALUE;
            for (int i = 0; i < solid.length; i++) {
                if (solid[i] > 0) {
                    float x = i % size - mx, y = (float) (i / size) - my, u = x * c + y * s, v = y * c - x * s;
                    u0 = Math.min(u0, u);
                    u1 = Math.max(u1, u);
                    v0 = Math.min(v0, v);
                    v1 = Math.max(v1, v);
                }
            }
            float u = (u0 + u1) / 2, v = (v0 + v1) / 2;
            return new Picture(size, solid, light, mx + u * c - v * s, my + u * s + v * c, turn, u1 - u0 + 1, v1 - v0 + 1);
        }

        float sample(float[] from, float u, float v) {
            float c = Mth.cos(turn), s = Mth.sin(turn), x = midX + u * c - v * s, y = midY + u * s + v * c;
            int x0 = Mth.floor(x), y0 = Mth.floor(y);
            return (float) Mth.lerp2(x - x0, y - y0, get(from, x0, y0), get(from, x0 + 1, y0), get(from, x0, y0 + 1), get(from, x0 + 1, y0 + 1));
        }

        private float get(float[] from, int x, int y) {
            return x < 0 || y < 0 || x >= size || y >= size ? 0 : from[y * size + x];
        }
    }
}
