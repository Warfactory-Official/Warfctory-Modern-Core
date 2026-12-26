package com.norwood.wfcore.rack;

import static com.norwood.wfcore.integration.combinedassault.drone.DroneScreen.*;

import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import com.norwood.wfcore.common.compute.WFComputeConfig;
import com.norwood.wfcore.common.data.WFItems;

import brachy.modularui.drawable.Rectangle;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.utils.Alignment;
import brachy.modularui.widget.ParentWidget;

/** Drawn from what the racks sync for their displays. */
final class ServerRackGui {

    private static final String KEY = "wfcore.rack.gui.";
    private static final int W = 380, H = 238, HALF = 180, SIDE = W - 20 - HALF, UPPER = 142;
    private static final int CELL_W = 56, CELL_H = 27;
    private static final int ROW = 30 + UPPER + 4, MEMBER = 14, MEMBERS = (W - 28) / MEMBER;
    static final int COLD = 0xFF6FA8C8, SEAT = 0xFF1B1D1F, EDGE = 0xFF141617;
    /** The gauge's hot end, degrees. */
    private static final double GAUGE = 125;

    private ServerRackGui() {}

    static ModularPanel<?> build(ServerRackMachine rack) {
        boolean remote = rack.isRemote();
        ModularPanel<?> panel = panel("server_rack", rack, W, H);
        panel.child(button(Component.translatable(KEY + "on"), 34, 15, remote, () -> rack.setWorkingEnabled(true),
                () -> rack.getStatus() != ServerRackMachine.Status.OFF).pos(W - 79, 7));
        panel.child(button(Component.translatable(KEY + "off"), 34, 15, remote, () -> rack.setWorkingEnabled(false),
                () -> rack.getStatus() == ServerRackMachine.Status.OFF).pos(W - 43, 7));
        panel.child(button(Component.translatable(KEY + "safety"), 48, 15, remote, () -> rack.setSafe(!rack.isSafe()), rack::isSafe).pos(W - 133, 7));
        panel.child(bays(rack));
        panel.child(state(rack));
        panel.child(row(rack));
        return panel;
    }

    private static ParentWidget<?> bays(ServerRackMachine rack) {
        ParentWidget<?> plate = plate(8, 30, HALF, UPPER);
        plate.child(lang(KEY + "cards", TEXT).pos(6, 5));
        plate.child(text(() -> rack.getOpenShelf() < 0 ? Component.empty() : Component.translatable(KEY + "out", rack.getOpenShelf() + 1), WARN)
                .scale(0.85f).alignment(Alignment.CenterRight).pos(HALF - 116, 5).size(110, 9));
        for (int i = 0; i < RackAim.SHELVES * RackAim.SLOTS; i++) {
            plate.child(bay(rack, i).pos(5 + i % RackAim.SLOTS * (CELL_W + 1), 18 + i / RackAim.SLOTS * (CELL_H + 3)));
        }
        return plate;
    }

    private static ParentWidget<?> bay(ServerRackMachine rack, int slot) {
        Supplier<RackCard> card = () -> rack.getCard(slot);
        return new ParentWidget<>().size(CELL_W, CELL_H)
                .background((ctx, x, y, w, h, theme) -> framed(SEAT, rack.getOpenShelf() == slot / RackAim.SLOTS ? WARN : EDGE)
                        .draw(ctx, x, y, w, h, theme))
                .child(icon(() -> card.get() == null ? ItemStack.EMPTY : WFItems.RACK_CARDS.get(card.get()).asStack()).pos(3, 5))
                .child(text(() -> card.get() == null ? Component.translatable(KEY + "empty")
                        : Component.literal(GTValues.VN[card.get().tier()] + " " + card.get().kind().name()), () -> card.get() == null ? DIM : TEXT)
                        .scale(0.75f).pos(21, 6))
                .child(text(() -> card.get() == null ? Component.empty() : Component.literal(FormattingUtil.formatNumbers(gives(card.get()))),
                        () -> card.get() == null ? DIM : colour(card.get().kind())).scale(0.75f).pos(21, 15));
    }

    static int gives(RackCard card) {
        return switch (card.kind()) {
            case CPU, AI -> card.compute();
            case RAM -> card.memory();
            case FAN -> card.cooling();
        };
    }

