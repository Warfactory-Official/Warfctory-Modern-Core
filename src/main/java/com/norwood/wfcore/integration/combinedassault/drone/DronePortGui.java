package com.norwood.wfcore.integration.combinedassault.drone;

import static com.norwood.wfcore.integration.combinedassault.drone.DroneScreen.*;

import java.util.function.Supplier;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import com.gregtechceu.gtceu.common.mui.GTGuiTextures;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import brachy.modularui.api.drawable.Text;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.drawable.Rectangle;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.utils.Alignment;
import brachy.modularui.value.sync.GenericSyncValue;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.value.sync.StringSyncValue;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.ListWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.widgets.textfield.TextFieldWidget;

final class DronePortGui {

    private static final String KEY = "wfcore.gui.drone_port.";
    private static final String[] JOBS = {"loiter", "deliver", "strike", "minelay"};
    private static final int BAY_W = 80, BAY_H = 27;

    private DronePortGui() {}

    static ModularPanel<?> build(DronePortMachine port, PanelSyncManager sync) {
        GenericSyncValue<RegistryFriendlyByteBuf, PortView> value = GenericSyncValue
                .<RegistryFriendlyByteBuf, PortView>builder(PortView.class)
                .getter(() -> port.isRemote() ? PortView.EMPTY : port.view()).setter(view -> {})
                .serializer((buf, view) -> view.write(buf)).deserializer(PortView::read)
                .equalsDefault().copyImmutable().build();
        sync.syncValue("view", 0, value);
        Supplier<PortView> view = value::getValue;

        ModularPanel<?> panel = panel("drone_port", port);
        panel.child(text(() -> Component.translatable(KEY + "code", view.get().code()), TEXT)
                .alignment(Alignment.CenterRight).pos(RIGHT, 4).size(RIGHT_W - 4, 21));
        hangar(panel, port, sync, view);
        boolean[] dial = {false};
        StringSyncValue partner = new StringSyncValue(() -> port.partner(), code -> port.partner(code)).allowC2S();
        panel.child(flights(port, view).setEnabledIf(w -> !dial[0]));
        panel.child(contacts(view, partner, dial).setEnabledIf(w -> dial[0]));
        panel.child(trade(port, view, partner, dial));
        settings(panel, port, view);
        panel.child(note(TOP + 211, RIGHT_W - 12, () -> view.get().tone(), () -> view.get().title(), () -> view.get().help()));
        return panel;
    }

    private static void hangar(ModularPanel<?> panel, DronePortMachine port, PanelSyncManager sync, Supplier<PortView> view) {
        panel.child(plate(LEFT, TOP - 2, LEFT_W, 13));
        panel.child(text(() -> Component.translatable(KEY + "hangar", view.get().drones(), view.get().ready()), TEXT)
                .pos(LEFT + 4, TOP + 1));
        sync.registerSlotGroup("hangar", DroneBaseMachine.HANGAR);
        for (int i = 0; i < DroneBaseMachine.HANGAR; i++) {
            int bay = i;
            panel.child(plate(LEFT + i % 2 * (BAY_W + 2), TOP + 13 + i / 2 * (BAY_H + 2), BAY_W, BAY_H)
                    .child(new ItemSlot().slot(new ModularSlot(port.hangar.storage, i).slotGroup("hangar"))
                            .background(GTGuiTextures.SLOT).pos(4, 4))
                    .child(text(() -> Component.translatable(KEY + "bay." + bay(port, view.get(), bay)),
                            () -> switch (bay(port, view.get(), bay)) {
                                case "ready" -> OK;
                                case "out" -> WARN;
                                case "flat" -> ERR;
                                default -> DIM;
                            }).pos(26, 9)));
        }
        int y = TOP + 13 + 4 * (BAY_H + 2) + 2;
        panel.child(plate(LEFT, y - 2, LEFT_W, 22));
        panel.child(text(() -> Component.translatable(KEY + "charge", FormattingUtil.formatNumbers(view.get().stored()),
                FormattingUtil.formatNumbers(DroneBaseMachine.CAPACITY)), TEXT).pos(LEFT + 4, y + 1));
        panel.child(bar(LEFT_W - 8, 5, () -> (double) view.get().stored() / DroneBaseMachine.CAPACITY,
                () -> view.get().ready() == 0 && view.get().drones() > 0 ? ERR : OK).pos(LEFT + 4, y + 12));
    }

    /** Drones out have left their slot: they stand in for the first empty bays. */
    private static String bay(DronePortMachine port, PortView view, int bay) {
        int before = 0, empty = 0;
        for (int i = 0; i < bay; i++) {
            int count = port.hangar.getStackInSlot(i).getCount();
            before += count;
            empty += count == 0 ? 1 : 0;
        }
        return !port.hangar.getStackInSlot(bay).isEmpty() ? before < view.ready() ? "ready" : "flat"
                : empty < view.flights().size() ? "out" : "empty";
    }

