package com.norwood.wfcore.client.title;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

import com.norwood.wfcore.WFCore;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * Replaces both loading overlays. Game start: "presents" line, which {@link TitleIntro} goes on under. Later reloads:
 * the turning logo.
 */
public final class LoadingArt {
    /** wf2 theme {@code back}; themes are not loaded yet. */
    static final int GROUND = 0xFF14161A;
    private static final int TRACK = 0xFF2A2D34;
    private static final int ACCENT = 0xFFA4281D;
    private static final ResourceLocation PRESENTS = WFCore.id("textures/gui/title/presents.png");
    private static final float PRESENTS_ASPECT = 1536 / 96f;
    private static final float PRESENTS_HEIGHT = 0.062f;
    private static final float PRESENTS_MIDDLE = 0.17f;
    private static final float BAR_MIDDLE = 0.86f;
    private static final float BAR_WIDTH = 0.3f;
    private static final float BAR_THICK = 1 / 108f;
    private static final float FADE_IN = 300;
    private static final float FADE_OUT = 500;

    private static boolean registered;

    private final Overlay overlay;
    private final ReloadInstance reload;
    private final Consumer<Optional<Throwable>> onFinish;
    private final boolean fadeIn;
    private final Runnable close;
    private final long opened = Util.getMillis();
    private long finished = -1;
    private float progress;
    /** Picture of {@code src/early}: {width, height, progress, opacity of all but the "presents" line}, pixels. */
    private static Consumer<float[]> early;

    @SuppressWarnings("unchecked")
    public LoadingArt(Overlay overlay, ReloadInstance reload, Consumer<Optional<Throwable>> onFinish, boolean fadeIn,
            Runnable close) {
        this.overlay = overlay;
        this.reload = reload;
        this.onFinish = onFinish;
        this.fadeIn = fadeIn;
        this.close = close;
        if (!fadeIn) {
            early = (Consumer<float[]>) System.getProperties().remove("wf2.window.draw");
        }
    }

    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        int width = graphics.guiWidth();
        int height = graphics.guiHeight();
        long now = Util.getMillis();
        progress = Mth.clamp(progress * 0.95f + reload.getActualProgress() * 0.05f, 0, 1);
        float alpha = finished < 0 && early(graphics, progress, 1) ? 1
                : stock(graphics, width, height, mouseX, mouseY, partialTick, now);

        if (finished < 0 && reload.isDone() && (!fadeIn || alpha == 1)) {
            finished = Util.getMillis();
            try {
                reload.checkExceptions();
                onFinish.accept(Optional.empty());
            } catch (Throwable throwable) {
                onFinish.accept(Optional.of(throwable));
            }
            if (mc.screen != null) {
                mc.screen.init(mc, width, height);
            }
            if (mc.screen instanceof WFTitleScreen && TitleIntro.pending()) {
                end(mc);
            }
        } else if (finished >= 0 && alpha <= 0) {
            end(mc);
        }
    }

    /** Later reloads, and starts without the window jar. */
    private float stock(GuiGraphics graphics, int width, int height, int mouseX, int mouseY, float partialTick, long now) {
        Minecraft mc = Minecraft.getInstance();
        float alpha = finished >= 0 ? 1 - (now - finished) / FADE_OUT : fadeIn ? (now - opened) / FADE_IN : 1;
        alpha = Mth.clamp(alpha, 0, 1);
        if (alpha < 1 && mc.screen != null) {
            mc.screen.render(graphics, finished >= 0 ? 0 : mouseX, finished >= 0 ? 0 : mouseY, partialTick);
            graphics.flush();
        }
        graphics.fill(RenderType.guiOverlay(), 0, 0, width, height, fade(GROUND, alpha));
        graphics.flush();
        RenderSystem.disableDepthTest();
        if (fadeIn && TitleLogo.ready()) {
            if (alpha == 1) {
                float scale = TitleLogo.menuScale(width, height);
                TitleLogo.render(graphics, width, TitleLogo.topOf(height * 0.5f, scale), scale,
                        TitleLogo.built() + (now - opened) * 1e-3f);
            }
        } else {
            presents(graphics, width, height, alpha);
        }
        bar(graphics, width, height, finished >= 0 ? 0 : alpha);
        RenderSystem.enableDepthTest();
        return alpha;
    }

    private void end(Minecraft mc) {
        // a failed reload has put its own overlay up
        if (mc.getOverlay() == overlay) {
            mc.setOverlay(null);
        }
        close.run();
        if (!TitleIntro.pending()) {
            closeEarly();
        }
    }

    /** @return false => window jar absent or picture closed */
    static boolean early(GuiGraphics graphics, float progress, float chrome) {
        if (early == null) {
            return false;
        }
        graphics.flush();
        var window = Minecraft.getInstance().getWindow();
        early.accept(new float[] {window.getWidth(), window.getHeight(), progress, chrome});
        return true;
    }

    static void closeEarly() {
        if (early != null) {
            early = null;
            ((Runnable) System.getProperties().remove("wf2.window.close")).run();
        }
    }

    private static int fade(int colour, float alpha) {
        return FastColor.ARGB32.color((int) (alpha * 255), colour);
    }

    private void bar(GuiGraphics graphics, int width, int height, float alpha) {
        if (alpha <= 0) {
            return;
        }
        var window = Minecraft.getInstance().getWindow();
        int w = Math.round(BAR_WIDTH * window.getWidth());
        int x = (window.getWidth() - w) / 2;
        int y = Math.round(BAR_MIDDLE * window.getHeight());
        int bottom = y + Math.max(2, Math.round(BAR_THICK * window.getHeight()));
        graphics.pose().pushPose();
        graphics.pose().scale(width / (float) window.getWidth(), height / (float) window.getHeight(), 1);
        graphics.fill(RenderType.guiOverlay(), x, y, x + w, bottom, fade(TRACK, alpha));
        graphics.fill(RenderType.guiOverlay(), x, y, x + Math.round(w * progress), bottom, fade(ACCENT, alpha));
        graphics.pose().popPose();
        graphics.flush();
    }

    /** Picture: no font exists before the first reload ends. */
    static void presents(GuiGraphics graphics, int width, int height, float alpha) {
        if (alpha <= 0) {
            return;
        }
        var textures = Minecraft.getInstance().getTextureManager();
        if (!registered) {
            textures.register(PRESENTS, new TitleLogo.MipmappedTexture(PRESENTS));
            registered = true;
        }
        textures.getTexture(PRESENTS).setFilter(true, true);
        float h = PRESENTS_HEIGHT * height;
        float w = h * PRESENTS_ASPECT;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        graphics.setColor(1, 1, 1, alpha);
        graphics.pose().pushPose();
        graphics.pose().translate((width - w) / 2, PRESENTS_MIDDLE * height - h / 2, 0);
        graphics.pose().scale(w, h, 1);
        graphics.blit(PRESENTS, 0, 0, 0, 0, 1, 1, 1, 1);
        graphics.pose().popPose();
        graphics.setColor(1, 1, 1, 1);
    }
}
