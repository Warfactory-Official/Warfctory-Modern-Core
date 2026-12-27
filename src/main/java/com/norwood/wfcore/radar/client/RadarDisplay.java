package com.norwood.wfcore.radar.client;

import net.minecraft.client.resources.language.I18n;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.machine.RadarMachine;
import com.wf.gemrender.ui.Canvas;
import com.wf.wflib.ui.api.Binder;
import com.wf.wflib.ui.api.Subject;
import com.wf.wflib.ui.api.SubjectRef;
import com.wf.wflib.ui.api.UiEval;
import com.wf.wflib.ui.api.UiLayout;
import com.wf.wflib.ui.api.Widget;
import com.wf.wflib.ui.api.WidgetDef;

/** 8 units = 1 px of the block. */
final class RadarDisplay implements WidgetDef {

    static final int WIDTH = 112, HEIGHT = 96;
    static final Subject<RadarMachine> RADAR = Subject.register("radar", RadarMachine.class);
    static final UiLayout LAYOUT = new UiLayout(WFCore.id("radar"), new RadarDisplay()).absolute().withDesignSize(WIDTH, HEIGHT);

    private static final int GLASS = 0xFF080E12, LABEL = 0xFF96AAB4, DISH = 0xFF0A1A18, RING = 0xFF1C4640, SWEEP = 0x78EBBE;
    private static final int GOOD = 0xFF78EBBE, WARM = 0xFFFFB048, DEAD = 0xFF8A969C;
    private static final float CX = 56, CY = 49, R = 30;
    private static final int LEFT = 5, RIGHT = 107, TITLE_Y = 4, STATUS_Y = 83;
    /** Of the glow behind the sweep. */
    private static final int WEDGES = 12;
    private static final float WEDGE = 0.09F;

    @Override
    public Widget create(Binder binder) {
        SubjectRef<RadarMachine> subject = binder.subject(RADAR);
        return new Widget() {

            @Override
            public void measure(UiEval ev) {
                width = WIDTH;
                height = HEIGHT;
            }

            @Override
            public void draw(UiEval ev, float x, float y, float w, float h) {
                RadarMachine radar = subject.get(ev);
                if (radar != null) {
                    ev.canvas.push().translate(x, y);
                    paint(ev.canvas, radar);
                    ev.canvas.pop();
                }
            }
        };
    }

    private static String state(RadarMachine radar) {
        if (!radar.isPowered()) {
            return "no_power";
        }
        if (radar.isScanning()) {
            return radar.isAnimAdvancing() ? "scanning" : "stalled";
        }
        if (radar.isFinished()) {
            return "finished";
        }
        if (!radar.hasSession()) {
            return "idle";
        }
        return !radar.allCalibratorsPlaced() ? "calibrators" : radar.isComputationReady() ? "ready" : "no_compute";
    }

    private static void paint(Canvas canvas, RadarMachine radar) {
        String state = state(radar);
        int colour = switch (state) {
            case "no_power" -> DEAD;
            case "stalled", "calibrators", "no_compute" -> WARM;
            default -> GOOD;
        };
        canvas.fill(0, 0, WIDTH, HEIGHT, GLASS);
        canvas.disc(CX, CY, R, DISH);
        if (radar.isPowered()) {
            float at = (float) Math.toRadians(radar.turn(radar.getLevel().getGameTime()) - 90);
            for (int i = 0; i < WEDGES; i++) {
                canvas.sector(CX, CY, R, at - (i + 1) * WEDGE, WEDGE, (int) (0x70 * (1 - i / (float) WEDGES)) << 24 | SWEEP);
            }
            canvas.line(CX, CY, CX + R * (float) Math.cos(at), CY + R * (float) Math.sin(at), 1, GOOD);
        }
        for (int i = 1; i <= 3; i++) {
            canvas.ring(CX, CY, R * i / 3, 0.7F, RING);
        }
        canvas.line(CX - R, CY, CX + R, CY, 0.6F, RING);
        canvas.line(CX, CY - R, CX, CY + R, 0.6F, RING);
        canvas.text(I18n.get("wfcore.radar.screen"), LEFT, TITLE_Y, LABEL, false);
        canvas.text(I18n.get("wfcore.radar.screen." + state), LEFT, STATUS_Y, colour, false);
        if (radar.isScanning()) {
            canvas.textRight((int) radar.getProgressPercent() + "%", RIGHT, STATUS_Y, colour, false);
        }
    }
}
