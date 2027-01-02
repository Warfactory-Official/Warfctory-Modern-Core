package com.norwood.wfcore.sensor.client;

import java.util.Locale;

import net.minecraft.client.resources.language.I18n;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.sensor.GridStationMachine.Status;
import com.norwood.wfcore.sensor.GridStationMachine;
import com.wf.gemrender.ui.Canvas;
import com.wf.wflib.ui.api.Binder;
import com.wf.wflib.ui.api.Subject;
import com.wf.wflib.ui.api.SubjectRef;
import com.wf.wflib.ui.api.UiEval;
import com.wf.wflib.ui.api.UiLayout;
import com.wf.wflib.ui.api.Widget;
import com.wf.wflib.ui.api.WidgetDef;

/** 4 units = 1 px of the block. */
abstract class StationDisplay<T extends GridStationMachine> implements WidgetDef {

    static final int WIDTH = 112, HEIGHT = 96;
    static final int LEFT = 5, RIGHT = 107;
    static final int GOOD = 0xFF78EBBE, WARM = 0xFFFFB048, DEAD = 0xFF8A969C;
    private static final int GLASS = 0xFF080E12, LABEL = 0xFF96AAB4;
    private static final int TITLE_Y = 4, STATUS_Y = 83;

    final Subject<T> subject;
    final UiLayout layout;
    final int wide, right;

    StationDisplay(String name, Class<T> type) {
        this(name, type, WIDTH);
    }

    StationDisplay(String name, Class<T> type, int wide) {
        this.wide = wide;
        right = wide - LEFT;
        subject = Subject.register(name, type);
        layout = new UiLayout(WFCore.id(name), this).absolute().withDesignSize(wide, HEIGHT);
    }

    static int tone(Status status) {
        return switch (status) {
            case ONLINE -> GOOD;
            case STARTING, MAINTENANCE, NO_LINK, NO_WATER -> WARM;
            case UNFORMED, NO_POWER -> DEAD;
        };
    }

    static String statusKey(GridStationMachine station) {
        Status status = station.getStatus();
        return "wfcore.sensor." + (status == Status.ONLINE ? station.kind() + "." + station.activity() : "status." + status.name().toLowerCase(Locale.ROOT));
    }

    /** Between the title and the status line. */
    abstract void paint(Canvas canvas, T station, int colour);

    /** Beside the status while online; empty = none. */
    String figure(T station) {
        return "";
    }

    @Override
    public final Widget create(Binder binder) {
        SubjectRef<T> ref = binder.subject(subject);
        return new Widget() {

            @Override
            public void measure(UiEval ev) {
                width = wide;
                height = HEIGHT;
            }

            @Override
            public void draw(UiEval ev, float x, float y, float w, float h) {
                T station = ref.get(ev);
                if (station != null) {
                    ev.canvas.push().translate(x, y);
                    frame(ev.canvas, station);
                    ev.canvas.pop();
                }
            }
        };
    }

    private void frame(Canvas canvas, T station) {
        Status status = station.getStatus();
        int colour = tone(status);
        canvas.fill(0, 0, wide, HEIGHT, GLASS);
        canvas.text(I18n.get("wfcore.sensor." + station.kind()), LEFT, TITLE_Y, LABEL, false);
        paint(canvas, station, colour);
        canvas.text(I18n.get(statusKey(station)), LEFT, STATUS_Y, colour, false);
        String beside = status == Status.STARTING ? (int) (station.getProgress(0) * 100 / station.getStartTicks()) + "%" :
                status == Status.ONLINE ? figure(station) : "";
        canvas.textRight(beside, right, STATUS_Y, colour, false);
    }
}