    private static ParentWidget<?> flights(DronePortMachine port, Supplier<PortView> view) {
        ParentWidget<?> glass = glass(RIGHT, TOP, RIGHT_W, 102);
        glass.child(lang(KEY + "flights", TEXT).pos(6, 7));
        glass.child(button(Component.translatable(KEY + "recall"), 60, 14, port.isRemote(), port::recall)
                .pos(RIGHT_W - 66, 4).setEnabledIf(w -> !view.get().flights().isEmpty()));
        ListWidget<IWidget, ?> list = new ListWidget<>();
        list.pos(6, 21).size(RIGHT_W - 12, 50).collapseDisabledChildren();
        for (int i = 0; i < PortView.FLIGHTS; i++) {
            int row = i;
            Supplier<PortView.Flight> flight = () -> row < view.get().flights().size() ? view.get().flights().get(row)
                    : new PortView.Flight(Component.empty(), -1, -1);
            list.child(new ParentWidget<>().size(RIGHT_W - 18, 17).setEnabledIf(w -> row < view.get().flights().size())
                    .child(text(() -> flight.get().name(), TEXT).pos(0, 1))
                    .child(text(() -> flight.get().distance() < 0 ? Component.translatable(KEY + "untracked")
                            : Component.translatable(KEY + "distance", flight.get().distance()), DIM)
                            .alignment(Alignment.CenterRight).pos(RIGHT_W - 98, 1).size(80, 9))
                    .child(bar(RIGHT_W - 18, 3, () -> flight.get().percent() / 100.0, () -> WARN).pos(0, 11)
                            .setEnabledIf(w -> flight.get().percent() >= 0)));
        }
        glass.child(list);
        glass.child(lang(KEY + "none_out", DIM).pos(6, 24).setEnabledIf(w -> view.get().flights().isEmpty()));
        int w = (RIGHT_W - 12 - 6) / 4;
        for (int i = 0; i < JOBS.length; i++) {
            int job = i;
            glass.child(new ParentWidget<>().pos(6 + i * (w + 2), 73).size(w, 23)
                    .background((ctx, x, y, bw, bh, theme) -> framed(0, view.get().jobs().get(job) == PortView.READY ? 0xFF3F6B47 : 0xFF33393B)
                            .draw(ctx, x, y, bw, bh, theme))
                    .child(lang(KEY + "kind." + JOBS[i], TEXT)
                            .color(() -> view.get().jobs().get(job) == PortView.READY ? OK : DIM).pos(4, 3))
                    .child(text(() -> Component.translatable(KEY + "why." + (view.get().jobs().get(job) == PortView.NO_LOAD
                            ? JOBS[job] : view.get().jobs().get(job))), DIM).scale(0.85f).pos(4, 13)));
        }
        return glass;
    }

    private static ParentWidget<?> contacts(Supplier<PortView> view, StringSyncValue partner, boolean[] dial) {
        ParentWidget<?> glass = glass(RIGHT, TOP, RIGHT_W, 102);
        glass.child(lang(KEY + "dial.title", TEXT).pos(6, 7));
        ListWidget<IWidget, ?> list = new ListWidget<>();
        list.pos(6, 21).size(RIGHT_W - 12, 76).collapseDisabledChildren();
        for (int i = 0; i < PortView.CONTACTS; i++) {
            int row = i;
            Supplier<PortView.Contact> contact = () -> row < view.get().contacts().size() ? view.get().contacts().get(row)
                    : new PortView.Contact("", "", 0, false);
            ButtonWidget<?> button = new ButtonWidget<>();
            button.size(RIGHT_W - 18, 18).setEnabledIf(w -> row < view.get().contacts().size());
            button.background((ctx, x, y, w, h, theme) -> {
                framed(button.isHovering() ? 0xFF3A4346 : 0xFF23292B, 0xFF33393B).draw(ctx, x, y, w, h, theme);
                new Rectangle().color(0xFF000000 | contact.get().color()).draw(ctx, x + 1, y + 1, 3, h - 2, theme);
            }).overlay((ctx, x, y, w, h, theme) -> {
                line(contact, true).draw(ctx, x + 9, y, w - 12, h, theme);
                line(contact, false).draw(ctx, x + 9, y, w - 14, h, theme);
            });
            button.onMousePressed((ctx, mouse) -> {
                partner.setStringValue(contact.get().code(), true, true);
                dial[0] = false;
                return true;
            });
            list.child(button);
        }
        glass.child(list);
        glass.child(lang(KEY + "dial.none", DIM).pos(6, 24).setEnabledIf(w -> view.get().contacts().isEmpty()));
        return glass;
    }

