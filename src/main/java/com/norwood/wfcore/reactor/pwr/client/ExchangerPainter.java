package com.norwood.wfcore.reactor.pwr.client;

import com.norwood.wfcore.reactor.pwr.CoolantExchanger;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import static com.norwood.wfcore.reactor.client.DeskPaint.*;

/** Window of the Coolant Heat Exchanger. */
public final class ExchangerPainter {

    public static final int WIDTH = 200, HEIGHT = 112;
    private static final String KEY = "wfcore.reactor.pwr.exchanger.";
    private static final ResourceLocation SHEET = sheet("pwr_exchanger");

    private ExchangerPainter() {}

    public static void paint(GuiGraphics g, int x, int y, CoolantExchanger exchanger) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        blit(g, SHEET, 0, 0, 0, 0, WIDTH, HEIGHT);
        if (exchanger.isFormed()) live(g, exchanger);
        g.pose().popPose();
    }

    private static void live(GuiGraphics g, CoolantExchanger exchanger) {
        int id = exchanger.readout(CoolantExchanger.COOLANT);
        row(g, 0, "coolant", id == 0 ? Component.literal("-") : BuiltInRegistries.FLUID.byId(id).getFluidType().getDescription(), CREAM);
        row(g, 1, "hot", flow(exchanger.readout(CoolantExchanger.HOT)), CREAM);
        row(g, 2, "water", flow(exchanger.readout(CoolantExchanger.WATER)), CREAM);
        row(g, 3, "steam", Component.translatable(KEY + "eu", exchanger.readout(CoolantExchanger.STEAM_EU)), DIGITS);
        row(g, 4, "efficiency", Component.literal(exchanger.readout(CoolantExchanger.EFFICIENCY) / 10 + "%"), CREAM);
        CoolantExchanger.Status status = exchanger.status();
        plate(g, 8, HEIGHT - 17, WIDTH - 16, Component.translatable(KEY + "status." + status.ordinal()),
                status == CoolantExchanger.Status.RUNNING ? GREEN : status == CoolantExchanger.Status.NO_COOLANT ? DULL : AMBER);
    }

    private static Component flow(int amount) {
        return Component.translatable(KEY + "flow", amount);
    }

    private static void row(GuiGraphics g, int row, String key, Component value, int colour) {
        int y = 9 + 17 * row;
        write(g, Component.translatable(KEY + key), 44, y + 3, 56, CREAM);
        plate(g, 74, y, WIDTH - 82, value, colour);
    }
}
