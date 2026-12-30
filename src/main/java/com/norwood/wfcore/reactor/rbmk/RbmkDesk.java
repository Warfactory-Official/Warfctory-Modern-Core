package com.norwood.wfcore.reactor.rbmk;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.rbmk.client.RbmkDeskPainter;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.screen.viewport.GuiContext;
import brachy.modularui.value.sync.GenericSyncValue;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widget.Widget;
import brachy.modularui.widgets.ButtonWidget;

/** The reactor's own window: map of the core, dials, levers of the rod groups, AZ-5. */
public final class RbmkDesk {

    public static final int WIDTH = 316, HEIGHT = 204, MAP_X = 8, MAP_Y = 20, MAP = 135, RIGHT = 158, LEVER_Y = 104, LEVER = 19, AZ5_X = 283, AZ5_Y = 122;
    public static final String[] VIEWS = { "heat", "rods", "fuel", "flux", "xenon" };
    private static final int TILE = 16;
    private static final double STEP = 0.1;
    private static final String KEY = "wfcore.reactor.rbmk.desk.";
    private static final String[] COLUMNS = { "", "blank", "fuel_channel", "steam_channel", "control_rod", "auto_rod", "moderator", "reflector", "absorber", "cooler",
            "irradiation_channel" };

    private RbmkDesk() {}

    /** Pixels a column of {@code shape} takes on the map. */
    public static int tile(RbmkShape shape) {
        return Math.min(TILE, MAP / Math.max(shape.wide, shape.deep));
    }

    /** Left edge of column {@code x}: the map is seen from the controller. */
    public static int left(RbmkShape shape, int x) {
        return MAP_X + 4 + (MAP - tile(shape) * shape.wide) / 2 + (shape.wide - 1 - x) * tile(shape);
    }

    public static int top(RbmkShape shape, int z) {
        return MAP_Y + 4 + (MAP - tile(shape) * shape.deep) / 2 + (shape.deep - 1 - z) * tile(shape);
    }

