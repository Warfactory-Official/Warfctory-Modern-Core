package com.norwood.wfcore.client.title;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

/** Title screen: slideshow, a held PDA whose screen is the menu, vanilla splash text beside it. */
public final class WFTitleScreen extends TitleScreen {
    private static Runnable pending;

    private final long start = System.nanoTime();

    public WFTitleScreen() {
        super(false);
    }

    static void defer(Runnable run) {
        pending = run;
    }

    @Override
    protected void init() {
        SplashRenderer splash = minecraft.getSplashManager().getSplash();
        TitleMenu.splash(splash == null ? "WARFACTORY" : splash.splash);
    }

    @Override
    public void tick() {
        Runnable run = pending;
        pending = null;
        if (run != null) {
            run.run();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float time = (System.nanoTime() - start) * 1e-9f;
        if (TitleIntro.render(graphics, width, height, mouseX, mouseY, time)) {
            return;
        }
        TitleBackground.render(graphics, width, height);
        TitlePda.render(graphics, width, height, mouseX, mouseY, time, 1);
        TitleLogo.render(graphics, width, height, TitleIntro.logoSeconds(time));
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (TitleIntro.pending()) {
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && TitleCredits.isOpen()) {
            TitleCredits.close();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && !TitleIntro.pending()) {
            TitlePda.press(true);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0) {
            TitlePda.press(false);
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        TitlePda.wheel((float) scrollY);
        return true;
    }

    @Override
    public void removed() {
        TitlePda.close();
    }
}
