package com.norwood.wfcore.power.heat.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import com.norwood.wfcore.power.heat.BoilerKind;
import com.norwood.wfcore.power.heat.BoilerMachine;
import com.norwood.wfcore.reactor.SteamGrade;

import java.util.Locale;

import static com.norwood.wfcore.power.heat.BoilerDesk.*;
import static com.norwood.wfcore.power.heat.client.HeatPaint.*;
import static com.norwood.wfcore.reactor.client.DeskPaint.ALARM;
import static com.norwood.wfcore.reactor.client.DeskPaint.AMBER;
import static com.norwood.wfcore.reactor.client.DeskPaint.CREAM;
import static com.norwood.wfcore.reactor.client.DeskPaint.GREEN;
import static com.norwood.wfcore.reactor.client.DeskPaint.PLATE;
import static com.norwood.wfcore.reactor.client.DeskPaint.ray;
import static com.norwood.wfcore.reactor.client.DeskPaint.write;

/** Paint of {@link com.norwood.wfcore.power.heat.BoilerDesk}: a sheet per metal, moving parts on its pixel grid. */
public final class BoilerDeskPainter {

    private static final Look BRONZE = new Look("bronze", 0xFF3A2614, 0xFFA3241A, 0xFF624E26, PLATE),
            STEEL = new Look("steel", 0xFF1D1D1D, 0xFFC2261C, 0xFF262524, 0xFFFFFFFF),
            TITANIUM = new Look("titanium", 0xFF4B3350, 0xFF7A2E8C, 0xFF665F68, PLATE),
            TUNGSTENSTEEL = new Look("tungstensteel", 0xFFC9DCF0, 0xFFFF7A2E, 0xFF485159, PLATE),
            SUPERHEATER = new Look("superheater", 0xFF1F3322, 0xFFC2521C, 0xFF1F2B21, 0xFFFFFFFF);
    private static final int WATER = 0xFF3F7FB0, STEAM = 0xFFD5DCE0, KNOB_U = 200;
    private static final float DANGER = 0.7F;

    private BoilerDeskPainter() {}

    private static Look look(BoilerKind kind) {
        return switch (kind) {
            case SMALL, BRONZE -> BRONZE;
            case STEEL -> STEEL;
            case TITANIUM -> TITANIUM;
            case TUNGSTENSTEEL -> TUNGSTENSTEEL;
            case SUPERHEATER -> SUPERHEATER;
        };
    }

    public static void paint(GuiGraphics g, int x, int y, BoilerMachine boiler) {
        Look look = look(boiler.kind);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.blit(look.sheet(), 0, 0, 0, 0, WIDTH, HEIGHT);
        if (boiler.isFormed()) live(g, boiler, look);
        g.pose().popPose();
    }

    private static void live(GuiGraphics g, BoilerMachine boiler, Look look) {
        float partial = partialTick();
        int percent = boiler.getPressurePercent(), supply = boiler.readout(BoilerMachine.SUPPLY) / 10;
        write(g, Component.literal(percent + "%"), PRESSURE_X + 0.5F, BIG_Y + 16, 30, look.ink());
        write(g, Component.literal(Integer.toString(boiler.getSteamRate())), STEAM_X + 0.5F, BIG_Y + 16, 30, look.ink());
        needle(g, look, PRESSURE_X, BIG_Y, BIG, boiler.needles.at(0, partial));
        needle(g, look, STEAM_X, BIG_Y, BIG, boiler.needles.at(1, partial));
        needle(g, look, HEAT_X, HEAT_Y, SMALL, boiler.needles.at(2, partial));
        glass(g, boiler.needles.at(3, partial), boiler.isSuperheater() ? STEAM : WATER);

        write(g, label("pressure"), PRESSURE_X, PLATE_Y + 3, 54, percent >= 100 * DANGER ? ALARM : percent > 0 ? AMBER : CREAM);
        write(g, label("steam"), STEAM_X, PLATE_Y + 3, 54, CREAM);
        write(g, label("heat"), HEAT_X, 53, 44, 0xFFFFFFFF);
        write(g, label(boiler.isSuperheater() ? "steam_in" : "water"), HEAT_X, 69, 46, 0xFFFFFFFF);
        write(g, Component.literal(supply + "%"), HEAT_X, 80, 44, 0xFFFFFFFF);

        if (boiler.hasGrades()) grades(g, boiler);
        else write(g, label("grade." + name(boiler.grade())), KNOB_X, 117, 62, look.plate());

        int state = boiler.readout(BoilerMachine.STATE);
        lamp(g, 0, "lamp.supply", state == BoilerMachine.DRY ? AMBER : 0);
        lamp(g, 1, "lamp.heat", state == BoilerMachine.NO_BED || state == BoilerMachine.COLD ? AMBER : 0);
        lamp(g, 2, "lamp.pressure", state == BoilerMachine.BLOCKED || state == BoilerMachine.BURST ? ALARM : 0);
        write(g, message(boiler, state), WIDTH / 2F, MESSAGE_Y + 3, WIDTH - 32, switch (state) {
            case BoilerMachine.RUNNING -> GREEN;
            case BoilerMachine.OFF -> 0xFFB5AD96;
            case BoilerMachine.BLOCKED, BoilerMachine.BURST -> ALARM;
            default -> AMBER;
        });
    }

    private static Component message(BoilerMachine boiler, int state) {
        return state == BoilerMachine.BLOCKED ? label("state." + state, boiler.secondsToBurst()) :
                state == BoilerMachine.DRY && boiler.isSuperheater() ? label("state.no_steam") : label("state." + state);
    }

    private static String name(SteamGrade grade) {
        return grade.name().toLowerCase(Locale.ROOT);
    }

    /** Painted at the button's own corner. */
    public static void power(GuiGraphics g, int x, int y, BoilerMachine boiler, boolean hovered) {
        HeatPaint.power(g, x, y, look(boiler.kind), boiler, boiler.needles.at(4, partialTick()), hovered);
    }

    private static float knobAngle(SteamGrade grade, SteamGrade strongest) {
        return -Mth.HALF_PI + (grade.ordinal() - strongest.ordinal() / 2F) * Mth.PI * 0.36F;
    }

    private static void grades(GuiGraphics g, BoilerMachine boiler) {
        SteamGrade strongest = boiler.kind.strongest;
        for (int i = 0; i <= strongest.ordinal(); i++) {
            SteamGrade grade = SteamGrade.values()[i];
            float angle = knobAngle(grade, strongest), dx = Mth.cos(angle), dy = Mth.sin(angle);
            boolean top = Math.abs(dx) < 0.1F;
            ray(g, KNOB_X, KNOB_Y, dx, dy, 14, 16, false, 0xFFFFFFFF);
            write(g, label("short." + name(grade)), KNOB_X + (top ? 0 : Math.signum(dx) * 14 + dx * 18), top ? KNOB_Y - 26 : KNOB_Y - 18, 24,
                    grade == boiler.grade() ? GREEN : IDLE);
        }
    }

    /** Points at the grade in use. Painted at the button's own corner. */
    public static void knob(GuiGraphics g, int x, int y, BoilerMachine boiler, boolean hovered) {
        g.blit(look(boiler.kind).sheet(), x, y, KNOB_U, HEIGHT + (hovered ? CONTROL : 0), CONTROL, CONTROL);
        float angle = knobAngle(boiler.grade(), boiler.kind.strongest);
        ray(g, x + 19, y + 19, Mth.cos(angle), Mth.sin(angle), 1, 8, true, 0xFFFFFFFF);
    }
}
