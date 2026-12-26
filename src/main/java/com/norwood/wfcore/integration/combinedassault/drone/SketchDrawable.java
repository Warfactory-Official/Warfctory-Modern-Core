package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.block.Rotation;
import org.joml.Matrix4f;
import brachy.modularui.api.drawable.IDrawable;
import brachy.modularui.screen.viewport.GuiContext;
import brachy.modularui.theme.WidgetTheme;

/** White line drawing on blueprint paper, solid as far as it is built. Client. */
final class SketchDrawable implements IDrawable {

    private static final int PAPER = 0xFF1D3F6E, GRID = 0x17FFFFFF, EDGE = 0xFF141617;
    private static final float WIDE = 0.87f;
    /** Cells smaller than this on screen carry no outline, GUI px. */
    private static final float OUTLINED = 4;
    private static final float[] FACE = {0.30f, 0.18f, 0.50f};

    /** Corners in cells, screen axes; {@code order} = share of the building under it. */
    private record Face(float[] x, float[] y, int side, float order) {}

    private final Supplier<BlueprintSketch> sketch;
    private final IntSupplier turn;
    private final DoubleSupplier built;
    private BlueprintSketch drawn = BlueprintSketch.EMPTY;
    private int drawnTurn;
    private final List<Face> faces = new ArrayList<>();
    private float left, top, right, bottom;

    SketchDrawable(Supplier<BlueprintSketch> sketch, IntSupplier turn, DoubleSupplier built) {
        this.sketch = sketch;
        this.turn = turn;
        this.built = built;
    }

    private void rebuild() {
        BlueprintSketch s = drawn.turned(Rotation.values()[drawnTurn]);
        faces.clear();
        left = top = Float.MAX_VALUE;
        right = bottom = -Float.MAX_VALUE;
        int total = 0;
        for (byte bits : s.bits()) {
            total += Integer.bitCount(bits & 0xFF);
        }
        int under = 0;
        for (int y = 0; y < s.y(); y++) {
            for (int z = 0; z < s.z(); z++) {
                for (int x = 0; x < s.x(); x++) {
                    if (!s.at(x, y, z)) {
                        continue;
                    }
                    float order = (float) under++ / total;
                    if (open(s, x + 1, y, z)) {
                        face(0, order, x + 1, y + 1, z + 1, x + 1, y, z + 1, x + 1, y, z, x + 1, y + 1, z);
                    }
                    if (open(s, x, y, z + 1)) {
                        face(1, order, x, y + 1, z + 1, x, y, z + 1, x + 1, y, z + 1, x + 1, y + 1, z + 1);
                    }
                    if (open(s, x, y + 1, z)) {
                        face(2, order, x, y + 1, z, x, y + 1, z + 1, x + 1, y + 1, z + 1, x + 1, y + 1, z);
                    }
                }
            }
        }
    }

    /** Nothing in front along the line of sight. */
    private static boolean open(BlueprintSketch s, int x, int y, int z) {
        for (int i = 0; x + i < s.x() && y + i < s.y() && z + i < s.z(); i++) {
            if (s.at(x + i, y + i, z + i)) {
                return false;
            }
        }
        return true;
    }

    private void face(int side, float order, int... corners) {
        float[] xs = new float[4], ys = new float[4];
        for (int i = 0; i < 4; i++) {
            int x = corners[3 * i], y = corners[3 * i + 1], z = corners[3 * i + 2];
            xs[i] = (x - z) * WIDE;
            ys[i] = (x + z) * 0.5f - y;
            left = Math.min(left, xs[i]);
            right = Math.max(right, xs[i]);
            top = Math.min(top, ys[i]);
            bottom = Math.max(bottom, ys[i]);
        }
        faces.add(new Face(xs, ys, side, order));
    }

    @Override
    public void draw(GuiContext context, int x, int y, int width, int height, WidgetTheme theme) {
        if (sketch.get() != drawn || turn.getAsInt() != drawnTurn) {
            drawn = sketch.get();
            drawnTurn = turn.getAsInt();
            rebuild();
        }
        GuiGraphics graphics = context.getGraphics();
        graphics.fill(x, y, x + width, y + height, EDGE);
        graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, PAPER);
        for (int i = 9; i < width - 1; i += 9) {
            graphics.fill(x + i, y + 1, x + i + 1, y + height - 1, GRID);
        }
        for (int i = 9; i < height - 1; i += 9) {
            graphics.fill(x + 1, y + i, x + width - 1, y + i + 1, GRID);
        }
        if (faces.isEmpty()) {
            return;
        }
        float cell = Math.min((width - 16) / (right - left), (height - 30) / (bottom - top));
        cell = Math.min(cell, 12);
        float ox = x + width / 2f - (left + right) / 2 * cell, oy = y + height / 2f - (top + bottom) / 2 * cell;
        float done = (float) built.getAsDouble();
        VertexConsumer out = graphics.bufferSource().getBuffer(RenderType.gui());
        Matrix4f pose = graphics.pose().last().pose();
        for (Face face : faces) {
            boolean solid = face.order < done;
            float[] xs = new float[4], ys = new float[4];
            for (int i = 0; i < 4; i++) {
                xs[i] = ox + face.x[i] * cell;
                ys[i] = oy + face.y[i] * cell;
            }
            int fill = (int) (255 * (solid ? FACE[face.side] * (cell < OUTLINED ? 1.5f : 1) : 0.04f)) << 24 | 0xFFFFFF;
            for (int i = 0; i < 4; i++) {
                out.addVertex(pose, xs[i], ys[i], 0).setColor(fill);
            }
            if (cell >= OUTLINED) {
                for (int i = 0; i < 4; i++) {
                    line(out, pose, xs[i], ys[i], xs[(i + 1) % 4], ys[(i + 1) % 4], solid ? 0xE6FFFFFF : 0x40FFFFFF);
                }
            }
        }
        graphics.flush();
    }

    private static void line(VertexConsumer out, Matrix4f pose, float ax, float ay, float bx, float by, int color) {
        float length = (float) Math.hypot(bx - ax, by - ay), nx = (by - ay) / length * 0.25f, ny = (ax - bx) / length * 0.25f;
        out.addVertex(pose, ax + nx, ay + ny, 0).setColor(color);
        out.addVertex(pose, ax - nx, ay - ny, 0).setColor(color);
        out.addVertex(pose, bx - nx, by - ny, 0).setColor(color);
        out.addVertex(pose, bx + nx, by + ny, 0).setColor(color);
    }
}
