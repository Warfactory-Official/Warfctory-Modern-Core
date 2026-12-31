package com.norwood.wfcore.client.title;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import com.norwood.wfcore.WFCore;
import org.jcodec.codecs.h264.H264Decoder;
import org.jcodec.codecs.h264.H264Utils;
import org.jcodec.common.DemuxerTrack;
import org.jcodec.common.io.ByteBufferSeekableByteChannel;
import org.jcodec.common.model.Packet;
import org.jcodec.common.model.Picture;
import org.jcodec.common.model.Rect;
import org.jcodec.containers.mp4.demuxer.MP4Demuxer;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.system.MemoryUtil;

/**
 * Clips behind the menu: {@code assets/wfcore/title_video/*.mp4}, shuffled, crossfading, silent. One size and frame rate for
 * all, each at least two {@link #FADE} long. Encoding: {@code tools/title_video.sh}; a frame in one slice decodes on one
 * thread, 2.5x slower.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
final class TitleVideo {
    private static final String FOLDER = "title_video";
    /** Frames. */
    private static final int FADE = 30;
    /** Two clips decode during a fade, slower than they play: the queue covers the difference. */
    private static final int BUFFERS = 16;
    /** Decode time over frame time, averaged over {@link #JUDGED} frames: past this the picture stands still for {@link #REST_MS}. */
    private static final double TOO_SLOW = 4;
    /** The first lot never counts: 3x slower until the JIT is through. */
    private static final int JUDGED = 150;
    private static final int WAIT_MS = 50;
    private static final int REST_MS = 10_000;

    private static ShaderInstance shader;
    private static TitleVideo playing;
    private static boolean unusable;

    private final Frame[] frames = new Frame[BUFFERS];
    private final BlockingQueue<Frame> free = new ArrayBlockingQueue<>(BUFFERS), ready = new ArrayBlockingQueue<>(BUFFERS);
    private final int[] textures = new int[3];
    private final Thread thread;
    private volatile boolean closed, failed;

    private int width, height;
    private double shown, clock;
    private long last;
    private boolean any;

    private static final class Frame {
        ByteBuffer data = MemoryUtil.memAlloc(1);
        int width, height;
        double seconds;
    }

    private TitleVideo(List<Resource> clips) {
        for (int i = 0; i < BUFFERS; i++) {
            free.add(frames[i] = new Frame());
        }
        thread = new Thread(() -> decode(clips), "WFCore title video");
        thread.setDaemon(true);
        thread.setPriority(Thread.NORM_PRIORITY - 1);
        thread.start();
    }

    @SubscribeEvent
    static void onShaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), WFCore.id("title_video"),
                DefaultVertexFormat.POSITION_TEX), loaded -> shader = loaded);
    }

    @SubscribeEvent
    static void onReload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> reset());
    }

    /** False => no video: draw the slideshow. Black until the first frame. */
    static boolean render(GuiGraphics graphics, int width, int height) {
        if (unusable || shader == null) {
            return false;
        }
        if (playing == null) {
            if (Minecraft.getInstance().level != null) {
                return false;
            }
            List<Resource> clips = new ArrayList<>(Minecraft.getInstance().getResourceManager()
                    .listResources(FOLDER, id -> id.getNamespace().equals(WFCore.MOD_ID) && id.getPath().endsWith(".mp4")).values());
            if (clips.isEmpty()) {
                unusable = true;
                return false;
            }
            playing = new TitleVideo(clips);
        }
        if (playing.failed) {
            close();
            unusable = true;
            return false;
        }
        playing.advance();
        if (playing.any) {
            graphics.flush();
            playing.draw(graphics, width, height);
        } else {
            graphics.fill(0, 0, width, height, 0xFF000000);
        }
        return true;
    }

    /** Render thread. The next {@link #render} starts over. */
    static void close() {
        if (playing != null) {
            playing.stop();
            playing = null;
        }
    }

    private static void reset() {
        close();
        unusable = false;
    }

    private void stop() {
        closed = true;
        try {
            thread.join();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        for (Frame frame : frames) {
            MemoryUtil.memFree(frame.data);
        }
        for (int texture : textures) {
            if (texture != 0) {
                GlStateManager._deleteTexture(texture);
            }
        }
    }

    private void advance() {
        long now = System.nanoTime();
        // Late frames hold the clock: nothing can be skipped before the next key frame.
        clock = Math.min(clock + (last == 0 ? 0 : (now - last) * 1e-9), shown + 0.1);
        last = now;
        Frame frame = null;
        while (ready.peek() != null && (!any || ready.peek().seconds <= clock)) {
            if (frame != null) {
                free.add(frame);
            }
            frame = ready.poll();
            any = true;
            shown = frame.seconds;
            clock = Math.max(clock, shown);
        }
        if (frame != null) {
            upload(frame);
            free.add(frame);
        }
    }

    private void upload(Frame frame) {
        boolean sized = frame.width == width && frame.height == height;
        width = frame.width;
        height = frame.height;
        int align = GL11C.glGetInteger(GL11C.GL_UNPACK_ALIGNMENT);
        RenderSystem.pixelStore(GL11C.GL_UNPACK_ALIGNMENT, 1);
        RenderSystem.pixelStore(GL11C.GL_UNPACK_ROW_LENGTH, 0);
        RenderSystem.pixelStore(GL11C.GL_UNPACK_SKIP_ROWS, 0);
        RenderSystem.pixelStore(GL11C.GL_UNPACK_SKIP_PIXELS, 0);
        int from = 0;
        for (int plane = 0; plane < 3; plane++) {
            int w = plane == 0 ? width : width / 2, h = plane == 0 ? height : height / 2;
            if (textures[plane] == 0) {
                textures[plane] = GlStateManager._genTexture();
            }
            GlStateManager._bindTexture(textures[plane]);
            ByteBuffer data = MemoryUtil.memSlice(frame.data, from, w * h);
            if (sized) {
                GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, w, h, GL11C.GL_RED, GL11C.GL_UNSIGNED_BYTE, data);
            } else {
                GL11C.glTexImage2D(GL11C.GL_TEXTURE_2D, 0, GL30C.GL_R8, w, h, 0, GL11C.GL_RED, GL11C.GL_UNSIGNED_BYTE, data);
                GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR);
                GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR);
                GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_S, GL12C.GL_CLAMP_TO_EDGE);
                GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_CLAMP_TO_EDGE);
                GlStateManager._texParameter(GL11C.GL_TEXTURE_2D, GL12C.GL_TEXTURE_MAX_LEVEL, 0);
            }
            from += w * h;
        }
        GlStateManager._bindTexture(0);
        RenderSystem.pixelStore(GL11C.GL_UNPACK_ALIGNMENT, align);
    }

    /** Fills the screen, the longer side cropped. */
    private void draw(GuiGraphics graphics, int screenWidth, int screenHeight) {
        float wide = (float) screenWidth / screenHeight * height / width;
        float u = Math.min(1, wide) / 2, v = Math.min(1, 1 / wide) / 2;
        for (int plane = 0; plane < 3; plane++) {
            RenderSystem.setShaderTexture(plane, textures[plane]);
        }
        RenderSystem.setShader(() -> shader);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        var pose = graphics.pose().last().pose();
        BufferBuilder quad = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        quad.addVertex(pose, 0, 0, 0).setUv(0.5f - u, 0.5f - v);
        quad.addVertex(pose, 0, screenHeight, 0).setUv(0.5f - u, 0.5f + v);
        quad.addVertex(pose, screenWidth, screenHeight, 0).setUv(0.5f + u, 0.5f + v);
        quad.addVertex(pose, screenWidth, 0, 0).setUv(0.5f + u, 0.5f - v);
        BufferUploader.drawWithShader(quad.buildOrThrow());
        RenderSystem.enableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
    }

    /** Two for the game, taken in turns: their slice threads never end. */
    private static final class Decoders {
        static final H264Decoder[] INSTANCES = {new H264Decoder(), new H264Decoder()};
    }

    private static final class Clip {
        final H264Decoder decoder;
        final DemuxerTrack track;
        final byte[][] planes;
        int left;

        Clip(Resource resource, H264Decoder decoder) throws IOException {
            this.decoder = decoder;
            byte[] file;
            try (InputStream in = resource.open()) {
                file = in.readAllBytes();
            }
            track = MP4Demuxer.createMP4Demuxer(ByteBufferSeekableByteChannel.readFromByteBuffer(ByteBuffer.wrap(file)))
                    .getVideoTrack();
            left = track.getMeta().getTotalFrames();
            ByteBuffer config = track.getMeta().getCodecPrivate();
            decoder.addSps(H264Utils.getRawSPS(config.duplicate()));
            decoder.addPps(H264Utils.getRawPPS(config.duplicate()));
            var size = track.getMeta().getVideoCodecMeta().getSize();
            int area = (size.getWidth() + 15 & ~15) * (size.getHeight() + 15 & ~15);
            planes = new byte[][]{new byte[area], new byte[area / 4], new byte[area / 4]};
        }

        Packet read() throws IOException {
            left--;
            return track.nextFrame();
        }

        Picture picture(Packet packet) {
            return decoder.decodeFrame(packet.getData(), planes);
        }
    }

    /** Every clip once per round, never the same one twice in a row. */
    private static final class Playlist {
        final List<Resource> clips;
        int at, opened;

        Playlist(List<Resource> clips) {
            this.clips = clips;
            Collections.shuffle(clips);
        }

        Clip next() throws IOException {
            if (at == clips.size()) {
                Resource last = clips.getLast();
                do {
                    Collections.shuffle(clips);
                } while (clips.size() > 1 && clips.getFirst() == last);
                at = 0;
            }
            return new Clip(clips.get(at++), Decoders.INSTANCES[opened++ % 2]);
        }
    }

    private void decode(List<Resource> clips) {
        long spent = 0;
        int frames = 0;
        double length = 0, time = 0;
        try {
            Playlist playlist = new Playlist(clips);
            Clip clip = playlist.next(), incoming = null;
            while (!closed) {
                Frame frame = free.poll(WAIT_MS, TimeUnit.MILLISECONDS);
                if (frame == null) {
                    continue;
                }
                long began = System.nanoTime();
                if (incoming == null && clip.left <= FADE) {
                    incoming = playlist.next();
                }
                float mix = (float) (FADE - clip.left + 1) / (FADE + 1);
                Packet packet = clip.read();
                Picture picture = clip.picture(packet);
                if (incoming == null) {
                    copy(picture, null, 0, frame);
                } else {
                    copy(picture, incoming.picture(incoming.read()), Math.round(mix * mix * (3 - 2 * mix) * 256), frame);
                    if (clip.left == 0) {
                        clip = incoming;
                        incoming = null;
                    }
                }
                frame.seconds = time;
                time += packet.getDurationD();
                ready.add(frame);
                spent += System.nanoTime() - began;
                length += packet.getDurationD();
                if (++frames % JUDGED == 0) {
                    if (frames > JUDGED && spent * 1e-9 > length * TOO_SLOW) {
                        WFCore.LOGGER.info("Title video: {} ms per frame, resting", spent / JUDGED / 1_000_000);
                        for (int rested = 0; rested < REST_MS && !closed; rested += WAIT_MS) {
                            Thread.sleep(WAIT_MS);
                        }
                    }
                    spent = 0;
                    length = 0;
                }
            }
        } catch (IOException | RuntimeException | InterruptedException e) {
            WFCore.LOGGER.error("Title video: slideshow instead", e);
            failed = true;
        }
    }

    /** @param mix share of {@code incoming}, of 256 */
    private static void copy(Picture picture, @Nullable Picture incoming, int mix, Frame frame) {
        Rect crop = picture.getCrop();
        frame.width = crop == null ? picture.getWidth() : crop.getWidth();
        frame.height = crop == null ? picture.getHeight() : crop.getHeight();
        int size = frame.width * frame.height * 3 / 2;
        if (frame.data.capacity() != size) {
            frame.data = MemoryUtil.memRealloc(frame.data, size);
        }
        frame.data.clear();
        for (int plane = 0; plane < 3; plane++) {
            byte[] from = picture.getPlaneData(plane), to = incoming == null ? from : incoming.getPlaneData(plane);
            int stride = picture.getPlaneWidth(plane), w = plane == 0 ? frame.width : frame.width / 2,
                    h = plane == 0 ? frame.height : frame.height / 2;
            if (incoming != null && incoming.getPlaneWidth(plane) != stride) {
                throw new IllegalStateException("clips differ in size");
            }
            byte[] row = new byte[w];
            for (int y = 0; y < h; y++) {
                int at = y * stride;
                // Decoder samples are signed, 0 = mid grey.
                if (incoming == null) {
                    for (int x = 0; x < w; x++) {
                        row[x] = (byte) (from[at + x] ^ 0x80);
                    }
                } else {
                    for (int x = 0; x < w; x++) {
                        row[x] = (byte) ((from[at + x] * (256 - mix) + to[at + x] * mix + 128 >> 8) ^ 0x80);
                    }
                }
                frame.data.put(row);
            }
        }
        frame.data.flip();
    }
}
