package com.norwood.wfcore.reactor.screens;

import java.util.List;

import com.norwood.wfcore.reactor.watz.WatzMachine;
import com.norwood.wfcore.reactor.watz.WatzSim;
import com.norwood.wfcore.screen.ScreenLog;

import net.minecraft.nbt.CompoundTag;

import static com.norwood.wfcore.reactor.screens.PageData.*;
import static com.norwood.wfcore.reactor.watz.WatzMachine.*;

/** Shows the whole stack, whichever segment is linked. */
final class WatzPage extends ReactorPage<WatzMachine> {

    private static final int SLOWER = 10, FASTER = 11;

    WatzPage() {
        super("watz", "watz", 0, "pump", "cooling", "mud", "hot", "tall", "scram");
    }

    @Override
    void write(WatzMachine machine, int view, PageData out) {
        List<WatzMachine> stack = machine.wholeStack();
        double warn = machine.readout(WARN) / 1000.0;
        int hottest = hottest(machine), flux = 0, pellets = 0, setting = machine.readout(SETTING), pump = machine.readout(PUMP), mud = machine.readout(MUD),
                alert = machine.readout(ALERT), full = WatzSim.SLOTS;
        for (WatzMachine segment : stack) {
            flux += segment.readout(FLUX);
            pellets += segment.readout(COUNT);
        }
        String idle = !machine.isWorkingEnabled() ? "stopped" : setting == 0 ? "pump_off" : pellets == 0 ? "empty" : "running";
        out.state(alert == FINE ? "wfcore.reactor.watz.desk.state." + idle : "wfcore.reactor.watz.gui.alert" + alert, 0,
                alert >= HOT ? ScreenLog.ALARM : alert != FINE ? ScreenLog.WARNING : idle.equals("running") ? ScreenLog.CALM : DULL);
        out.big("heat", hottest / 10 + "%");
        out.limit(warn);
        out.reading("heat", percent(hottest), hottest / 1000.0, warn, PageData.heat(hottest / 1000.0, warn));
        out.reading("steam", machine.readout(STEAM) + " mB/t", machine.readout(STEAM) > 0 ? LIGHT_GREEN : GREY);
        out.reading("flux", Integer.toString(flux), WHITE);
        out.reading("pellets", pellets + "/" + full * stack.size(), pellets / (double) (full * stack.size()), 1, LIGHT_CYAN);
        out.reading("stack", stack.size() + "/" + machine.readout(ROWS), stack.size() > machine.readout(ROWS) ? LIGHT_RED : WHITE);

        out.bar("pump", setting < 0 ? "-" : 100 * pump / PUMP_STEPS + "%", Math.max(0, pump) / (double) PUMP_STEPS, 1, LIGHT_CYAN);
        for (int i = 0; i < stack.size(); i++) {
            double heat = stack.get(i).readout(HEAT) / 1000.0;
            out.bar("#" + (stack.size() - i), Math.round(100 * heat) + "%", heat, warn, PageData.heat(heat, warn));
        }
        out.bar("mud", mud / 10 + "%", mud / 1000.0, machine.readout(MUD_LIMIT) / 1000.0, BROWN);
        out.tiles(setting <= 0 ? ScreenLog.WARNING : 0, machine.readout(STARVED) > 0 ? ScreenLog.ALARM : 0, mud >= machine.readout(MUD_LIMIT) ? ScreenLog.WARNING : 0,
                hottest >= machine.readout(DANGER) ? ScreenLog.ALARM : hottest >= machine.readout(WARN) ? ScreenLog.WARNING : 0,
                stack.size() > machine.readout(ROWS) ? ScreenLog.WARNING : 0, machine.isWorkingEnabled() ? 0 : ScreenLog.WARNING);
        out.tag.putString("speed", setting < 0 ? "-" : 100 * setting / PUMP_STEPS + "%");
    }

    private static int hottest(WatzMachine machine) {
        int most = 0;
        for (int heat : machine.heats()) most = Math.max(most, heat);
        return most;
    }

    private static String percent(int thousandths) {
        return "%.1f%%".formatted(thousandths / 10.0);
    }

    @Override
    double trend(WatzMachine machine) {
        return hottest(machine) / 1000.0;
    }

    @Override
    List<List<Key>> keys(CompoundTag data) {
        return List.of(List.of(Key.text("pump"), new Key(SLOWER, "-"), Key.text(data.getString("speed")), new Key(FASTER, "+")));
    }

    @Override
    void press(WatzMachine machine, ReactorScreen<WatzMachine> screen, int key) {
        machine.turnPump(key == FASTER ? 1 : -1);
    }
}
