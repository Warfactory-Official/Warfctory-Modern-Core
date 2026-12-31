package com.norwood.wfcore.gunworks.client;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.gunworks.BasicMillMachine;
import com.norwood.wfcore.gunworks.MillMachine;
import com.norwood.wfcore.gunworks.PartQuality;
import com.norwood.wfcore.screen.client.Panel;

final class MillDisplay {

    static final MonitorDisplay<BasicMillMachine> DISPLAY = of("basic_mill", BasicMillMachine.class);

    private static final float WORN = 0.15F;

    private MillDisplay() {}

    static <T extends MillMachine> MonitorDisplay<T> of(String name, Class<T> machine) {
        return new MonitorDisplay<>(name, machine, MillDisplay::paint);
    }

    private static void paint(Panel panel, MillMachine mill) {
        ItemStack making = mill.getMaking();
        boolean blind = mill.getWear() < 0;
        float left = 1 - mill.getWear();
        panel.well(4, 15, 92, 84);
        panel.text(8, 19, I18n.get("wfcore.mill.screen.job"), Panel.CYAN);
        if (!making.isEmpty()) {
            panel.text(8, 30, MillMachine.nameOf(PartQuality.setup(making)).getString(), 10, Panel.WHITE);
        }
        String done = MonitorDisplay.percent(mill.getJob(0)) + "%";
        panel.large(50 - 12 * done.length(), 46, 3, done, mill.isRunning() ? Panel.LIME : Panel.OFF);
        panel.bar(8, 76, 84, 8, mill.getJob(0), Panel.FILL);
        panel.text(8, 88, I18n.get("wfcore.mill.screen.cutter"), Panel.AMBER);
        panel.right(92, 88, blind ? "--" : MonitorDisplay.percent(left) + "%", blind || left < WORN ? Panel.LIGHT_RED : Panel.AMBER);
        MonitorDisplay.inner(panel, "wfcore.mill.screen.calibration", making.isEmpty() ? 0 : mill.getLevelOf(making), Panel.BLUE);
        MonitorDisplay.outer(panel, "wfcore.mill.screen.quality", mill.getQuality(), MonitorDisplay.POOR, Panel.AMBER);
        MonitorDisplay.state(panel, blind ? "wfcore.mill.no_cutter" : mill.isRunning() ? "wfcore.mill.screen.running" : "wfcore.mill.screen.idle",
                blind ? Panel.YELLOW : mill.isRunning() ? Panel.GREEN : Panel.GREY);
    }
}
