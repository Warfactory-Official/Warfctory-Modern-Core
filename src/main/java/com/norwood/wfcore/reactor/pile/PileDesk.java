package com.norwood.wfcore.reactor.pile;

import com.norwood.wfcore.reactor.client.DeskPaint;
import com.norwood.wfcore.reactor.pile.client.PileDeskPainter;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;

import java.util.function.Consumer;
import java.util.function.Supplier;

/** The pile's window: its front with the channels, the rods of the chosen one, gauges, lamps, rod drive and SCRAM. */
public final class PileDesk {

    public static final int WIDTH = 316, HEIGHT = 212;
    public static final int MAP_X = 9, MAP_Y = 22, MAP = 129, RAIL_X = 10, RAIL_Y = 169, SLOT = 18, RAIL = 127, TITLE_Y = 155, LEFT_WIDTH = 129;
    public static final int HEAT_X = 172, AIR_X = 230, BIG_Y = 34, FLUX_X = 201, SMALL_Y = 92, LAMP_X = 145, LAMP_Y = 136,
            LAMP_WIDTH = 55, LAMP_STEP_X = 57, LAMP_STEP_Y = 19;
    public static final int ROD_X = 263, ROD_Y = 21, ROD_HEIGHT = 82, SCRAM_X = 266, SCRAM_Y = 143, SCRAM = 40, MESSAGE_Y = 195;
    static final int HOT = 600;
    private static final int[] STEPS = { -10, -1, 1, 10 };
    private static final String KEY = "wfcore.reactor.pile.desk.";

    private PileDesk() {}

    /** Edge of a block on the map. */
    public static int tile(PileShape shape) {
        return MAP / Math.max(shape.wide, shape.high);
    }

    /** Left edge of a place of the front, seen from the controller's side. */
    public static int left(PileShape shape, int x) {
        return MAP_X + (MAP - shape.wide * tile(shape)) / 2 + (shape.wide - 1 - x) * tile(shape);
    }

    public static int top(PileShape shape, int y) {
        return MAP_Y + (MAP - shape.high * tile(shape)) / 2 + (shape.high - 1 - y) * tile(shape);
    }

    /** Letter from the left, number from the ground. */
    public static String name(PileShape shape, int channel) {
        return (char) ('A' + shape.wide - 2 - shape.channelX(channel)) + Integer.toString(shape.channelY(channel));
    }

    /** Edge of a rod's place in the row under the map. */
    public static int slot(PileShape shape) {
        return Math.min(SLOT, RAIL / shape.deep);
    }

