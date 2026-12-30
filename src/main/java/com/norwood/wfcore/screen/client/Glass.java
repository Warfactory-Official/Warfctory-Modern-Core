package com.norwood.wfcore.screen.client;

import java.util.function.Consumer;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.WFCore;
import com.wf.gemrender.ui.Canvas;
import com.wf.wflib.ui.api.Binder;
import com.wf.wflib.ui.api.Subject;
import com.wf.wflib.ui.api.SubjectRef;
import com.wf.wflib.ui.api.UiEval;
import com.wf.wflib.ui.api.UiLayout;
import com.wf.wflib.ui.api.Widget;
import com.wf.wflib.ui.api.WidgetDef;
import com.wf.wflib.ui.api.WorldScreens;

import net.minecraft.client.renderer.MultiBufferSource;

import org.jetbrains.annotations.Nullable;

/** A lit surface in the world that a painter fills. */
public final class Glass {

    private static final int IDLE_FPS = 10, POINTED_FPS = 40;

    private record Shown(float width, float height, Consumer<Canvas> painter) {}

    private Glass() {}

    /**
     * Centred on {@code pose}, facing its +Z.
     *
     * @param owner whose glass it is, the same object every frame
     */
    public static void draw(PoseStack pose, MultiBufferSource buffers, Object owner, float width, float height, float unitsWide,
                            float unitsHigh, boolean pointed, Consumer<Canvas> painter) {
        Shown shown = new Shown(unitsWide, unitsHigh, painter);
        WorldScreens.draw(pose, buffers, owner, Whole.LAYOUT, subject -> subject == Whole.SHOWN ? shown : null, width, height,
                unitsWide, pointed ? POINTED_FPS : IDLE_FPS);
    }

    /** Block cursor over the cell at {@code pointed}. */
    public static void cursor(Canvas canvas, @Nullable float[] pointed) {
        if (pointed == null) return;
        float x = (float) Math.floor(pointed[0] / Terminal.CELL) * Terminal.CELL, y = (float) Math.floor(pointed[1] / Terminal.LINE) * Terminal.LINE;
        canvas.fill(x, y, x + Terminal.CELL, y + Terminal.LINE, 0x90FFFFFF);
    }

    private record Whole() implements WidgetDef {

        static final Subject<Shown> SHOWN = Subject.register("control_screen", Shown.class);
        static final UiLayout LAYOUT = new UiLayout(WFCore.id("control_screen"), new Whole()).absolute();

        @Override
        public Widget create(Binder binder) {
            SubjectRef<Shown> subject = binder.subject(SHOWN);
            return new Widget() {

                @Override
                public void measure(UiEval ev) {
                    Shown shown = subject.get(ev);
                    width = shown == null ? 0 : shown.width;
                    height = shown == null ? 0 : shown.height;
                }

                @Override
                public void draw(UiEval ev, float x, float y, float w, float h) {
                    Shown shown = subject.get(ev);
                    if (shown != null) {
                        ev.canvas.push().translate(x, y);
                        shown.painter.accept(ev.canvas);
                        ev.canvas.pop();
                    }
                }
            };
        }
    }
}
