package com.norwood.wfcore.radar.client;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.machine.DeepScannerMachine;
import com.wf.gemrender.ui.Canvas;
import com.wf.wflib.ui.api.Binder;
import com.wf.wflib.ui.api.Subject;
import com.wf.wflib.ui.api.SubjectRef;
import com.wf.wflib.ui.api.UiEval;
import com.wf.wflib.ui.api.UiLayout;
import com.wf.wflib.ui.api.Widget;
import com.wf.wflib.ui.api.WidgetDef;

/** 8 units = 1 px of the block. */
final class DeepScannerDisplay implements WidgetDef {

    static final int WIDTH = 112, HEIGHT = 96;
    static final Subject<DeepScannerMachine> SCANNER = Subject.register("deep_scanner", DeepScannerMachine.class);
    static final UiLayout LAYOUT = new UiLayout(WFCore.id("deep_scanner"), new DeepScannerDisplay()).absolute().withDesignSize(WIDTH, HEIGHT);

    private static final int GLASS = 0xFF080E12, LABEL = 0xFF96AAB4, SEAM = 0xFF2C4A44, PULSE = 0x78EBBE;
    private static final int GOOD = 0xFF78EBBE, WARM = 0xFFFFB048, DEAD = 0xFF8A969C;
    private static final int[] STRATA = { 0xFF17302B, 0xFF132824, 0xFF10211F, 0xFF0C1A1A };
    private static final int LEFT = 5, RIGHT = 107, TITLE_Y = 4, STATUS_Y = 83, TOP = 22, THICK = 14, BOTTOM = TOP + 4 * THICK;
    private static final float MIDDLE = 56, SPEED = 1.1F, FADE = 75;
    private static final int WAVES = 3, ARC = 24;

    @Override
    public Widget create(Binder binder) {
        SubjectRef<DeepScannerMachine> subject = binder.subject(SCANNER);
        return new Widget() {

            @Override
            public void measure(UiEval ev) {
                width = WIDTH;
                height = HEIGHT;
            }

            @Override
            public void draw(UiEval ev, float x, float y, float w, float h) {
                DeepScannerMachine radar = subject.get(ev);
                if (radar != null) {
                    ev.canvas.push().translate(x, y);
                    paint(ev.canvas, radar);
                    ev.canvas.pop();
                }
            }
        };
    }

    private static String state(DeepScannerMachine scanner) {
        if (!scanner.isPowered()) {
            return "no_power";
        }
        if (scanner.isScanning()) {
            return scanner.isAnimAdvancing() ? "scanning" : "stalled";
        }
        return scanner.isFinished() ? "sent" : "ready";
    }

    private static void paint(Canvas canvas, DeepScannerMachine scanner) {
        String state = state(scanner);
        int colour = switch (state) {
            case "no_power" -> DEAD;
            case "stalled" -> WARM;
            default -> GOOD;
        };
        canvas.fill(0, 0, WIDTH, HEIGHT, GLASS);
        for (int layer = 0; layer < STRATA.length; layer++) {
            float top = TOP + layer * THICK;
            canvas.fill(LEFT, top, RIGHT, top + THICK, STRATA[layer]);
            for (int x = LEFT; x < RIGHT; x += 6) {
                canvas.fill(x, top + Mth.sin(x * 0.09F + layer * 2) * 1.5F, x + 6, top + 1 + Mth.sin(x * 0.09F + layer * 2) * 1.5F, SEAM);
            }
        }
        if (state.equals("scanning")) {
            for (int i = 0; i < WAVES; i++) {
                float r = scanner.sinceBlow() * SPEED - i * 7;
                if (r > 0) {
                    for (int k = 0; k < ARC; k++) {
                        float a = (float) Math.PI * k / ARC, b = (float) Math.PI * (k + 1) / ARC;
                        float x0 = MIDDLE + r * Mth.cos(a), y0 = TOP + r * Mth.sin(a), x1 = MIDDLE + r * Mth.cos(b), y1 = TOP + r * Mth.sin(b);
                        if (Math.max(y0, y1) < BOTTOM && Math.min(x0, x1) > LEFT && Math.max(x0, x1) < RIGHT) {
                            canvas.line(x0, y0, x1, y1, 1.2F, (int) (0xE0 * Math.max(0, 1 - r / FADE)) << 24 | PULSE);
                        }
                    }
                }
            }
        }
        canvas.fill(MIDDLE - 3, TOP - 4, MIDDLE + 3, TOP, colour);
        canvas.text(I18n.get("wfcore.radar.screen.deep"), LEFT, TITLE_Y, LABEL, false);
        canvas.text(I18n.get("wfcore.radar.screen." + state), LEFT, STATUS_Y, colour, false);
        if (scanner.isScanning()) {
            canvas.textRight((int) scanner.getProgressPercent() + "%", RIGHT, STATUS_Y, colour, false);
        }
    }
}