    static ParentWidget<?> build(PileMachine pile, PanelSyncManager sync) {
        int[] chosen = { pile.shape().channels() / 2 };
        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> PileDeskPainter.paint(ctx.getGraphics(), x, y, pile, chosen(pile, chosen)));
        ParentWidget<?> live = new ParentWidget<>().size(WIDTH, HEIGHT);
        channels(live, pile, chosen);
        gauges(live, pile);
        for (int i = 0; i < STEPS.length; i++) {
            int step = STEPS[i];
            ButtonWidget<?> button = press(pile, sync, "rods" + i, machine -> machine.moveRods(step));
            Component text = Component.literal((step > 0 ? "+" : "") + step);
            live.child(button.size(27, 17).pos(ROD_X + 19, ROD_Y + 21 * i)
                    .background((ctx, x, y, w, h, theme) -> DeskPaint.button(ctx.getGraphics(), x, y, w, h, text, 0, button.isHovering()))
                    .tooltipDynamic(tip -> tip.addLine(Text.of(Component.translatable(KEY + (step < 0 ? "tip.out" : "tip.in"), Math.abs(step))))));
        }
        ButtonWidget<?> scram = press(pile, sync, "scram", PileMachine::hitScram);
        live.child(scram.size(SCRAM).pos(SCRAM_X, SCRAM_Y)
                .background((ctx, x, y, w, h, theme) -> PileDeskPainter.scram(ctx.getGraphics(), x, y, pile.isWorkingEnabled(), scram.isHovering()))
                .tooltipDynamic(tip -> tip.addLine(Text.lang(KEY + (pile.isWorkingEnabled() ? "tip.scram" : "tip.start"))))
                .tooltipAutoUpdate(true));
        return desk.child(live.setEnabledIf(widget -> pile.isFormed()));
    }

    /** The pile may be rebuilt smaller while its window is open. */
    private static int chosen(PileMachine pile, int[] chosen) {
        return Math.min(chosen[0], pile.shape().channels() - 1);
    }

    private static int under(int mouse, int from, int tile, int count) {
        int index = Math.floorDiv(mouse - from, tile);
        return index < count ? index : -1;
    }

    private static void channels(ParentWidget<?> desk, PileMachine pile, int[] chosen) {
        int[] pointed = { -1 };
        ButtonWidget<?> map = new ButtonWidget<>().disableHoverThemeBackground(true).onMousePressed((ctx, mouse) -> {
            if (pointed[0] < 0) return false;
            chosen[0] = pointed[0];
            return true;
        });
        desk.child(map.size(MAP).pos(MAP_X, MAP_Y).background((ctx, x, y, w, h, theme) -> {
            PileShape shape = pile.shape();
            int tile = tile(shape), column = under(ctx.getMouseX() - x + MAP_X, left(shape, shape.wide - 1), tile, shape.wide),
                    row = under(ctx.getMouseY() - y + MAP_Y, top(shape, shape.high - 1), tile, shape.high);
            pointed[0] = map.isHovering() && column >= 0 && row >= 0 ? shape.channelAt(shape.wide - 1 - column, shape.high - 1 - row) : -1;
            PileDeskPainter.map(ctx.getGraphics(), x - MAP_X, y - MAP_Y, pile, chosen(pile, chosen), pointed[0]);
        }).tooltipDynamic(tip -> {
            int channel = pointed[0];
            String text = channel < 0 ? KEY + "tip.map" : KEY + "tip.channel";
            Component line = channel < 0 ? Component.translatable(text) :
                    Component.translatable(text, name(pile.shape(), channel), pile.getChannelHeat(channel), "%.1f".formatted(pile.getChannelFlux(channel) / 10.0));
            for (String each : line.getString().split("\n")) tip.addLine(Text.of(Component.literal(each)));
        }).tooltipAutoUpdate(true));
        for (int i = 0; i < pile.shape().deep; i++) {
            int place = i, edge = slot(pile.shape());
            desk.child(gauge(RAIL_X + edge * i, RAIL_Y, edge, SLOT + 4, () -> {
                var item = BuiltInRegistries.ITEM.byId(pile.slotItem(chosen(pile, chosen) * pile.shape().deep + place));
                return item == Items.AIR ? Component.translatable(KEY + "tip.empty") :
                        Component.translatable(KEY + "tip.rod", item.getDescription(), pile.slotWear(chosen(pile, chosen) * pile.shape().deep + place));
            }));
        }
    }

    private static void gauges(ParentWidget<?> desk, PileMachine pile) {
        desk.child(gauge(HEAT_X - 26, BIG_Y - 26, 52, 68, () -> Component.translatable(KEY + "tip.heat", pile.readout(PileMachine.HEAT))));
        desk.child(gauge(AIR_X - 26, BIG_Y - 26, 52, 68, () -> Component.translatable(KEY + "tip.air", pile.readout(PileMachine.AIR))));
        desk.child(gauge(FLUX_X - 19, SMALL_Y - 18, 38, 51, () -> Component.translatable(KEY + "tip.flux", pile.readout(PileMachine.FLUX))));
        desk.child(gauge(ROD_X, ROD_Y, 16, ROD_HEIGHT, () -> Component.translatable(KEY + "tip.rods", 100 - pile.getRodPermille() / 10,
                100 - pile.readout(PileMachine.TARGET))));
        desk.child(gauge(LAMP_X, LAMP_Y, LAMP_STEP_X + LAMP_WIDTH, 3 * LAMP_STEP_Y, () -> PileDeskPainter.message(pile)));
    }

    private static ParentWidget<?> gauge(int x, int y, int width, int height, Supplier<Component> tip) {
        return new ParentWidget<>().size(width, height).pos(x, y).tooltipDynamic(lines -> {
            for (String line : tip.get().getString().split("\n")) lines.addLine(Text.of(Component.literal(line)));
        }).tooltipAutoUpdate(true);
    }

    private static ButtonWidget<?> press(PileMachine pile, PanelSyncManager sync, String key, Consumer<PileMachine> action) {
        sync.syncValue("desk_" + key, 0, new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (!pile.isRemote()) action.accept(pile);
        }));
        return new ButtonWidget<>().disableHoverThemeBackground(true).syncHandler("desk_" + key, 0);
    }
}
