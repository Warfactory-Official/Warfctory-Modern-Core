package co.warfactory.window;

import net.neoforged.fml.loading.progress.ProgressMeter;
import net.neoforged.fml.loading.progress.StartupNotificationManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.stb.STBImage;
import org.lwjgl.stb.STBTTAlignedQuad;
import org.lwjgl.stb.STBTTBakedChar;
import org.lwjgl.stb.STBTruetype;
import org.lwjgl.system.MemoryStack;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.Locale;

/** Whole loading picture; wfcore's {@code LoadingArt} keeps calling it. {@code presents} there repeats the geometry. */
final class Splash implements AutoCloseable {
    private static final float PRESENTS_ASPECT = 16;
    private static final float PRESENTS_HEIGHT = 0.062f;
    private static final float PRESENTS_MIDDLE = 0.17f;
    private static final float BAR_MIDDLE = 0.86f;
    private static final float BAR_WIDTH = 0.3f;
    private static final float BAR_THICK = 1 / 108f;
    private static final float LABEL_BASELINE = 0.905f;
    private static final float LABEL_SIZE = 0.021f;
    private static final float MAN_BOTTOM = 0.845f;
    private static final float MAN_HEIGHT = 0.2f;
    private static final int MAN_FRAMES = 18;
    private static final int MAN_COLUMNS = 5;
    private static final int MAN_ROWS = 4;
    private static final float MAN_FRAME = 0.04f;
    /** Share of the bar and time constant: the length of FML's phase is unknown. */
    private static final float SHARE = 0.6f;
    private static final float SECONDS = 9;
    private static final float FADE_AT = 0.25f;
    private static final float FADE = 1;
    private static final int GROUND = 0x14161A;
    private static final int TRACK = 0x2A2D34;
    private static final int ACCENT = 0xA4281D;

    private static final int SOLID = 0;
    private static final int PICTURE = 1;
    private static final int GLYPH = 2;
    private static final int DIM = 0x7C828C;
    private static final int ATLAS = 1024;
    private static final int FIRST = 32;
    private static final int GLYPHS = 95;

    private static final String VERTEX = """
            #version 150 core
            uniform vec2 size;
            in vec4 corner;
            out vec2 uv;
            void main() {
                gl_Position = vec4(corner.x / size.x * 2 - 1, 1 - corner.y / size.y * 2, 0, 1);
                uv = corner.zw;
            }
            """;
    private static final String FRAGMENT = """
            #version 150 core
            uniform sampler2D image;
            uniform vec3 colour;
            uniform float fade;
            uniform int mode;
            in vec2 uv;
            out vec4 result;
            void main() {
                result = (mode == 0 ? vec4(colour, 1) : mode == 1 ? texture(image, uv) : vec4(colour, texture(image, uv).r)) * vec4(1, 1, 1, fade);
            }
            """;

    private final int program = GL32C.glCreateProgram();
    private final int array = GL32C.glGenVertexArrays();
    private final int buffer = GL32C.glGenBuffers();
    private final int picture = GL32C.glGenTextures();
    private final int man = GL32C.glGenTextures();
    private final int atlas = GL32C.glGenTextures();
    private final STBTTBakedChar.Buffer glyphs = STBTTBakedChar.create(GLYPHS);
    private final ByteBuffer font;
    private final float manAspect;
    private final int size;
    private final int colour;
    private final int mode;
    private final int fade;
    private final float[] corners = new float[24];
    private final long opened = System.nanoTime();
    private int baked;
    /** Bar at the end of FML's phase. */
    private float reached = -1;

    Splash() throws IOException {
        for (int type : new int[] {GL32C.GL_VERTEX_SHADER, GL32C.GL_FRAGMENT_SHADER}) {
            int shader = GL32C.glCreateShader(type);
            GL32C.glShaderSource(shader, type == GL32C.GL_VERTEX_SHADER ? VERTEX : FRAGMENT);
            GL32C.glCompileShader(shader);
            GL32C.glAttachShader(program, shader);
            GL32C.glDeleteShader(shader);
        }
        GL32C.glBindAttribLocation(program, 0, "corner");
        GL32C.glLinkProgram(program);
        if (GL32C.glGetProgrami(program, GL32C.GL_LINK_STATUS) == 0) {
            throw new IllegalStateException(GL32C.glGetProgramInfoLog(program));
        }
        size = GL32C.glGetUniformLocation(program, "size");
        colour = GL32C.glGetUniformLocation(program, "colour");
        mode = GL32C.glGetUniformLocation(program, "mode");
        fade = GL32C.glGetUniformLocation(program, "fade");

        GL32C.glBindVertexArray(array);
        GL32C.glBindBuffer(GL32C.GL_ARRAY_BUFFER, buffer);
        GL32C.glBufferData(GL32C.GL_ARRAY_BUFFER, corners.length * 4L, GL32C.GL_STREAM_DRAW);
        GL32C.glEnableVertexAttribArray(0);
        GL32C.glVertexAttribPointer(0, 4, GL32C.GL_FLOAT, false, 0, 0);

        load("presents.png", picture);
        manAspect = load("man.png", man) * MAN_ROWS / MAN_COLUMNS;
        font = resource("font.ttf");
    }