    static ParentWidget<?> build(RbmkMachine reactor, PanelSyncManager sync) {
        GenericSyncValue<RegistryFriendlyByteBuf, CompoundTag> value = GenericSyncValue
                .<RegistryFriendlyByteBuf, CompoundTag>builder(CompoundTag.class)
                .getter(reactor::desk).setter(data -> {})
                .serializer((buf, data) -> buf.writeNbt(data)).deserializer(buf -> buf.readNbt())
                .equalsDefault().copyImmutable().build();
        sync.syncValue("desk", 0, value);
        Supplier<CompoundTag> data = value::getValue;
        int[] view = { 0 };

        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> RbmkDeskPainter.paint(ctx.getGraphics(), x, y, reactor, data.get(), view[0]));
        RbmkShape shape = reactor.shape();
        for (int z = 0; z < shape.deep; z++) {
            for (int x = 0; x < shape.wide; x++) {
                if (shape.column(x, z)) desk.child(column(reactor, sync, data, z * RbmkSim.WIDTH + x).size(tile(shape)).pos(left(shape, x), top(shape, z)));
            }
        }
        for (int i = 0; i < VIEWS.length; i++) {
            int which = i;
            ButtonWidget<?> tab = new ButtonWidget<>().size(30, 13).pos(RIGHT + 30 * i, 5).onMousePressed((ctx, mouse) -> {
                view[0] = which;
                return true;
            });
            desk.child(paint(tab, (ctx, hovered) -> RbmkDeskPainter.button(ctx.getGraphics(), 30, 13,
                    Component.translatable(KEY + VIEWS[which]), view[0] == which, hovered)));
        }
        for (int g = 0; g < RbmkSim.GROUPS; g++) {
            int group = g, x = RIGHT + LEVER * g;
            desk.child(paint(press(reactor, sync, "up" + g, machine -> machine.moveGroup(group, STEP)).size(LEVER - 2, 10).pos(x, LEVER_Y),
                    (ctx, hovered) -> RbmkDeskPainter.button(ctx.getGraphics(), LEVER - 2, 10, Component.literal("+"), false, hovered)));
            desk.child(paint(press(reactor, sync, "down" + g, machine -> machine.moveGroup(group, -STEP)).size(LEVER - 2, 10).pos(x, LEVER_Y + 38),
                    (ctx, hovered) -> RbmkDeskPainter.button(ctx.getGraphics(), LEVER - 2, 10, Component.literal("-"), false, hovered)));
        }
        desk.child(paint(press(reactor, sync, "az5", RbmkMachine::hitScram).size(36, 36).pos(AZ5_X - 18, AZ5_Y - 18), (ctx, hovered) ->
                RbmkDeskPainter.az5(ctx.getGraphics(), data.get().getBoolean("on"), hovered)).tooltipDynamic(tip -> tip.addLine(Text.lang(KEY + (data.get().getBoolean("on") ? "az5_press" : "az5_pull"))))
                .tooltipAutoUpdate(true));
        desk.child(paint(press(reactor, sync, "grade", RbmkMachine::cycleGrade).size(50, 12).pos(AZ5_X - 25, 152), (ctx, hovered) ->
                RbmkDeskPainter.button(ctx.getGraphics(), 50, 12, Component.translatable(KEY + "grade" + data.get().getInt("grade")), false, hovered))
                .tooltipDynamic(tip -> tip.addLine(Text.lang(KEY + "grade"))));
        return desk;
    }

    /** {@code how} paints from the button's corner. Never a client type in its place: servers build this window too. */
    private static ButtonWidget<?> paint(ButtonWidget<?> button, BiConsumer<GuiContext, Boolean> how) {
        button.background((ctx, x, y, w, h, theme) -> {
            ctx.getGraphics().pose().pushPose();
            ctx.getGraphics().pose().translate(x, y, 0);
            how.accept(ctx, button.isHovering());
            ctx.getGraphics().pose().popPose();
        });
        return button;
    }

    private static ButtonWidget<?> press(RbmkMachine reactor, PanelSyncManager sync, String key, Consumer<RbmkMachine> action) {
        sync.syncValue("desk_" + key, 0, new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (!reactor.isRemote()) action.accept(reactor);
        }));
        return new ButtonWidget<>().disableHoverThemeBackground(true).syncHandler("desk_" + key, 0);
    }

    private static Widget<?> column(RbmkMachine reactor, PanelSyncManager sync, Supplier<CompoundTag> data, int i) {
        Widget<?> cell = reactor.columnType(i) == RbmkSim.CONTROL ? press(reactor, sync, "rod" + i, machine -> machine.cycleGroup(i)) : new ParentWidget<>();
        cell.background((ctx, x, y, w, h, theme) -> {
            if (cell.isHovering()) ctx.getGraphics().fill(x, y, x + w - 1, y + h - 1, 0x60FFFFFF);
        });
        cell.tooltipDynamic(tip -> {
            int type = reactor.columnType(i);
            tip.addLine(Text.lang("block.wfcore.rbmk_" + COLUMNS[type]));
            tip.addLine(Text.of(Component.translatable(KEY + "tip.heat", reactor.heat(i))));
            if (type == RbmkSim.CONTROL || type == RbmkSim.AUTO) tip.addLine(Text.of(Component.translatable(KEY + "tip.rod", Math.round(100 * reactor.level(i)))));
            if (type == RbmkSim.CONTROL) tip.addLine(Text.lang(KEY + "tip.group"));
            if (type == RbmkSim.IRRADIATION) tip.addLine(Text.of(Component.translatable(KEY + "tip.irradiated", Math.round(100 * reactor.level(i)))));
            if (type != RbmkSim.FUEL) return;
            ItemStack rod = new ItemStack(reactor.shownRod(i));
            if (rod.isEmpty()) {
                tip.addLine(Text.lang("wfcore.screen.zirnox.channel_empty"));
                return;
            }
            tip.addLine(Text.of(rod.getHoverName()));
            byte share = reactor.shownShare(i);
            if (share == RodHost.SPENT) {
                tip.addLine(Text.lang("wfcore.screen.zirnox.channel_spent"));
                return;
            }
            tip.addLine(Text.of(Component.translatable("wfcore.screen.zirnox.channel_left", Math.round(100 * RodHost.left(share)))));
            tip.addLine(Text.of(Component.translatable(KEY + "tip.flux", reactor.flux(i))));
            byte[] poison = data.get().getByteArray("poison");
            if (poison.length > i) tip.addLine(Text.of(Component.translatable(KEY + "tip.xenon", poison[i])));
        }).tooltipAutoUpdate(true);
        return cell;
    }
}
