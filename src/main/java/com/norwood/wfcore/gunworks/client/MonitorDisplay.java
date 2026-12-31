package com.norwood.wfcore.gunworks.client;

import java.util.function.BiConsumer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.language.I18n;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.screen.client.Panel;
import com.wf.wflib.ui.api.Binder;
import com.wf.wflib.ui.api.Subject;
import com.wf.wflib.ui.api.SubjectRef;
import com.wf.wflib.ui.api.UiEval;
import com.wf.wflib.ui.api.UiLayout;
import com.wf.wflib.ui.api.Widget;
import com.wf.wflib.ui.api.WidgetDef;
import com.wf.wflib.ui.api.WorldScreens;

/** Picture on a Machine Monitor; the glass as in models/block/machine/part/monitor.json. */
final class MonitorDisplay<T extends MultiblockControllerMachine> implements WidgetDef {

    /** Below it a gun part is poor. */
    static final float POOR = 0.6F;
    private static final int WIDTH = 160, HEIGHT = 120, FPS = 10;
    private static final float PX = 1 / 16F, PROUD = 0.004F, YAW = -22.5F;

    private final Subject<T> subject;
    private final UiLayout layout;
    private final String title;
    private final BiConsumer<Panel, T> painter;

    MonitorDisplay(String name, Class<T> machine, BiConsumer<Panel, T> painter) {
        subject = Subject.register(name, machine);
        layout = new UiLayout(WFCore.id(name), this).absolute().withDesignSize(WIDTH, HEIGHT);
        this.painter = painter;
        title = "block.wfcore." + name;
    }

    /** {@code pose}: foot of the controller, front -Z. */
    void draw(PoseStack pose, MultiBufferSource buffers, T machine, int side, int up, int back) {
        pose.pushPose();
        pose.translate(side, up + 9 * PX, back);
        pose.mulPose(Axis.YP.rotationDegrees(YAW));
        pose.translate(0, 0, -PX - PROUD);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        WorldScreens.draw(pose, buffers, machine, layout, asked -> asked == subject ? machine : null, 12 * PX, 9 * PX, WIDTH, FPS);
        pose.popPose();
    }

    @Override
    public Widget create(Binder binder) {
        SubjectRef<T> ref = binder.subject(subject);
        return new Widget() {

            @Override
            public void measure(UiEval ev) {
                width = WIDTH;
                height = HEIGHT;
            }

            @Override
            public void draw(UiEval ev, float x, float y, float w, float h) {
                T machine = ref.get(ev);
                if (machine != null) {
                    ev.canvas.push().translate(x, y);
                    painter.accept(new Panel(ev.canvas, WIDTH, HEIGHT, I18n.get(title)), machine);
                    ev.canvas.font(null).pop();
                }
            }
        };
    }

    /** Of 0 .. 1, without the sign. */
    static String percent(float share) {
        return Integer.toString(Math.round(share * 100));
    }

    static void state(Panel panel, String key, int colour) {
        panel.lamp(4, 103, WIDTH - 8, I18n.get(key), colour);
    }

    /** At the right: one gauge, or the outer of two. */
    static void outer(Panel panel, String name, float share, float low, int colour) {
        panel.gauge(131, 26, 22, 58, I18n.get(name), percent(share), share, low, colour);
    }

    static void inner(Panel panel, String name, float share, int colour) {
        panel.gauge(102, 26, 22, 58, I18n.get(name), percent(share), share, 0, colour);
    }
}