    static int colour(RackCard.Kind kind) {
        return switch (kind) {
            case CPU, AI -> OK;
            case RAM -> COLD;
            case FAN -> DIM;
        };
    }

    static int tone(ServerRackMachine.Status status) {
        return switch (status) {
            case OFF, EMPTY -> DIM;
            case NO_POWER, NO_MEMORY, OVERHEATED, CRITICAL -> ERR;
            case HOT, MEMORY_LIMIT -> WARN;
            case IDLE, RUNNING -> OK;
        };
    }

    private static ParentWidget<?> state(ServerRackMachine rack) {
        int w = SIDE, in = w - 12;
        IntSupplier tone = () -> tone(rack.getStatus()), held = () -> limit(rack).equals("hatch") ? WARN : tone.getAsInt();
        ParentWidget<?> glass = glass(12 + HALF, 30, w, UPPER);
        glass.child(lang(KEY + "this", TEXT).pos(6, 6));
        glass.child(text(() -> Component.translatable("wfcore.rack.status." + rack.getStatus().name().toLowerCase(Locale.ROOT)), tone)
                .alignment(Alignment.CenterRight).pos(w - 86, 6).size(80, 9));
        glass.child(text(() -> Component.translatable(KEY + "output", FormattingUtil.formatNumbers(rack.getOutput()),
                FormattingUtil.formatNumbers(rack.getCapacity())), TEXT).pos(6, 20));
        glass.child(bar(in, 6, rack::getLoad, tone).pos(6, 31));
        glass.child(text(() -> Component.translatable(KEY + "temperature", rack.getTemperature()), TEXT).pos(6, 43));
        glass.child(text(() -> Component.translatable(KEY + "full_load", Math.round(settles(rack))),
                () -> settles(rack) >= ServerRackMachine.SLOW_FROM ? ERR : DIM).scale(0.85f).alignment(Alignment.CenterRight).pos(w - 96, 43).size(90, 9));
        glass.child(gauge(rack, in).pos(6, 54));
        line(glass, in, 67, "compute", () -> rack.getTotals().compute(), () -> TEXT);
        line(glass, in, 78, "memory", () -> rack.getTotals().memory(), () -> rack.getTotals().memory() < rack.getTotals().compute() ? WARN : TEXT);
        glass.child(lang(KEY + "power", DIM).scale(0.85f).pos(6, 89));
        glass.child(text(() -> Component.translatable(KEY + "power.value", FormattingUtil.formatNumbers(draw(rack)),
                FormattingUtil.formatNumbers(rack.getTotals().draw(1))), () -> rack.getStatus() == ServerRackMachine.Status.NO_POWER ? ERR : TEXT)
                .scale(0.85f).alignment(Alignment.CenterRight).pos(in - 104, 89).size(110, 9));
        glass.child(text(() -> rack.getStatus() == ServerRackMachine.Status.CRITICAL ? Component.translatable(KEY + "too_hot") :
                Component.translatable(KEY + "limit", Component.translatable(KEY + "limit." + limit(rack))), held).pos(6, 106));
        glass.child(text(() -> Component.translatable(KEY + "help." + limit(rack)), DIM).scale(0.85f).pos(6, 118).size(in, 18));
        return glass;
    }

    private static long draw(ServerRackMachine rack) {
        return switch (rack.getStatus()) {
            case OFF, NO_POWER, OVERHEATED -> 0;
            default -> rack.getTotals().draw(rack.getLoad());
        };
    }

    static double settles(ServerRackMachine rack) {
        ServerRackMachine.Totals totals = rack.getTotals();
        return WFComputeConfig.ambient(rack.getLevel(), rack.getBlockPos()) +
                (totals.compute() == 0 ? 0 : totals.rise((double) totals.output() / totals.compute()));
    }

    static String limit(ServerRackMachine rack) {
        return switch (rack.getStatus()) {
            case OFF -> "off";
            case NO_POWER -> "power";
            case EMPTY -> "cpu";
            case NO_MEMORY, MEMORY_LIMIT -> "ram";
            case OVERHEATED -> "overheated";
            case CRITICAL -> "critical";
            case HOT -> "heat";
            case IDLE -> rack.getRow().stream().anyMatch(ServerRackMachine::isLinked) ? "idle" : "hatch";
            case RUNNING -> rack.getOutput() >= rack.getCapacity() ? "cpu" : "none";
        };
    }

