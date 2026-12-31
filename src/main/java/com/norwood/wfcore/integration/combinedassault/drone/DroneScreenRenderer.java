package com.norwood.wfcore.integration.combinedassault.drone;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.wf.gemrender.iris.ShaderPacks;
import com.wf.gemrender.ui.Canvas;
import com.wf.wflib.cam.api.client.CameraFeedCache;
import com.wf.wflib.ui.api.Binder;
import com.wf.wflib.ui.api.Subject;
import com.wf.wflib.ui.api.SubjectRef;
import com.wf.wflib.ui.api.UiEval;
import com.wf.wflib.ui.api.UiLayout;
import com.wf.wflib.ui.api.Widget;
import com.wf.wflib.ui.api.WidgetDef;
import com.wf.wflib.ui.api.WorldScreens;
import org.apache.commons.lang3.StringUtils;
import org.joml.Matrix4f;

/** Feed as its own quad, labels over it: the picture keeps the camera's own rate and range. */
public class DroneScreenRenderer implements BlockEntityRenderer<DroneScreenBlockEntity> {

    private static final float BEZEL = 1 / 16F, FRONT = -2 / 16F + 0.002F, ASPECT = 16 / 9F;
    private static final int LABEL_FPS = 4;
    /** Shaderpacks add sunlight to the picture; by eye, Complementary + BSL. */
    private static final int SUNLIT = 0xFF909090;

    public DroneScreenRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(DroneScreenBlockEntity screen, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!screen.leads()) {
            return;
        }
        float width = screen.width() - 2 * BEZEL, height = screen.height() - 2 * BEZEL;
        float w = Math.min(width, height * ASPECT), h = w / ASPECT;
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-screen.getBlockState().getValue(DroneScreenBlock.FACING).toYRot()));
        pose.translate((screen.width() - 1) / 2F, (screen.height() - 1) / 2F, FRONT);
        Matrix4f at = pose.last().pose();
        float distance = (float) Math.sqrt(at.m30() * at.m30() + at.m31() * at.m31() + at.m32() * at.m32());
        int feed = screen.info().feed();
        boolean picture = false;
        if (feed != 0) {
            CameraFeedCache.request(feed, pixels(w, distance), distance);
            ResourceLocation texture = CameraFeedCache.texture(feed);
            picture = texture != null && CameraFeedCache.drawable(feed);
            if (picture) {
                quad(buffers, at, texture, w, h, 0, 0, 1, ShaderPacks.inUse() ? SUNLIT : -1);
            }
        }
        boolean live = picture;
        ResourceLocation labels = WorldScreens.texture(screen, Labels.LAYOUT, subject -> subject == Labels.SCREEN ? new Shown(screen.info(), live) : null,
                distance, w, h, Labels.WIDTH, LABEL_FPS, 0);
        if (labels != null) {
            quad(buffers, at, labels, w, h, 0.002F, 1, 0, -1);
        }
        pose.popPose();
    }

    private static void quad(MultiBufferSource buffers, Matrix4f at, ResourceLocation texture, float w, float h, float z, float bottom, float top, int tint) {
        VertexConsumer buffer = buffers.getBuffer(RenderType.text(texture));
        float x = w / 2, y = h / 2;
        buffer.addVertex(at, -x, -y, z).setColor(tint).setUv(0, bottom).setLight(LightTexture.FULL_BRIGHT);
        buffer.addVertex(at, x, -y, z).setColor(tint).setUv(1, bottom).setLight(LightTexture.FULL_BRIGHT);
        buffer.addVertex(at, x, y, z).setColor(tint).setUv(1, top).setLight(LightTexture.FULL_BRIGHT);
        buffer.addVertex(at, -x, y, z).setColor(tint).setUv(0, top).setLight(LightTexture.FULL_BRIGHT);
    }

    private static int pixels(float width, float distance) {
        Minecraft mc = Minecraft.getInstance();
        double half = Math.tan(Math.toRadians(Math.max(30, mc.options.fov().get())) / 2) * Math.max(0.5, distance);
        return (int) Math.clamp(mc.getWindow().getHeight() * width / (2 * half), 1, 4096);
    }

    @Override
    public boolean shouldRenderOffScreen(DroneScreenBlockEntity screen) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return (int) CameraFeedCache.FALLOFF_DISTANCE + DroneScreenBlock.MAX_WIDTH;
    }

    @Override
    public AABB getRenderBoundingBox(DroneScreenBlockEntity screen) {
        return new AABB(screen.getBlockPos()).minmax(new AABB(screen.getBlockPos()
                .relative(DroneScreenBlock.right(screen.getBlockState()), screen.width() - 1).above(screen.height() - 1)));
    }

    private record Shown(DroneScreenBlockEntity.Info info, boolean picture) {}

    private record Labels() implements WidgetDef {

        static final int WIDTH = 320, HEIGHT = 180;
        static final Subject<Shown> SCREEN = Subject.register("drone_screen", Shown.class);
        static final UiLayout LAYOUT = new UiLayout(WFCore.id("drone_screen"), new Labels()).absolute().withDesignSize(WIDTH, HEIGHT);

        private static final int PLATE = 0xC0101214, TEXT = 0xFFF0ECE6, DIM = 0xFFB8AEA3, DARK = 0xFF0A0E10;
        private static final String KEY = "wfcore.drone_screen.";

        @Override
        public Widget create(Binder binder) {
            SubjectRef<Shown> subject = binder.subject(SCREEN);
            return new Widget() {

                @Override
                public void measure(UiEval ev) {
                    width = WIDTH;
                    height = HEIGHT;
                }

                @Override
                public void draw(UiEval ev, float x, float y, float w, float h) {
                    Shown shown = subject.get(ev);
                    if (shown != null) {
                        ev.canvas.push().translate(x, y);
                        paint(ev.canvas, shown.info, shown.picture);
                        ev.canvas.pop();
                    }
                }
            };
        }

        private static void paint(Canvas canvas, DroneScreenBlockEntity.Info info, boolean picture) {
            if (!picture) {
                canvas.fill(0, 0, WIDTH, HEIGHT, DARK);
                canvas.push().translate(WIDTH / 2F, 70).scale(2);
                canvas.textCentred(I18n.get(KEY + (info.count() == 0 ? "idle" : info.feed() == 0 ? "no_signal" : "waiting")), 0, 0, TEXT, false);
                canvas.pop();
                if (info.count() == 0) {
                    canvas.textCentred(I18n.get(KEY + "idle.help"), WIDTH / 2F, 96, DIM, false);
                }
            }
            // The camera's own readout fills the corners.
            if (!info.name().isEmpty()) {
                String text = StringUtils.capitalize(info.name());
                text += info.task().isEmpty() ? "" : ": " + I18n.get("wfcore.gui.drone_port.flight." + info.task());
                text += info.count() > 1 ? "  " + (info.index() + 1) + " / " + info.count() : "";
                float half = canvas.width(text) / 2F + 5;
                canvas.fill(WIDTH / 2F - half, HEIGHT - 20, WIDTH / 2F + half, HEIGHT - 6, PLATE);
                canvas.textCentred(text, WIDTH / 2F, HEIGHT - 17, TEXT, false);
            }
        }
    }
}
