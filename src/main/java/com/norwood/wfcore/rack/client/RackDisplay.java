package com.norwood.wfcore.rack.client;

import net.minecraft.client.resources.language.I18n;

import com.gregtechceu.gtceu.api.GTValues;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.rack.RackAim;
import com.norwood.wfcore.rack.RackMotion;
import com.norwood.wfcore.rack.ServerRackMachine;
import com.wf.gemrender.ui.Canvas;
import com.wf.wflib.ui.api.Binder;
import com.wf.wflib.ui.api.Subject;
import com.wf.wflib.ui.api.SubjectRef;
import com.wf.wflib.ui.api.UiEval;
import com.wf.wflib.ui.api.UiLayout;
import com.wf.wflib.ui.api.Widget;
import com.wf.wflib.ui.api.WidgetDef;

/** The strip of glass over the shelves; 4 units = 1 px of the model. */
final class RackDisplay implements WidgetDef {

    static final int WIDTH = 176, HEIGHT = 36;
    static final Subject<ServerRackMachine> RACK = Subject.register("server_rack", ServerRackMachine.class);
    static final UiLayout LAYOUT = new UiLayout(WFCore.id("server_rack"), new RackDisplay()).absolute().withDesignSize(WIDTH, HEIGHT);

    private static final int GLASS = 0xFF080E12, UNLIT = 0xFF122526, LABEL = 0xFF96AAB4, COOL = 0xFF96C8DC;
    private static final int GOOD = 0xFF78EBBE, WARM = 0xFFFFB048, DANGER = 0xFFFF5A4A, DEAD = 0xFF8A969C;
    private static final int WARM_FROM = 75;
    /** a b c d e f g */
    private static final int[] SEGMENTS = { 0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F };
    private static final int DIGITS = 4;

    @Override
    public Widget create(Binder binder) {
        SubjectRef<ServerRackMachine> subject = binder.subject(RACK);
        return new Widget() {

            @Override
            public void measure(UiEval ev) {
                width = WIDTH;
                height = HEIGHT;
            }

            @Override
            public void draw(UiEval ev, float x, float y, float w, float h) {
                ServerRackMachine rack = subject.get(ev);
                if (rack != null) {
                    ev.canvas.push().translate(x, y);
                    paint(ev.canvas, rack);
                    ev.canvas.pop();
                }
            }
        };
    }

    private static void paint(Canvas canvas, ServerRackMachine rack) {
        ServerRackMachine.Status status = rack.getStatus();
        int colour = switch (status) {
            case OFF, NO_POWER, EMPTY -> DEAD;
            case CRITICAL -> DANGER;
            case OVERHEATED, HOT, NO_MEMORY, MEMORY_LIMIT -> WARM;
            case IDLE, RUNNING -> GOOD;
        };
        canvas.fill(0, 0, WIDTH, HEIGHT, GLASS);
        int tier = rack.getTier(null, 0, RackAim.SHELVES * RackAim.SLOTS);
        String name = I18n.get("wfcore.rack.name");
        canvas.text(tier == GTValues.LV ? name : name + " " + GTValues.VN[tier], 5, 2, LABEL, false);

        int value = rack.getOutput();
        for (int i = 0, unit = 1000; i < DIGITS; i++, unit /= 10) {
            digit(canvas, 6 + i * 13, 14, value >= unit || unit == 1 ? value / unit % 10 : -1, colour);
        }
        canvas.text("CWU/t", 59, 24, colour, false);

        canvas.text(I18n.get("wfcore.rack.status." + status.name().toLowerCase(java.util.Locale.ROOT)), 92, 2, colour, false);
        String degrees = rack.getTemperature() + "°C";
        canvas.textRight(degrees, WIDTH - 4, 2, rack.getTemperature() > WARM_FROM ? WARM : COOL, false);

        float[] history = rack.motion.history;
        for (int i = 0; i < RackMotion.HISTORY; i++) {
            float bar = Math.max(1, history[i] * 18);
            canvas.fill(92 + i * 3.6F, 32 - bar, 94.6F + i * 3.6F, 32, colour & 0xFFFFFF | 0x96 + i * 4 << 24);
        }
    }

    /** @param value -1 = blank */
    private static void digit(Canvas canvas, float x, float y, int value, int colour) {
        int lit = value < 0 ? 0 : SEGMENTS[value];
        float w = 10, h = 18, m = y + h / 2;
        bar(canvas, x, y + 1, w, false, lit & 1, colour);
        bar(canvas, x + w - 1, y, h / 2, true, lit & 2, colour);
        bar(canvas, x + w - 1, m, h / 2, true, lit & 4, colour);
        bar(canvas, x, y + h - 1, w, false, lit & 8, colour);
        bar(canvas, x + 1, m, h / 2, true, lit & 16, colour);
        bar(canvas, x + 1, y, h / 2, true, lit & 32, colour);
        bar(canvas, x, m, w, false, lit & 64, colour);
    }

    /** Six-sided, 2.2 thick, its long axis from (x, y). */
    private static void bar(Canvas canvas, float x, float y, float length, boolean upright, int lit, int colour) {
        int argb = lit == 0 ? UNLIT : colour;
        float a = 0.3F, b = 1.4F, t = 1.1F, c = length - b, d = length - a;
        if (upright) {
            canvas.fill(x - t, y + b, x + t, y + c, argb);
            canvas.triangle(x, y + a, x - t, y + b, x + t, y + b, argb);
            canvas.triangle(x, y + d, x + t, y + c, x - t, y + c, argb);
        } else {
            canvas.fill(x + b, y - t, x + c, y + t, argb);
            canvas.triangle(x + a, y, x + b, y + t, x + b, y - t, argb);
            canvas.triangle(x + d, y, x + c, y - t, x + c, y + t, argb);
        }
    }
}