    private static Text line(Supplier<PortView.Contact> contact, boolean name) {
        return name ? Text.of(contact.get().own() ? Component.translatable(KEY + "dial.own", contact.get().faction())
                : Component.literal(contact.get().faction())).color(TEXT).alignment(Alignment.CenterLeft)
                : Text.of(Component.literal(contact.get().code())).color(DIM).alignment(Alignment.CenterRight);
    }

    private static IWidget trade(DronePortMachine port, Supplier<PortView> view, StringSyncValue code, boolean[] dial) {
        boolean remote = port.isRemote();
        ParentWidget<?> glass = glass(RIGHT, TOP + 105, RIGHT_W, 83);
        glass.child(lang(KEY + "trade", TEXT).pos(6, 7));
        ButtonWidget<?> contacts = button(Component.translatable(KEY + "dial"), 62, 14, () -> dial[0]);
        contacts.onMousePressed((ctx, mouse) -> {
            dial[0] = !dial[0];
            return true;
        });
        glass.child(contacts.pos(66, 4));
        glass.child(button(Component.translatable(KEY + "one_way"), 54, 14, remote, () -> port.swap(false), () -> !view.get().swap())
                .pos(RIGHT_W - 118, 4));
        glass.child(button(Component.translatable(KEY + "swap"), 56, 14, remote, () -> port.swap(true), () -> view.get().swap())
                .pos(RIGHT_W - 62, 4));
        glass.child(text(() -> Component.translatable(KEY + (view.get().swap() ? "swap.help" : "one_way.help")), DIM).pos(6, 22));
        for (int i = 0; i < PortView.GOODS; i++) {
            int slot = i;
            Supplier<ItemStack> goods = () -> slot < view.get().goods().size() ? view.get().goods().get(slot).stack() : ItemStack.EMPTY;
            glass.child(new ParentWidget<>().pos(6 + i * 18, 35).size(18).background(GTGuiTextures.SLOT)
                    .child(icon(goods).pos(1, 1)));
        }
        glass.child(lang(KEY + "to", TEXT).pos(101, 40));
        TextFieldWidget partner = new TextFieldWidget();
        partner.pos(114, 36).size(92, 16).setMaxLength(24);
        partner.value(code);
        glass.child(partner);
        glass.child(button(Component.translatable(KEY + "send"), RIGHT_W - 216, 16, remote, port::trade, () -> true).pos(210, 36));
        glass.child(lang(KEY + "accepts", TEXT).pos(6, 65));
        glass.child(button(Component.empty(), 88, 16, remote, port::nextAccepted)
                .overlay(Text.dynamic(() -> view.get().accepted() == 0
                        ? Component.translatable(KEY + "nobody") : Component.literal(view.get().accepts())))
                .pos(74, 61).tooltipDynamic(tip -> tip.addLine(Text.of(
                        Component.translatable(KEY + "accepts.next", view.get().accepted())))).tooltipAutoUpdate(true));
        glass.child(button(Component.translatable(KEY + "remove"), 46, 16, remote, port::revoke).pos(165, 61));
        glass.child(button(Component.translatable(KEY + "add"), RIGHT_W - 220, 16, remote, port::accept).pos(214, 61)
                .tooltip(tip -> tip.addLine(Text.lang(KEY + "add.help"))));
        return glass;
    }

    private static void settings(ModularPanel<?> panel, DronePortMachine port, Supplier<PortView> view) {
        boolean remote = port.isRemote();
        int y = TOP + 191;
        panel.child(plate(RIGHT, y, RIGHT_W, 16));
        panel.child(lang(KEY + "flight", TEXT).pos(RIGHT + 6, y + 4));
        panel.child(button(Component.literal("-"), 16, 16, remote, () -> port.flight(-1)).pos(RIGHT + 92, y));
        panel.child(text(() -> Component.literal(Integer.toString(view.get().flight())), TEXT)
                .alignment(Alignment.Center).pos(RIGHT + 109, y).size(14, 16));
        panel.child(button(Component.literal("+"), 16, 16, remote, () -> port.flight(1)).pos(RIGHT + 124, y));
        panel.child(lang(KEY + "altitude", TEXT).pos(RIGHT + 158, y + 4));
        panel.child(button(Component.literal("-"), 16, 16, remote, () -> port.altitude(-10)).pos(RIGHT + 196, y));
        panel.child(text(() -> Component.literal(Integer.toString(view.get().altitude())), TEXT)
                .alignment(Alignment.Center).pos(RIGHT + 213, y).size(22, 16));
        panel.child(button(Component.literal("+"), 16, 16, remote, () -> port.altitude(10)).pos(RIGHT + 236, y));
    }
}
