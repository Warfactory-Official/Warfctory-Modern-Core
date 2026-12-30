package com.norwood.wfcore.power.rtg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.rtg.RtgHatchMachine;
import com.norwood.wfcore.power.rtg.RtgPelletItem;
import com.norwood.wfcore.reactor.client.DeskPaint;

import static com.norwood.wfcore.power.rtg.RtgDesk.*;

/** Paint of {@link com.norwood.wfcore.power.rtg.RtgDesk}. */
public final class RtgDeskPainter {

    private static final ResourceLocation SHEET = WFCore.id("textures/gui/desk/rtg.png");

    private RtgDeskPainter() {}

    public static void paint(GuiGraphics g, int x, int y, RtgHatchMachine hatch) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(SHEET, 0, 0, 0, 0, WIDTH, HEIGHT, 256, 128);
        DeskPaint.write(g, Component.translatable("wfcore.rtg.desk.title"), WIDTH / 2F, 6, 120, DeskPaint.CREAM);
        DeskPaint.write(g, Component.translatable("wfcore.rtg.desk.power", hatch.getOutput()), WIDTH / 2F, LCD_Y + 4, 140, DeskPaint.DIGITS);
        DeskPaint.write(g, hatch.getSecondsLeft() == 0 ? Component.translatable("wfcore.rtg.desk.empty") :
                Component.translatable("wfcore.rtg.desk.left", RtgPelletItem.time(hatch.getSecondsLeft())),
                WIDTH / 2F, LCD_Y + 17, 140, DeskPaint.CREAM);
        g.pose().popPose();
    }

    public static void slot(GuiGraphics g, int x, int y) {
        DeskPaint.bevel(g, x, y, 18, 18, 0xFF24271F, 0xFF10120E, 0xFF8C9078);
    }
}
