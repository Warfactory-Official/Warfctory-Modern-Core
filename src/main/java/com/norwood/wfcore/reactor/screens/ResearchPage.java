package com.norwood.wfcore.reactor.screens;

import java.util.List;

import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.research.ResearchReactorContent;
import com.norwood.wfcore.reactor.research.ResearchReactorMachine;
import com.norwood.wfcore.reactor.research.ResearchReactorSim;
import com.norwood.wfcore.reactor.screens.PageData.Cells;
import com.norwood.wfcore.screen.ScreenLog;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;

import static com.norwood.wfcore.reactor.research.ResearchReactorMachine.*;
import static com.norwood.wfcore.reactor.screens.PageData.*;

/** Shows the plates and, under them, the capsules. */
final class ResearchPage extends ReactorPage<ResearchReactorMachine> {

    private static final int RODS_BY = 20, LOW_WATER = 8;
    private static final int[] STEPS = { 10, 1, -1, -10 };
    private static final double HOT = 0.8;

    ResearchPage() {
        super("research_reactor", "research_reactor", 0, "hot", "water", "source", "spent", "done", "scram");
    }

    @Override
    void write(ResearchReactorMachine machine, int view, PageData out) {
        int heat = machine.readout(HEAT), flux = machine.readout(FLUX), water = machine.readout(WATER), rods = machine.readout(ROD);
        double share = trend(machine);
        int source = Item.getId(ResearchReactorContent.PLATE_SOURCE.get()), loaded = 0;
        boolean sourced = false, spent = false, done = false;
        Cells cells = out.cells(ResearchReactorSim.COLUMNS, ResearchReactorSim.ROWS);
        for (int i = 0; i < ResearchReactorSim.PLATES; i++) {
            int x = i % ResearchReactorSim.COLUMNS, y = i / ResearchReactorSim.COLUMNS, item = machine.slotItem(i);
            if (item == 0) {
                cells.fill(x, y, BLACK).frame(x, y, GREY);
                continue;
            }
            loaded++;
            sourced |= item == source;
            spent |= machine.slotSpent(i);
            double left = 1 - machine.slotWear(i) / 100.0;
            cells.fill(x, y, machine.slotSpent(i) ? LIGHT_RED : left(left)).frame(x, y, LIGHT_CYAN)
                    .rod(x, y, item, machine.slotSpent(i) ? RodHost.SPENT : (byte) (RodHost.FULL * left));
        }
        cells.send();
        for (int i = 0; i < CAPSULES; i++) {
            int slot = ResearchReactorSim.PLATES + i, dose = machine.slotWear(slot), seconds = machine.secondsLeft(i);
            boolean full = dose >= 100, empty = machine.slotItem(slot) == 0;
            done |= full;
            out.bar(empty ? "empty" : Item.byId(machine.slotItem(slot)).getDescriptionId(), empty ? "" : full || seconds < 0 ? dose + "%" : "%d:%02d".formatted(seconds / 60, seconds % 60),
                    empty ? 0 : dose / 100.0, 1, full ? YELLOW : LIGHT_GREEN);
        }
        state(machine, loaded, sourced, done, out);
        out.big("heat", heat + "°C");
        out.limit(HOT);
        out.reading("heat", heat + "°C", share, HOT, PageData.heat(share, HOT));
        out.reading("flux", Integer.toString(flux), WHITE);
        out.reading("rods", rods + "% → " + machine.readout(TARGET) + "%", rods / 100.0, 1, LIGHT_GREEN);
        out.reading("water", water + "/" + MOST_WATER, water / (double) MOST_WATER, 1, water < LOW_WATER ? LIGHT_RED : LIGHT_BLUE);
        out.tiles(share >= HOT ? ScreenLog.ALARM : 0, water == 0 ? ScreenLog.ALARM : water < LOW_WATER ? ScreenLog.WARNING : 0, sourced ? 0 : ScreenLog.WARNING, spent ? ScreenLog.WARNING : 0,
                done ? ScreenLog.WARNING : 0, machine.isWorkingEnabled() ? 0 : ScreenLog.WARNING);
    }

    private static void state(ResearchReactorMachine machine, int loaded, boolean sourced, boolean done, PageData out) {
        String key = switch (machine.shownStatus()) {
            case HOT -> "hot";
            case SCRAMMED -> "scrammed";
            case RUNNING -> machine.readout(WATER) == 0 ? "dry" : done ? "done" : "running";
            case IDLE -> loaded == 0 ? "no_fuel" : !sourced ? "no_source" : machine.readout(TARGET) == 0 ? "rods" : "idle";
        };
        out.state("wfcore.reactor.research.desk.state." + key, 0, switch (key) {
            case "hot", "dry" -> ScreenLog.ALARM;
            case "scrammed", "done" -> ScreenLog.WARNING;
            case "running" -> ScreenLog.CALM;
            default -> DULL;
        });
    }

    @Override
    double trend(ResearchReactorMachine machine) {
        return machine.readout(HEAT) / (double) Math.max(1, machine.readout(MELTS_AT));
    }

    @Override
    List<List<Key>> keys(CompoundTag data) {
        return List.of(List.of(Key.text("rods"), new Key(RODS_BY, "+10"), new Key(RODS_BY + 1, "+1"), new Key(RODS_BY + 2, "-1"), new Key(RODS_BY + 3, "-10")));
    }

    @Override
    void press(ResearchReactorMachine machine, ReactorScreen<ResearchReactorMachine> screen, int key) {
        machine.moveRods(STEPS[key - RODS_BY]);
    }
}
