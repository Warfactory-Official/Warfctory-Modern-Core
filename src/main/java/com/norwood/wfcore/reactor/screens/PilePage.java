package com.norwood.wfcore.reactor.screens;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.pile.PileContent;
import com.norwood.wfcore.reactor.pile.PileMachine;
import com.norwood.wfcore.reactor.pile.PileShape;
import com.norwood.wfcore.reactor.screens.PageData.Cells;
import com.norwood.wfcore.screen.ScreenLog;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;

import static com.norwood.wfcore.reactor.pile.PileMachine.*;
import static com.norwood.wfcore.reactor.screens.PageData.*;

/** Shows the front with its fuel channels. */
final class PilePage extends ReactorPage<PileMachine> {

    private static final String[] VIEWS = { "heat", "rods", "flux" };
    private static final int BY_HEAT = 0, BY_RODS = 1, VIEW = 10, RODS_BY = 20, LOW_AIR = 25;
    private static final int[] STEPS = { -10, -1, 1, 10 };
    private static final double WARN = 600, FIRE = 800, END = 1000, BRIGHT_FLUX = 100;

    PilePage() {
        super("pile", "chicago_pile", BY_HEAT, "hot", "fire", "air", "source", "waste", "scram");
    }

    @Override
    void write(PileMachine machine, int view, PageData out) {
        PileMachine.Status status = machine.shownStatus();
        int heat = machine.readout(HEAT), air = machine.readout(AIR), save = machine.readout(SAVE), collapse = machine.readout(COLLAPSE);
        int in = 100 - machine.getRodPermille() / 10, set = 100 - machine.getRodTarget();
        boolean fire = status == PileMachine.Status.FIRE, choked = status == PileMachine.Status.RUNNING && air == 0;
        String state = fire ? save > 0 ? "fire" : "lost" : choked ? "no_air" : status.name().toLowerCase(Locale.ROOT);
        out.state("wfcore.reactor.pile.desk.state." + state, fire ? save > 0 ? save : collapse : 0, fire || choked || status == PileMachine.Status.HOT ? ScreenLog.ALARM :
                status == PileMachine.Status.SCRAMMED ? ScreenLog.WARNING : status == PileMachine.Status.IDLE ? DULL : ScreenLog.CALM);
        out.big("heat", heat + "°C");
        out.limit(WARN / END);
        out.view(VIEWS[view]);
        out.tag.putInt("shown", view);
        out.reading("heat", heat + "°C", heat / END, WARN / END, heat(heat / END, WARN / END));
        out.reading("air", air + "%", air / 100.0, 1, air < LOW_AIR ? LIGHT_RED : LIGHT_CYAN);
        out.reading("rods", in + "% → " + set + "%", in / 100.0, 1, GREY);
        out.reading("fire", fire ? collapse + " s" : "-", fire ? LIGHT_RED : GREY);
        out.reading("flux", Integer.toString(machine.readout(FLUX)), WHITE);

        PileShape shape = machine.shape();
        int deep = shape.deep, source = Item.getId(PileContent.NEUTRON_SOURCE.get()), waste = Item.getId(PileContent.WASTE.get());
        boolean sourced = false, wasted = false;
        Cells cells = out.cells(shape.wide, shape.high);
        for (int x = 0; x < shape.wide; x++) {
            for (int y = 0; y < shape.high; y++) cells.fill(x, y, BLACK);
        }
        for (int c = 0; c < shape.channels(); c++) {
            int x = shape.wide - 1 - shape.channelX(c), y = shape.high - 1 - shape.channelY(c), loaded = 0;
            boolean spent = false;
            for (int slot = c * deep; slot < (c + 1) * deep; slot++) {
                int item = machine.slotItem(slot);
                if (item != 0) loaded++;
                sourced |= item == source;
                spent |= item == waste;
            }
            wasted |= spent;
            int hot = machine.getChannelHeat(c), flux = machine.getChannelFlux(c) / 10, last = (c + 1) * deep - 1;
            if (view == BY_HEAT) {
                cells.fill(x, y, heat(hot / END, WARN / END)).text(x, y, Integer.toString(hot));
            } else if (view == BY_RODS) {
                cells.fill(x, y, spent ? YELLOW : GREEN, loaded / (double) deep);
                if (machine.slotItem(last) != 0) {
                    cells.rod(x, y, machine.slotItem(last), machine.slotItem(last) == waste ? RodHost.SPENT : (byte) (RodHost.FULL * (100 - machine.slotWear(last)) / 100));
                }
            } else {
                cells.fill(x, y, LIGHT_CYAN, Math.sqrt(flux / BRIGHT_FLUX)).text(x, y, Integer.toString(flux));
            }
            cells.frame(x, y, hot >= FIRE ? LIGHT_RED : hot >= WARN ? YELLOW : loaded > 0 ? LIGHT_CYAN : GREY);
        }
        cells.send();
        out.tiles(heat >= WARN ? ScreenLog.ALARM : 0, fire ? ScreenLog.ALARM : 0, air == 0 ? ScreenLog.ALARM : air < LOW_AIR ? ScreenLog.WARNING : 0, sourced ? 0 : ScreenLog.WARNING,
                wasted ? ScreenLog.WARNING : 0, machine.isWorkingEnabled() ? 0 : ScreenLog.WARNING);
    }

    @Override
    double trend(PileMachine machine) {
        return machine.readout(HEAT) / END;
    }

    @Override
    List<List<Key>> keys(CompoundTag data) {
        List<Key> views = new ArrayList<>();
        for (int i = 0; i < VIEWS.length; i++) views.add(new Key(VIEW + i, VIEWS[i], data.getInt("shown") == i));
        return List.of(views, List.of(Key.text("rods"), new Key(RODS_BY, "-10"), new Key(RODS_BY + 1, "-1"), new Key(RODS_BY + 2, "+1"), new Key(RODS_BY + 3, "+10")));
    }

    @Override
    void press(PileMachine machine, ReactorScreen<PileMachine> screen, int key) {
        if (key >= RODS_BY) machine.moveRods(STEPS[key - RODS_BY]);
        else screen.view = key - VIEW;
    }
}