    /** @return width / height */
    private static float load(String name, int texture) throws IOException {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var w = stack.mallocInt(1);
            var h = stack.mallocInt(1);
            ByteBuffer pixels = STBImage.stbi_load_from_memory(resource(name), w, h, stack.mallocInt(1), 4);
            if (pixels == null) {
                throw new IOException(STBImage.stbi_failure_reason());
            }
            GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, texture);
            GL32C.glTexImage2D(GL32C.GL_TEXTURE_2D, 0, GL32C.GL_RGBA8, w.get(0), h.get(0), 0, GL32C.GL_RGBA, GL32C.GL_UNSIGNED_BYTE, pixels);
            GL32C.glGenerateMipmap(GL32C.GL_TEXTURE_2D);
            filter(GL32C.GL_LINEAR_MIPMAP_LINEAR);
            STBImage.stbi_image_free(pixels);
            return w.get(0) / (float) h.get(0);
        }
    }

    private static ByteBuffer resource(String name) throws IOException {
        try (var in = Splash.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new IOException("missing " + name);
            }
            byte[] bytes = in.readAllBytes();
            return BufferUtils.createByteBuffer(bytes.length).put(bytes).flip();
        }
    }

    private static void filter(int min) {
        GL32C.glTexParameteri(GL32C.GL_TEXTURE_2D, GL32C.GL_TEXTURE_MIN_FILTER, min);
        GL32C.glTexParameteri(GL32C.GL_TEXTURE_2D, GL32C.GL_TEXTURE_MAG_FILTER, GL32C.GL_LINEAR);
        GL32C.glTexParameteri(GL32C.GL_TEXTURE_2D, GL32C.GL_TEXTURE_WRAP_S, GL32C.GL_CLAMP_TO_EDGE);
        GL32C.glTexParameteri(GL32C.GL_TEXTURE_2D, GL32C.GL_TEXTURE_WRAP_T, GL32C.GL_CLAMP_TO_EDGE);
    }

    private void bake(int pixels) {
        ByteBuffer bitmap = BufferUtils.createByteBuffer(ATLAS * ATLAS);
        STBTruetype.stbtt_BakeFontBitmap(font, pixels, bitmap, ATLAS, ATLAS, FIRST, glyphs);
        // vanilla leaves its last upload's
        GL32C.glPixelStorei(GL32C.GL_UNPACK_ROW_LENGTH, 0);
        GL32C.glPixelStorei(GL32C.GL_UNPACK_SKIP_ROWS, 0);
        GL32C.glPixelStorei(GL32C.GL_UNPACK_SKIP_PIXELS, 0);
        GL32C.glPixelStorei(GL32C.GL_UNPACK_ALIGNMENT, 4);
        GL32C.glTexImage2D(GL32C.GL_TEXTURE_2D, 0, GL32C.GL_R8, ATLAS, ATLAS, 0, GL32C.GL_RED, GL32C.GL_UNSIGNED_BYTE, bitmap);
        filter(GL32C.GL_LINEAR);
        baked = pixels;
    }

    private float seconds() {
        return (System.nanoTime() - opened) * 1e-9f;
    }

    private float early() {
        return SHARE * (1 - (float) Math.exp(-seconds() / SECONDS));
    }

    void draw(int width, int height) {
        draw(width, height, early(), 1);
    }

    /** @param chrome opacity of all but the "presents" line */
    private void draw(int width, int height, float progress, float chrome) {
        GL32C.glViewport(0, 0, width, height);
        GL32C.glDisable(GL32C.GL_DEPTH_TEST);
        GL32C.glDisable(GL32C.GL_CULL_FACE);
        GL32C.glDisable(GL32C.GL_SCISSOR_TEST);
        GL32C.glEnable(GL32C.GL_BLEND);
        GL32C.glBlendFuncSeparate(GL32C.GL_SRC_ALPHA, GL32C.GL_ONE_MINUS_SRC_ALPHA, GL32C.GL_ONE, GL32C.GL_ONE_MINUS_SRC_ALPHA);
        GL32C.glUseProgram(program);
        GL32C.glBindVertexArray(array);
        GL32C.glBindBuffer(GL32C.GL_ARRAY_BUFFER, buffer);
        GL32C.glActiveTexture(GL32C.GL_TEXTURE0);
        GL32C.glUniform2f(size, width, height);

        GL32C.glUniform1f(fade, 1);
        rect(0, 0, width, height, GROUND);
        float t = Math.clamp((seconds() - FADE_AT) / FADE, 0, 1);
        t = t * t * (3 - 2 * t);
        GL32C.glUniform1f(fade, t);
        float h = PRESENTS_HEIGHT * height;
        float w = h * PRESENTS_ASPECT;
        GL32C.glUniform1i(mode, PICTURE);
        GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, picture);
        quad((width - w) / 2, PRESENTS_MIDDLE * height - h / 2, (width + w) / 2, PRESENTS_MIDDLE * height + h / 2, 0, 0, 1, 1);

        GL32C.glUniform1f(fade, t * chrome);
        h = MAN_HEIGHT * height;
        w = h * manAspect;
        int frame = (int) (seconds() / MAN_FRAME) % MAN_FRAMES;
        float u = frame % MAN_COLUMNS / (float) MAN_COLUMNS;
        float v = frame / MAN_COLUMNS / (float) MAN_ROWS;
        GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, man);
        quad((width - w) / 2, MAN_BOTTOM * height - h, (width + w) / 2, MAN_BOTTOM * height, u, v, u + 1f / MAN_COLUMNS, v + 1f / MAN_ROWS);

        int bar = Math.round(BAR_WIDTH * width);
        int left = (width - bar) / 2;
        int top = Math.round(BAR_MIDDLE * height);
        int bottom = top + Math.max(2, Math.round(BAR_THICK * height));
        rect(left, top, left + bar, bottom, TRACK);
        rect(left, top, left + Math.round(bar * progress), bottom, ACCENT);
        label(width, height);
    }

    private void label(int width, int height) {
        String text = text();
        GL32C.glUniform1i(mode, GLYPH);
        colour(DIM);
        GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, atlas);
        int pixels = Math.clamp(Math.round(LABEL_SIZE * height), 9, 64);
        if (pixels != baked) {
            bake(pixels);
        }
        float length = 0;
        for (int i = 0; i < text.length(); i++) {
            length += glyphs.get(text.charAt(i) - FIRST).xadvance();
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            var x = stack.floats(Math.round((width - length) / 2));
            var y = stack.floats(Math.round(LABEL_BASELINE * height));
            var q = STBTTAlignedQuad.malloc(stack);
            for (int i = 0; i < text.length(); i++) {
                STBTruetype.stbtt_GetBakedQuad(glyphs, ATLAS, ATLAS, text.charAt(i) - FIRST, x, y, q, true);
                quad(q.x0(), q.y0(), q.x1(), q.y1(), q.s0(), q.t0(), q.s1(), q.t1());
            }
        }
    }

    /** Running counted step, else the first one. */
    private static String text() {
        ProgressMeter shown = null;
        for (ProgressMeter meter : StartupNotificationManager.getCurrentProgress()) {
            boolean counts = meter.steps() > 0 && meter.current() < meter.steps();
            if (shown == null || counts) {
                shown = meter;
            }
            if (counts) {
                break;
            }
        }
        if (shown == null) {
            return "LOADING RESOURCES";
        }
        String text = shown.label().getText();
        if (shown.steps() > 0) {
            text += "   " + Math.min(shown.current(), shown.steps()) + " / " + shown.steps();
        }
        return text.toUpperCase(Locale.ROOT).replaceAll("[^ -~]", "?");
    }

    private void colour(int rgb) {
        GL32C.glUniform3f(colour, (rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f);
    }

    private void rect(float x0, float y0, float x1, float y1, int rgb) {
        GL32C.glUniform1i(mode, SOLID);
        colour(rgb);
        quad(x0, y0, x1, y1, 0, 0, 0, 0);
    }

    private void quad(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1) {
        put(0, x0, y0, u0, v0);
        put(1, x0, y1, u0, v1);
        put(2, x1, y1, u1, v1);
        put(3, x0, y0, u0, v0);
        put(4, x1, y1, u1, v1);
        put(5, x1, y0, u1, v0);
        GL32C.glBufferData(GL32C.GL_ARRAY_BUFFER, corners, GL32C.GL_STREAM_DRAW);
        GL32C.glDrawArrays(GL32C.GL_TRIANGLES, 0, 6);
    }

    private void put(int i, float x, float y, float u, float v) {
        corners[i * 4] = x;
        corners[i * 4 + 1] = y;
        corners[i * 4 + 2] = u;
        corners[i * 4 + 3] = v;
    }

    /** To the window, before vanilla draws. */
    void drawInGame(int width, int height) {
        int frame = GL32C.glGetInteger(GL32C.GL_DRAW_FRAMEBUFFER_BINDING);
        GL32C.glBindFramebuffer(GL32C.GL_DRAW_FRAMEBUFFER, 0);
        drawKeeping(width, height, early(), 1);
        GL32C.glBindFramebuffer(GL32C.GL_DRAW_FRAMEBUFFER, frame);
    }

    /** To the bound framebuffer. {@code reload}: 0..1 after FML's phase. */
    void drawOverlay(int width, int height, float reload, float chrome) {
        if (reached < 0) {
            reached = early();
        }
        drawKeeping(width, height, reached + (1 - reached) * reload, chrome);
    }

    /** Leaves GL as found: vanilla caches its state. */
    private void drawKeeping(int width, int height, float progress, float chrome) {
        int[] viewport = new int[4];
        GL32C.glGetIntegerv(GL32C.GL_VIEWPORT, viewport);
        int usedProgram = GL32C.glGetInteger(GL32C.GL_CURRENT_PROGRAM);
        int usedArray = GL32C.glGetInteger(GL32C.GL_VERTEX_ARRAY_BINDING);
        int usedBuffer = GL32C.glGetInteger(GL32C.GL_ARRAY_BUFFER_BINDING);
        int unit = GL32C.glGetInteger(GL32C.GL_ACTIVE_TEXTURE);
        GL32C.glActiveTexture(GL32C.GL_TEXTURE0);
        int texture = GL32C.glGetInteger(GL32C.GL_TEXTURE_BINDING_2D);
        boolean depth = GL32C.glIsEnabled(GL32C.GL_DEPTH_TEST);
        boolean cull = GL32C.glIsEnabled(GL32C.GL_CULL_FACE);
        boolean scissor = GL32C.glIsEnabled(GL32C.GL_SCISSOR_TEST);
        boolean blend = GL32C.glIsEnabled(GL32C.GL_BLEND);
        int srcRgb = GL32C.glGetInteger(GL32C.GL_BLEND_SRC_RGB);
        int dstRgb = GL32C.glGetInteger(GL32C.GL_BLEND_DST_RGB);
        int srcAlpha = GL32C.glGetInteger(GL32C.GL_BLEND_SRC_ALPHA);
        int dstAlpha = GL32C.glGetInteger(GL32C.GL_BLEND_DST_ALPHA);

        draw(width, height, progress, chrome);

        GL32C.glViewport(viewport[0], viewport[1], viewport[2], viewport[3]);
        GL32C.glUseProgram(usedProgram);
        GL32C.glBindVertexArray(usedArray);
        GL32C.glBindBuffer(GL32C.GL_ARRAY_BUFFER, usedBuffer);
        GL32C.glBindTexture(GL32C.GL_TEXTURE_2D, texture);
        GL32C.glActiveTexture(unit);
        enable(GL32C.GL_DEPTH_TEST, depth);
        enable(GL32C.GL_CULL_FACE, cull);
        enable(GL32C.GL_SCISSOR_TEST, scissor);
        enable(GL32C.GL_BLEND, blend);
        GL32C.glBlendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
    }

    private static void enable(int capability, boolean on) {
        if (on) {
            GL32C.glEnable(capability);
        } else {
            GL32C.glDisable(capability);
        }
    }

    @Override
    public void close() {
        GL32C.glDeleteProgram(program);
        GL32C.glDeleteVertexArrays(array);
        GL32C.glDeleteBuffers(buffer);
        GL32C.glDeleteTextures(new int[] {picture, man, atlas});
    }
}
