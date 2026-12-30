package com.norwood.wfcore.reactor.screens;

import java.util.List;

import com.norwood.wfcore.reactor.pwr.PwrMachine;
import com.norwood.wfcore.reactor.screens.PageData.Cells;
import com.norwood.wfcore.screen.ScreenLog;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

import static com.norwood.wfcore.reactor.pwr.PwrMachine.*;
import static com.norwood.wfcore.reactor.screens.PageData.*;

/** Shows one layer of the core at a time. */
final class PwrPage extends ReactorPage<PwrMachine> {

    private static final int LOWER = 10, HIGHER = 11, RODS_BY = 20;
    private static final int[] STEPS = { -10, -1, 1, 10 };
    private static final String KEY = "wfcore.reactor.pwr.desk.state.";

    PwrPage() {
        super("pwr", "pwr", 2, "hot", "cooling", "fuel", "few_rods", "venting", "scram");
    }

    /** Inside the walls: across, up, deep. */
    private static int[] inner(PwrMachine machine) {
        AABB all = machine.structureBounds();
        boolean along = machine.getFrontFacing().getStepX() != 0;
        return new int[] { (int) (along ? all.getZsize() : all.getXsize()) - 2, (int) all.getYsize() - 2, (int) (along ? all.getXsize() : all.getZsize()) - 2 };
    }

    @Override
    void write(PwrMachine machine, int view, PageData out) {
        int[] size = inner(machine);
        int layer = Mth.clamp(view, 0, size[1] - 1), core = machine.readout(CORE), hull = machine.readout(HULL), warn = machine.readout(WARN), in = machine.readout(ROD);
        double danger = warn / 1000.0;
        state(machine, Math.max(core, hull) >= warn, out);
        out.big(core >= hull ? "core" : "hull", Math.max(core, hull) / 10 + "%");
        out.limit(danger);
        out.reading("core", percent(core), core / 1000.0, danger, heat(core / 1000.0, danger));
        out.reading("hull", percent(hull), hull / 1000.0, danger, heat(hull / 1000.0, danger));
        out.reading("steam", machine.readout(STEAM) + " EU/t", machine.readout(STEAM) > 0 ? LIGHT_GREEN : GREY);
        out.reading("rods", in + "% → " + machine.readout(TARGET) + "%", in / 100.0, 1, GREY);
        out.reading("fuel", machine.readout(LOADED) + "/" + machine.readout(RODS), machine.readout(LEFT) / 1000.0, 1, GREEN);
        out.reading("flux", Integer.toString(machine.readout(FLUX)), WHITE);
        out.reading("coolant", machine.readout(FILL) / 10 + "%", machine.readout(FILL) / 1000.0, 1, machine.readout(LOOP) == LOOP_WATER ? LIGHT_BLUE :
                machine.readout(FILL) < LOW_FILL ? RED : GREEN);
        PwrMachine.Status status = machine.status();
        out.tiles(Math.max(core, hull) >= warn ? ScreenLog.ALARM : 0, machine.readout(STARVED) > 0 ? ScreenLog.ALARM : 0, status == PwrMachine.Status.NO_FUEL ? ScreenLog.WARNING : 0,
                machine.readout(RODS) > 0 && machine.readout(COVERAGE) < 100 ? ScreenLog.WARNING : 0, machine.readout(VENTING) > 0 ? ScreenLog.WARNING : 0,
                machine.isWorkingEnabled() ? 0 : ScreenLog.WARNING);
        out.tag.putString("layer", (layer + 1) + "/" + size[1]);
        out.hull(heat(hull / 1000.0, danger));

        Cells cells = out.cells(size[0], size[2]);
        for (int x = 0; x < size[0]; x++) {
            for (int z = 0; z < size[2]; z++) {
                int column = size[0] - 1 - x, row = size[2] - 1 - z;
                switch (machine.core(x, layer, z)) {
                    case EMPTY -> cells.fill(column, row, BLACK);
                    case FUEL -> cells.fill(column, row, heat(core / 1000.0, danger)).frame(column, row, LIGHT_CYAN).text(column, row, "F");
                    case CONTROL -> cells.fill(column, row, GREY, in / 100.0).frame(column, row, YELLOW).text(column, row, "R");
                    case CHANNEL -> cells.fill(column, row, machine.readout(STARVED) > 0 ? RED : BLUE).frame(column, row, LIGHT_BLUE).text(column, row, "C");
                    case HEATEX -> cells.fill(column, row, BROWN).text(column, row, "X");
                    case HEATSINK -> cells.fill(column, row, DARK).text(column, row, "H");
                    case SOURCE -> cells.fill(column, row, MAGENTA).text(column, row, "S");
                    case REFLECTOR -> cells.fill(column, row, WHITE).text(column, row, "N");
                }
            }
        }
        cells.send();
    }

    private static void state(PwrMachine machine, boolean hot, PageData out) {
        int seconds = machine.readout(MELTS_IN), covered = machine.readout(COVERAGE);
        PwrMachine.Status status = machine.status();
        if (hot) {
            out.state(KEY + (seconds < 0 ? "hot" : machine.isWorkingEnabled() ? "melting" : "melting_scrammed"), Math.max(0, seconds), ScreenLog.ALARM);
        } else if (machine.readout(LOOP) == LOOP_DRAINING) {
            out.state(KEY + "draining", 0, ScreenLog.WARNING);
        } else if (machine.readout(LOOP) == LOOP_CLOSED && machine.readout(FILL) < LOW_FILL) {
            out.state(KEY + "coolant_low", machine.readout(FILL) / 10, ScreenLog.WARNING);
        } else if (machine.readout(STARVED) > 0) {
            out.state(KEY + "no_cooling", 0, ScreenLog.ALARM);
        } else if (status == PwrMachine.Status.RUNNING && covered < 100) {
            out.state(KEY + "few_rods", covered, ScreenLog.WARNING);
        } else {
            out.state("wfcore.reactor.pwr.status." + status.ordinal(), 0, switch (status) {
                case RUNNING -> ScreenLog.CALM;
                case IDLE -> DULL;
                default -> ScreenLog.WARNING;
            });
        }
    }

    private static String percent(int thousandths) {
        return "%.1f%%".formatted(thousandths / 10.0);
    }

    @Override
    double trend(PwrMachine machine) {
        return Math.max(machine.readout(CORE), machine.readout(HULL)) / 1000.0;
    }

    @Override
    List<List<Key>> keys(CompoundTag data) {
        return List.of(List.of(Key.text("layer"), new Key(LOWER, "<"), Key.text(data.getString("layer")), new Key(HIGHER, ">")),
                List.of(Key.text("rods"), new Key(RODS_BY, "-10"), new Key(RODS_BY + 1, "-1"), new Key(RODS_BY + 2, "+1"), new Key(RODS_BY + 3, "+10")));
    }

    @Override
    void press(PwrMachine machine, ReactorScreen<PwrMachine> screen, int key) {
        if (key >= RODS_BY) machine.setRodTarget(machine.readout(TARGET) + STEPS[key - RODS_BY]);
        else screen.view = Mth.clamp(screen.view + (key == HIGHER ? 1 : -1), 0, inner(machine)[1] - 1);
    }
}
