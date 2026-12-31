package com.norwood.wfcore.client.title;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.lwjgl.opengl.GL11;

import com.norwood.wfcore.common.sound.WFSounds;
import com.wf.wflib.pda.api.client.PdaPower;

/**
 * First title screen of a game start: logo assembles large on the loading ground, slides to its menu place, lightning
 * uncovers the background, the PDA is raised and powers on.
 */
public final class TitleIntro {
    private static final float LARGE_HEIGHT = 0.56f;
    private static final float LARGE_WIDTH = 0.72f;
    private static final float LARGE_MIDDLE = 0.55f;

    /** Seconds. */
    private static final float LOADING_FADE = 0.4f;
    private static final float HOLD = 0.2f;
    private static final float SLIDE = 0.55f;
    private static final float RAISE_AT = 0.55f;
    private static final float RAISE = 0.7f;

    /** Two flashes: general flash limit = 3 per second. */
    private static final float SECOND_FLASH = 0.13f;
    private static final int FLASH = 0xDCE8FF;

    /** Frames in a row under the ground until uploads settle; the clock starts after them. */
    private static final int WARM = 10;
    private static final long WARM_MAX = 3_000_000_000L;
    private static final long SETTLED = 40_000_000L;
    /** Longest step of the clock, ns: it waits out freezes, reloads and other screens. */
    private static final long STEP = 100_000_000L;

    /** Menu music at full before the thunder. */
    private static final float MUSIC_FADE = 2.4f;

    static final PdaPower POWER = new PdaPower();

    private static SoundInstance sound;
    private static boolean done;
    private static boolean thundered;
    private static int warm;
    private static long warmSince;
    private static long lastFrame;
    private static long start;

    private TitleIntro() {
    }

    /** Not played yet and wanted. */
    static boolean pending() {
        return !done && TitleConfig.intro();
    }

    /** Menu music comes in with the logo. */
    static boolean quiet() {
        return !done && start == 0 && (!Minecraft.getInstance().isGameLoadFinished() || TitleConfig.intro());
    }

    /** {@code > 0}: the engine drops silent sounds. */
    public static float musicGain() {
        if (start == 0) {
            return 1;
        }
        float t = Math.clamp((System.nanoTime() - start) * 1e-9f / MUSIC_FADE, 0.03f, 1);
        return t * t;
    }

    /** {@link TitleLogo#render} clock in the menu. */
    static float logoSeconds(float screenTime) {
        return start == 0 ? TitleLogo.built() + screenTime
                : Math.max(TitleLogo.built(), (System.nanoTime() - start) * 1e-9f);
    }

    static void stop() {
        if (sound != null) {
            Minecraft.getInstance().getSoundManager().stop(sound);
        }
        finish();
    }

    private static void finish() {
        done = true;
        LoadingArt.closeEarly();
        POWER.finish();
        sound = null;
    }

    /** @return false => nothing drawn, the menu is the caller's */
    static boolean render(GuiGraphics graphics, int width, int height, int mouseX, int mouseY, float time) {
        if (!pending()) {
            finish();
            return false;
        }
        long now = System.nanoTime();
        float large = TitleLogo.fit(width, height, LARGE_HEIGHT, LARGE_WIDTH);
        float largeTop = TitleLogo.topOf(LARGE_MIDDLE * height, large);
        long frame = now - lastFrame;
        lastFrame = now;
        boolean covered = Minecraft.getInstance().getOverlay() != null;
        if (start == 0) {
            if (covered || warmSince == 0) {
                warmSince = now;
            }
            warm = covered || frame > SETTLED ? 0 : warm + 1;
            if (warm < WARM && now - warmSince < WARM_MAX) {
                POWER.arm(true);
                TitleBackground.render(graphics, width, height);
                TitlePda.render(graphics, width, height, -1, -1, time, 1);
                TitleLogo.render(graphics, width, largeTop, large, TitleLogo.built());
                clearDepth(graphics);
                if (!LoadingArt.early(graphics, 1, 1)) {
                    ground(graphics, width, height, 1);
                }
                return true;
            }
            start = now;
            sound = play(WFSounds.TITLE_INTRO.get());
        } else {
            start += covered ? frame : Math.max(0, frame - STEP);
        }
        float seconds = (now - start) * 1e-9f;
        float t = seconds - TitleLogo.built() - HOLD;
        float slide = Mth.clamp(t / SLIDE, 0, 1);
        if (slide < 1) {
            float chrome = 1 - seconds / LOADING_FADE;
            if (chrome <= 0) {
                LoadingArt.closeEarly();
            }
            if (!LoadingArt.early(graphics, 1, chrome)) {
                ground(graphics, width, height, 1 - Mth.clamp(slide * 2, 0, 1));
            }
            slide = slide * slide * (3 - 2 * slide);
            TitleLogo.render(graphics, width, Mth.lerp(slide, largeTop, TitleLogo.menuTop(height)),
                    Mth.lerp(slide, large, TitleLogo.menuScale(width, height)), seconds);
            return true;
        }
        if (!thundered) {
            thundered = true;
            play(WFSounds.TITLE_THUNDER.get());
        }
        t -= SLIDE;
        TitleBackground.render(graphics, width, height);
        float raise = Mth.clamp((t - RAISE_AT) / RAISE, 0, 1);
        POWER.seconds(Math.max(0, t - RAISE_AT));
        if (raise > 0) {
            TitlePda.render(graphics, width, height, mouseX, mouseY, time, raise);
        }
        TitleLogo.render(graphics, width, height, seconds);
        float flash = 0.9f * (float) Math.exp(-t / 0.045f);
        if (t >= SECOND_FLASH) {
            flash += 0.65f * (float) Math.exp(-(t - SECOND_FLASH) / 0.16f);
        }
        int alpha = (int) (255 * Math.min(flash, 0.9f));
        if (alpha > 2) {
            clearDepth(graphics);
            graphics.fill(0, 0, width, height, FastColor.ARGB32.color(alpha, FLASH));
        }
        if (!POWER.running()) {
            finish();
        }
        return true;
    }

    /** The PDA leaves near depths over the GUI plane. */
    private static void clearDepth(GuiGraphics graphics) {
        graphics.flush();
        RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
    }

    private static void ground(GuiGraphics graphics, int width, int height, float text) {
        graphics.fill(0, 0, width, height, LoadingArt.GROUND);
        LoadingArt.presents(graphics, width, height, text);
    }

    private static SoundInstance play(SoundEvent event) {
        SoundInstance instance = SimpleSoundInstance.forUI(event, 1, 1);
        Minecraft.getInstance().getSoundManager().play(instance);
        return instance;
    }
}