    private static void line(ParentWidget<?> glass, int w, int y, String key, IntSupplier value, IntSupplier colour) {
        glass.child(lang(KEY + key, DIM).scale(0.85f).pos(6, y));
        glass.child(text(() -> Component.translatable(KEY + "cwu", FormattingUtil.formatNumbers(value.getAsInt())), colour)
                .scale(0.85f).alignment(Alignment.CenterRight).pos(w - 74, y).size(80, 9));
    }

    private static ParentWidget<?> gauge(ServerRackMachine rack, int w) {
        return new ParentWidget<>().size(w, 8).background((ctx, x, y, bw, bh, theme) -> {
            int slow = (int) (bw * ServerRackMachine.SLOW_FROM / GAUGE), stop = (int) (bw * ServerRackMachine.SHUT_DOWN / GAUGE);
            int at = (int) Math.clamp(bw * rack.getTemperature() / GAUGE, 0, bw);
            int colour = rack.getTemperature() >= ServerRackMachine.SHUT_DOWN ? ERR : rack.getTemperature() > ServerRackMachine.SLOW_FROM ? WARN : COLD;
            new Rectangle().color(0xFF2A2F31).draw(ctx, x, y, slow, bh, theme);
            new Rectangle().color(0xFF4A3A1C).draw(ctx, x + slow, y, stop - slow, bh, theme);
            new Rectangle().color(0xFF55231D).draw(ctx, x + stop, y, bw - stop, bh, theme);
            if (at > 0) {
                new Rectangle().color(colour).draw(ctx, x, y + 2, at, bh - 4, theme);
            }
        });
    }

    private static ParentWidget<?> row(ServerRackMachine rack) {
        int w = W - 16;
        ParentWidget<?> plate = plate(8, ROW, w, H - 8 - ROW);
        plate.child(text(() -> Component.translatable(KEY + (rack.getRow().size() == 1 ? "alone" : "row"), rack.getRow().size()), TEXT).pos(6, 5));
        plate.child(text(() -> Component.translatable(KEY + "output", FormattingUtil.formatNumbers(sum(rack, false)),
                FormattingUtil.formatNumbers(sum(rack, true))), TEXT).alignment(Alignment.CenterRight).pos(w - 146, 5).size(140, 9));
        plate.child(bar(w - 12, 4, () -> sum(rack, true) == 0 ? 0 : (double) sum(rack, false) / sum(rack, true), () -> OK).pos(6, 16));
        for (int i = 0; i < MEMBERS; i++) {
            plate.child(member(rack, i).pos(6 + i * MEMBER, 24));
        }
        plate.child(text(() -> {
            long hatches = rack.getRow().stream().filter(ServerRackMachine::isLinked).count();
            return Component.translatable(KEY + (hatches == 0 ? "unlinked" : "linked"));
        }, () -> rack.getRow().stream().anyMatch(ServerRackMachine::isLinked) ? DIM : WARN).scale(0.85f).pos(6, 43));
        return plate;
    }

    private static int sum(ServerRackMachine rack, boolean capacity) {
        return rack.getRow().stream().mapToInt(capacity ? ServerRackMachine::getCapacity : ServerRackMachine::getOutput).sum();
    }

    /** A rack of the row, from the left as seen from its front: lit from below by its load, this one ringed. */
    private static ParentWidget<?> member(ServerRackMachine rack, int index) {
        return new ParentWidget<>().size(MEMBER - 2, 16).background((ctx, x, y, w, h, theme) -> {
            List<ServerRackMachine> row = rack.getRow();
            if (index >= row.size()) {
                return;
            }
            ServerRackMachine member = row.get(row.size() - 1 - index);
            int colour = tone(member.getStatus()), lit = Math.round((h - 4) * member.getLoad());
            framed(SEAT, member == rack ? 0xFFFFFFFF : EDGE).draw(ctx, x, y, w, h, theme);
            new Rectangle().color(colour).draw(ctx, x + 2, y + 2, w - 4, 2, theme);
            if (lit > 0) {
                new Rectangle().color(colour & 0xFFFFFF | 0x90000000).draw(ctx, x + 2, y + h - 2 - lit, w - 4, lit, theme);
            }
        });
    }
}
