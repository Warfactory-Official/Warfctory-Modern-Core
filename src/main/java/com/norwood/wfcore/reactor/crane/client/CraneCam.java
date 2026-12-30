package com.norwood.wfcore.reactor.crane.client;

import java.io.IOException;
import java.util.IdentityHashMap;
import java.util.Map;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.crane.CraneMachine;
import com.norwood.wfcore.reactor.crane.Gantry;
import com.norwood.wfcore.screen.client.Terminal;
import com.wf.gemrender.light.LightSink;
import com.wf.gemrender.light.Lights;
import com.wf.gemrender.ui.Canvas;
import com.wf.wflib.cam.api.client.FeedPass;
import com.wf.wflib.cam.api.client.FeedTexture;
import com.wf.wflib.cam.api.client.OffscreenView;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Picture from below a crane's trolley, down along its mast. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CraneCam {

    private static final int WIDTH = 640, HEIGHT = 480, UNITS = 260;
    /** Between two pictures while the crane moves, while it stands. */
    private static final long MOVING = 100_000_000L, STANDING = 250_000_000L, STALE = 3_000_000_000L;
    private static final float FOV = 72, PITCH = 75;
    /** Half the opening of the cross, in blocks where the rod lands. */
    private static final float SPOT = 0.3F;
    /** Below the bridge, beside the cask. */
    private static final double HEIGHT_OVER_RUNWAY = 1.5, ASIDE = 1.2;
    /** Light at the lens below which infrared goes on, above which it goes off. */
    private static final float DARK = 6, BRIGHT = 8;
    private static final Map<CraneMachine, Feed> FEEDS = new IdentityHashMap<>();

    /** Of the infrared illuminator beside the lens. */
    private static final float LAMP_RANGE = 48, LAMP_INNER = 25, LAMP_OUTER = 60, LAMP_INTENSITY = 40, LAMP_SOFTNESS = 6;

    private static ShaderInstance shader;
    /** Where the illuminator is while its camera films in the dark. */
    @Nullable
    private static Vec3 lamp;

    private CraneCam() {}

    @SubscribeEvent
    static void onShaders(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), WFCore.id("crane_cam"), DefaultVertexFormat.POSITION_TEX),
                loaded -> shader = loaded);
    }

    static {
        Lights.register(CraneCam::illuminate);
        NeoForge.EVENT_BUS.addListener(CraneCam::onFrame);
        NeoForge.EVENT_BUS.addListener(CraneCam::onLogout);
    }

    private static final class Feed {

        final ResourceLocation id;
        final FeedTexture texture = new FeedTexture();
        final OffscreenView view = OffscreenView.sharedGrid();
        final RenderType type;
        @Nullable
        TextureTarget target;
        long wanted, taken = System.nanoTime() - STANDING;
        boolean drawn, infrared;

        Feed(CraneMachine crane) {
            id = WFCore.id("crane_cam/" + Long.toUnsignedString(crane.getBlockPos().asLong()));
            type = RenderType.create("wfcore_crane_cam", DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS, 256, false, false,
                    RenderType.CompositeState.builder()
                            .setShaderState(new RenderStateShard.ShaderStateShard(this::shader))
                            .setTextureState(new RenderStateShard.TextureStateShard(id, false, false))
                            .createCompositeState(false));
        }

        private ShaderInstance shader() {
            shader.safeGetUniform("Infrared").set(infrared ? 1F : 0F);
            return shader;
        }

        void close() {
            view.close();
            if (target == null) return;
            Minecraft.getInstance().getTextureManager().release(id);
            target.destroyBuffers();
        }
    }

    /** Keeps the picture coming; {@code pose} = its middle, facing +Z. */
    static void draw(CraneMachine crane, Matrix4f pose, MultiBufferSource buffers, float wide, float high) {
        Feed feed = FEEDS.computeIfAbsent(crane, Feed::new);
        feed.wanted = System.nanoTime();
        if (!feed.drawn) return;
        VertexConsumer quad = buffers.getBuffer(feed.type);
        float x = wide / 2, y = high / 2;
        quad.addVertex(pose, -x, -y, 0).setUv(0, 0);
        quad.addVertex(pose, x, -y, 0).setUv(1, 0);
        quad.addVertex(pose, x, y, 0).setUv(1, 1);
        quad.addVertex(pose, -x, y, 0).setUv(0, 1);
    }

    /** At most one picture a frame. */
    private static void onFrame(RenderFrameEvent.Pre event) {
        if (FEEDS.isEmpty()) return;
        long now = System.nanoTime();
        FEEDS.entrySet().removeIf(entry -> {
            boolean gone = entry.getKey().isRemoved() || now - entry.getValue().wanted > STALE;
            if (gone) entry.getValue().close();
            return gone;
        });
        Map.Entry<CraneMachine, Feed> due = null;
        for (Map.Entry<CraneMachine, Feed> entry : FEEDS.entrySet()) {
            if (now - entry.getValue().taken >= (moves(entry.getKey()) ? MOVING : STANDING) && (due == null || entry.getValue().taken < due.getValue().taken)) due = entry;
        }
        if (due == null) return;
        due.getValue().taken = now;
        take(due.getKey(), due.getValue(), event.getPartialTick());
    }

    private static boolean moves(CraneMachine crane) {
        return crane.trolley(0) != crane.trolley(1) || crane.bridge(0) != crane.bridge(1) || crane.drop(0) != crane.drop(1);
    }

    private static void illuminate(LightSink sink, float partial) {
        if (lamp == null || !FeedPass.active()) return;
        sink.spot(lamp.x, lamp.y, lamp.z, FeedPass.look().toVector3f(), new Vector3f(0, 1, 0), LAMP_RANGE, LAMP_INNER, LAMP_OUTER,
                0xFFFFFF, LAMP_INTENSITY, null, false, false, LAMP_SOFTNESS);
    }

    private static void take(CraneMachine crane, Feed feed, DeltaTracker delta) {
        Gantry gantry = crane.gantry();
        if (gantry == null) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        Direction ahead = crane.getFrontFacing().getOpposite();
        Vec3 eye = gantry.point(crane.trolley(partial), gantry.y() + HEIGHT_OVER_RUNWAY, crane.bridge(partial)).relative(ahead, -ASIDE);
        if (feed.target == null) {
            feed.target = new TextureTarget(WIDTH, HEIGHT, true, Minecraft.ON_OSX);
            feed.target.setClearColor(0, 0, 0, 1);
            Minecraft.getInstance().getTextureManager().register(feed.id, feed.texture);
        }
        try {
            feed.infrared = light(crane.getLevel(), BlockPos.containing(eye), partial) < (feed.infrared ? BRIGHT : DARK);
            lamp = feed.infrared ? eye : null;
            if (!feed.view.render(eye, ahead.toYRot(), PITCH, 0, FOV, feed.target, delta)) return;
            float high = (float) UNITS * HEIGHT / WIDTH;
            Canvas canvas = Canvas.shared().begin(feed.target.frameBufferId, WIDTH, HEIGHT, UNITS, high, true);
            try {
                overlay(new Terminal(canvas, UNITS, high), crane, feed.infrared, partial, eye.y - landing(crane, eye.relative(ahead, ASIDE)));
                canvas.font(null);
            } finally {
                canvas.end();
            }
            feed.texture.adopt(feed.target.getColorTextureId());
            feed.drawn = true;
        } finally {
            lamp = null;
            Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        }
    }

    private static float light(Level level, BlockPos at, float partial) {
        float day = level instanceof ClientLevel client ? client.getSkyDarken(partial) : 1;
        return Math.max(level.getBrightness(LightLayer.BLOCK, at), level.getBrightness(LightLayer.SKY, at) * day);
    }

    /** Height of what lies under the mast. */
    private static double landing(CraneMachine crane, Vec3 mast) {
        Level level = crane.getLevel();
        return level.clip(new ClipContext(mast, new Vec3(mast.x, level.getMinBuildHeight(), mast.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE,
                Minecraft.getInstance().getCameraEntity())).getLocation().y;
    }

    /** @param deep from the lens down to what lies under the mast */
    private static void overlay(Terminal terminal, CraneMachine crane, boolean infrared, float partial, double deep) {
        float cos = Mth.cos(PITCH * Mth.DEG_TO_RAD), sin = Mth.sin(PITCH * Mth.DEG_TO_RAD), away = (float) (ASIDE * cos + deep * sin);
        float scale = terminal.height / 2 / (float) Math.tan(FOV / 2 * Mth.DEG_TO_RAD) / away;
        float x = terminal.width / 2, y = terminal.height / 2 - (float) (ASIDE * sin - deep * cos) * scale;
        float in = Math.max(4, SPOT * scale), out = in + 9;
        for (int side : new int[] { -1, 1 }) {
            bar(terminal.canvas, x + side * in, y - 0.75F, x + side * out, y + 0.75F);
            bar(terminal.canvas, x - 0.75F, y + side * in, x + 0.75F, y + side * out);
        }
        label(terminal, I18n.get("wfcore.reactor.rod_crane.cam"), 8, 6);
        if (infrared) label(terminal, "IR", terminal.width - 2 * Terminal.CELL - 8, 6);
        label(terminal, "%.1f m".formatted(crane.drop(partial) - CraneMachine.DRAWN), 8, terminal.height - Terminal.LINE - 6);
    }

    private static void bar(Canvas canvas, float x0, float y0, float x1, float y1) {
        float left = Math.min(x0, x1), right = Math.max(x0, x1), top = Math.min(y0, y1), bottom = Math.max(y0, y1);
        canvas.fill(left - 0.75F, top - 0.75F, right + 0.75F, bottom + 0.75F, 0xB0000000);
        canvas.fill(left, top, right, bottom, Terminal.WHITE);
    }

    private static void label(Terminal terminal, String text, float x, float y) {
        terminal.canvas.fill(x - 3, y - 1, x + text.length() * Terminal.CELL + 3, y + Terminal.LINE + 1, 0xA0000000);
        terminal.glyphs(text, x, y, Terminal.WHITE);
    }

    private static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        FEEDS.values().forEach(Feed::close);
        FEEDS.clear();
    }
}
