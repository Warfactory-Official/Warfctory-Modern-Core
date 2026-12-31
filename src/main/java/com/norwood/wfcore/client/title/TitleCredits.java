package com.norwood.wfcore.client.title;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.wf.wflib.pda.api.client.PdaShell;
import com.wf.wflib.ui.api.Signals;
import com.wf.wflib.ui.api.Subject;
import com.wf.wflib.ui.api.WidgetDef;
import com.wf.wflib.ui.api.widget.Button;
import com.wf.wflib.ui.api.widget.Point;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.server.packs.resources.Resource;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

import com.norwood.wfcore.WFCore;

import static com.wf.wflib.ui.api.Ui.at;
import static com.wf.wflib.ui.api.Ui.button;
import static com.wf.wflib.ui.api.Ui.list;
import static com.wf.wflib.ui.api.Ui.stack;
import static com.wf.wflib.ui.api.Ui.text;

/** Credits page of {@link TitleMenu}: {@code assets/wfcore/music_credits.json} of every resource pack. */
final class TitleCredits {
    private static final float ROW = 13;
    private static final float WIDTH = PdaShell.WIDTH - 32;
    private static final float HEIGHT = 170;
    private static final int LINE_MAX = 160;
    private static final TitleCredits INSTANCE = new TitleCredits();
    private static final Subject<TitleCredits> CREDITS = Subject.register("wf_credits", TitleCredits.class, () -> INSTANCE);
    private static final Subject<Line> LINE = Subject.register("wf_credit", Line.class);

    private static List<Line> lines = List.of();
    private static boolean open;

    static {
        Signals.bool(CREDITS, "open", c -> open);
        Signals.items(CREDITS, "lines", c -> lines, LINE);
        Signals.text(LINE, "text", LINE_MAX, Line::text);
        Signals.bool(LINE, "artist", l -> l.kind == Kind.ARTIST);
        Signals.bool(LINE, "track", l -> l.kind == Kind.TRACK);
        Signals.bool(LINE, "link", l -> l.kind == Kind.LINK);
    }

    private enum Kind { ARTIST, TEXT, TRACK, LINK }

    private record Line(Kind kind, String text, String url) {
    }

    private record Entry(String artist, String about, String release, String url, List<String> tracks) {
    }

    private TitleCredits() {
    }

    static boolean isOpen() {
        return open;
    }

    static void open() {
        List<Line> read = new ArrayList<>();
        for (Resource resource : Minecraft.getInstance().getResourceManager().getResourceStack(WFCore.id("music_credits.json"))) {
            try (Reader reader = resource.openAsReader()) {
                for (Entry entry : new Gson().fromJson(reader, new TypeToken<List<Entry>>() { })) {
                    add(read, entry);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
        lines = read;
        open = true;
    }

    static void close() {
        open = false;
    }

    private static void add(List<Line> out, Entry entry) {
        if (!out.isEmpty()) {
            out.add(new Line(Kind.TEXT, "", ""));
        }
        out.add(new Line(Kind.ARTIST, entry.artist, ""));
        out.add(new Line(Kind.TEXT, entry.about, ""));
        out.add(new Line(Kind.TEXT, entry.release, ""));
        entry.tracks.forEach(track -> out.add(new Line(Kind.TRACK, track, "")));
        out.add(new Line(Kind.LINK, "LISTEN + SUPPORT: " + entry.url.replaceFirst("^https://", ""), entry.url));
    }

    static WidgetDef page() {
        float row = WIDTH - 12;
        WidgetDef line = new Button(item -> WFTitleScreen.defer(() -> ConfirmLinkScreen.confirmLinkNow(
                Minecraft.getInstance().screen, ((Line) item).url)), "wf_credit.link", "0", PdaShell.HOVER, PdaShell.PRESS,
                "0", 0, 0, 0, 0, row, ROW, Point.TOP_LEFT,
                at("wf_credit.track ? 14 : 4", "2", PdaShell.fit("{wf_credit.text}", "wf_credit.artist || wf_credit.link ? "
                        + PdaShell.ACCENT + " : wf_credit.track ? " + PdaShell.TEXT + " : " + PdaShell.DIM, row - 18)));
        return stack(
                at("16", "26", text("MUSIC", PdaShell.DIM)),
                at("16", "38", PdaShell.panel(WIDTH, HEIGHT)),
                at("20", "42", list("wf_credits.lines", ROW, 0, Float.toString(WIDTH - 8), Float.toString(HEIGHT - 8),
                        PdaShell.EDGE, line)),
                at("16", "214", button(60, 18, PdaShell.PANEL, PdaShell.HOVER, PdaShell.EDGE,
                        item -> WFTitleScreen.defer(TitleCredits::close), text("BACK", PdaShell.TEXT))));
    }
}
