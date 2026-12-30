package com.norwood.wfcore.reactor.screens;

import com.gregtechceu.gtceu.api.machine.MetaMachine;

import com.norwood.wfcore.reactor.ScramHost;
import com.norwood.wfcore.screen.ScreenLog;
import com.norwood.wfcore.screen.ScreenSource;

import net.minecraft.nbt.CompoundTag;

/** One reactor's {@link ReactorPage}. All screens linked to it share the chosen view. */
final class ReactorScreen<M extends MetaMachine & ScramHost> implements ScreenSource {

    private final ReactorPage<M> page;
    private final M machine;
    private final ScreenLog log = new ScreenLog();
    private String state = "";
    int view;

    ReactorScreen(ReactorPage<M> page, M machine) {
        this.page = page;
        this.machine = machine;
        view = page.view;
    }

    @Override
    public String screenPage() {
        return page.id;
    }

    @Override
    public void writeScreen(CompoundTag out) {
        out.putBoolean("on", machine.isWorkingEnabled());
        page.write(machine, view, new PageData(out));
        String now = out.getString("state");
        if (!state.isEmpty() && !state.equals(now)) log.add(machine.getLevel(), now, out.getInt("value"), out.getInt("weight") % PageData.DULL);
        state = now;
        log.write(out);
    }

    @Override
    public double screenTrend() {
        return page.trend(machine);
    }

    @Override
    public void watched() {
        page.watched(machine);
    }

    @Override
    public void pressScreen(int button) {
        if (button > ReactorPage.STOP) page.press(machine, this, button);
        else if (machine.isWorkingEnabled() == (button == ReactorPage.STOP)) machine.hitScram();
    }
}
