package com.norwood.wfcore.reactor.screens;

import java.util.ArrayList;
import java.util.List;

import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.rbmk.RbmkMachine;
import com.norwood.wfcore.reactor.rbmk.RbmkShape;
import com.norwood.wfcore.reactor.rbmk.RbmkSim;
import com.norwood.wfcore.reactor.screens.PageData.Cells;
import com.norwood.wfcore.screen.ScreenLog;

import net.minecraft.nbt.CompoundTag;

import static com.norwood.wfcore.reactor.screens.PageData.*;

final class RbmkPage extends ReactorPage<RbmkMachine> {

    private static final String[] VIEWS = { "heat", "fuel", "rods", "flux", "xenon" };
    private static final int HEAT = 0, FUEL = 1, RODS = 2, FLUX = 3, VIEW = 10, OUT = 20, IN = 30;
    private static final double STEP = 0.1, BRIGHT_FLUX = 100, MUCH_XENON = 0.5;
    private static final byte[] GROUPS = { RED, YELLOW, GREEN, LIGHT_BLUE, MAGENTA };
    /** Per column type, where the view has nothing to tell about it. */
    private static final byte[] TYPES = { NONE, DARK, DARK, CYAN, DARK, DARK, BLACK, GREY, BROWN, LIGHT_BLUE, DARK };

    RbmkPage() {
        super("rbmk", "rbmk", HEAT, "heat", "az5", "loose", "xenon", "steam", "spent", "stopped");
    }

    @Override
    void watched(RbmkMachine machine) {
        machine.desk();
    }

    @Override
    void write(RbmkMachine machine, int view, PageData out) {
        CompoundTag desk = machine.desk();
        double limit = desk.getInt("limit"), warn = desk.getInt("warn") / limit;
        int heat = desk.getInt("heat"), peak = desk.getInt("peak"), xenon = desk.getInt("xenon");
        byte[] targets = desk.getByteArray("targets");
        String state = desk.getString("state");
        out.state("wfcore.reactor.rbmk.desk.state." + state, 0, switch (state) {
            case "running" -> ScreenLog.CALM;
            case "scrammed", "loose" -> ScreenLog.WARNING;
            case "idle", "unfuelled" -> DULL;
            default -> ScreenLog.ALARM;
        });
        out.big("heat", heat + "°C");
        out.limit(warn);
        out.view(VIEWS[view]);
        out.tag.putInt("shown", view);
        out.tag.putByteArray("targets", targets);
        out.reading("heat", heat + "°C", heat / limit, warn, heat(heat / limit, warn));
        out.reading("steam", desk.getInt("power") + " EU/t", desk.getInt("power") > 0 ? LIGHT_GREEN : GREY);
        out.reading("az5", peak == 0 ? "..." : peak + "°C", peak / limit, warn, heat(peak / limit, warn));
        out.reading("xenon", xenon + "%", xenon / 100.0, MUCH_XENON, MAGENTA);
        out.reading("flux", Integer.toString(desk.getInt("flux")), WHITE);
        out.tiles(heat >= warn * limit ? ScreenLog.ALARM : 0, peak >= limit ? ScreenLog.ALARM : peak >= warn * limit ? ScreenLog.WARNING : 0, desk.getBoolean("loose") ? ScreenLog.WARNING : 0,
                xenon >= 100 * MUCH_XENON ? ScreenLog.WARNING : 0, desk.getBoolean("dry") ? ScreenLog.ALARM : 0, desk.getBoolean("spent") ? ScreenLog.WARNING : 0,
                desk.getBoolean("on") ? 0 : ScreenLog.WARNING);

        RbmkShape shape = machine.shape();
        Cells cells = out.cells(shape.wide, shape.deep);
        for (int z = 0; z < shape.deep; z++) {
            for (int x = 0; x < shape.wide; x++) {
                if (shape.column(x, z)) cell(machine, view, z * RbmkSim.WIDTH + x, cells, shape.wide - 1 - x, shape.deep - 1 - z, limit, warn, desk.getByteArray("poison"));
            }
        }
        cells.send();
    }

    private static void cell(RbmkMachine machine, int view, int i, Cells cells, int x, int y, double limit, double warn, byte[] poison) {
        int type = machine.columnType(i);
        byte left = type == RbmkSim.FUEL ? machine.shownShare(i) : RodHost.NO_ROD;
        boolean loaded = left != RodHost.NO_ROD, control = type == RbmkSim.CONTROL || type == RbmkSim.AUTO;
        byte group = type == RbmkSim.CONTROL ? GROUPS[machine.group(i)] : WHITE;
        if (control) cells.frame(x, y, group);
        else if (type == RbmkSim.FUEL) cells.frame(x, y, loaded ? LIGHT_CYAN : GREY);
        cells.fill(x, y, TYPES[type]);
        if (view == HEAT) {
            cells.fill(x, y, heat(machine.heat(i) / limit, warn)).text(x, y, Integer.toString(machine.heat(i)));
        } else if (view == RODS && control) {
            cells.fill(x, y, group, 1 - machine.level(i)).text(x, y, Integer.toString(Math.round(100 * machine.level(i))));
        } else if (view != RODS && type == RbmkSim.IRRADIATION) {
            cells.fill(x, y, LIGHT_CYAN, machine.level(i));
        } else if (type == RbmkSim.FUEL && view != RODS) {
            if (!loaded) cells.fill(x, y, BLACK);
            else if (view == FUEL) cells.fill(x, y, left == RodHost.SPENT ? LIGHT_RED : left(RodHost.left(left))).rod(x, y, machine.rodKind(i), left);
            else if (view == FLUX) cells.fill(x, y, LIGHT_CYAN, Math.sqrt(machine.flux(i) / BRIGHT_FLUX)).text(x, y, Integer.toString(machine.flux(i)));
            else cells.fill(x, y, MAGENTA, poison[i] / 100.0).text(x, y, Integer.toString(poison[i]));
        }
    }

    @Override
    double trend(RbmkMachine machine) {
        CompoundTag desk = machine.desk();
        return desk.getInt("heat") / (double) desk.getInt("limit");
    }

    @Override
    List<List<Key>> keys(CompoundTag data) {
        List<Key> views = new ArrayList<>(), out = new ArrayList<>(), set = new ArrayList<>(), in = new ArrayList<>();
        for (int i = 0; i < VIEWS.length; i++) views.add(new Key(VIEW + i, VIEWS[i], data.getInt("shown") == i));
        byte[] targets = data.getByteArray("targets");
        for (int g = 0; g < targets.length; g++) {
            out.add(new Key(OUT + g, "+", GROUPS[g]));
            set.add(Key.text(targets[g] + "%"));
            in.add(new Key(IN + g, "-", GROUPS[g]));
        }
        return List.of(views, out, set, in);
    }

    @Override
    void press(RbmkMachine machine, ReactorScreen<RbmkMachine> screen, int key) {
        if (key >= IN) machine.moveGroup(key - IN, -STEP);
        else if (key >= OUT) machine.moveGroup(key - OUT, STEP);
        else screen.view = key - VIEW;
    }
}
