package com.norwood.wfcore.integration.combinedassault.drone;

import static com.norwood.wfcore.integration.combinedassault.drone.DroneScreen.*;

import java.util.function.LongConsumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import com.gregtechceu.gtceu.common.mui.GTGuiTextures;
import com.gregtechceu.gtceu.utils.FormattingUtil;
import brachy.modularui.api.drawable.Text;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.utils.Alignment;
import brachy.modularui.value.sync.GenericSyncValue;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;

final class ConstructionDepotGui {

    private static final String KEY = "wfcore.gui.construction_depot.";
    private static final int COORD = 30_000_000;

    private ConstructionDepotGui() {}

    static ModularPanel<?> build(ConstructionDepotMachine depot, PosGuiData data, PanelSyncManager sync) {
        GenericSyncValue<RegistryFriendlyByteBuf, DepotView> value = GenericSyncValue
                .<RegistryFriendlyByteBuf, DepotView>builder(DepotView.class)
                .getter(() -> depot.isRemote() ? DepotView.EMPTY : depot.view()).setter(view -> {})
                .serializer((buf, view) -> view.write(buf)).deserializer(DepotView::read)
                .equalsDefault().copyImmutable().build();
        GenericSyncValue<RegistryFriendlyByteBuf, BlueprintSketch> shape = GenericSyncValue
                .<RegistryFriendlyByteBuf, BlueprintSketch>builder(BlueprintSketch.class)
                .getter(() -> depot.isRemote() ? BlueprintSketch.EMPTY : depot.sketch()).setter(sketch -> {})
                .serializer((buf, sketch) -> sketch.write(buf)).deserializer(BlueprintSketch::read)
                .equals((a, b) -> a == b).copyImmutable().build();
        sync.syncValue("view", 0, value);
        sync.syncValue("sketch", 0, shape);
        Supplier<DepotView> view = value::getValue;
        boolean remote = depot.isRemote();

        ModularPanel<?> panel = panel("construction_depot", depot);
        sync.registerSlotGroup("hangar", DroneBaseMachine.HANGAR);
        for (int i = 0; i < DroneBaseMachine.HANGAR; i++) {
            panel.child(new ItemSlot().slot(new ModularSlot(depot.hangar.storage, i).slotGroup("hangar"))
                    .background(GTGuiTextures.SLOT).pos(WIDTH - 151 + 18 * i, 5));
        }
        panel.child(text(() -> Component.translatable(KEY + "drones", view.get().drones(), view.get().out()), TEXT)
                .alignment(Alignment.CenterRight).pos(WIDTH - 256, 4).size(100, 21));

        panel.child(new ParentWidget<>().pos(LEFT, TOP).size(LEFT_W, 98)
                .background(remote ? new SketchDrawable(shape::getValue, () -> view.get().salvage() ? 0 : view.get().turn(),
                        () -> view.get().busy() && !view.get().clearing() ? view.get().progress() : view.get().clearing() ? 1 - view.get().progress() : 1)
                        : brachy.modularui.api.drawable.IDrawable.EMPTY)
                .child(text(() -> Component.literal(fit(view.get().salvage() ? Component.translatable(KEY + "area")
                        : view.get().title().isEmpty() ? Component.translatable(KEY + "no_blueprint")
                                : Component.literal(view.get().title()), LEFT_W - 12)), 0xFFFFFFFF).pos(6, 5))
                .child(text(() -> view.get().size().getY() == 0 ? Component.empty() : Component.translatable(
                        view.get().salvage() ? KEY + "size" : KEY + "size.blocks", view.get().size().getX(), view.get().size().getY(),
                        view.get().size().getZ(), FormattingUtil.formatNumbers(view.get().blocks())), 0xFFDBE6F3).pos(6, 85)));
        int y = TOP + 101;
        panel.child(button(Component.literal("<"), 17, 16, remote, () -> depot.next(-1)).pos(LEFT, y).setEnabledIf(w -> !view.get().salvage()));
        panel.child(button(Component.translatable(KEY + "insert"), 72, 16, remote, () -> depot.insert(data.getPlayer())).pos(LEFT + 19, y).setEnabledIf(w -> !view.get().salvage()));
        panel.child(button(Component.translatable(KEY + "turn"), 50, 16, remote, depot::turn).pos(LEFT + 93, y).setEnabledIf(w -> !view.get().salvage()));
        panel.child(button(Component.literal(">"), 17, 16, remote, () -> depot.next(1)).pos(LEFT + 145, y).setEnabledIf(w -> !view.get().salvage()));
        sync.registerSlotGroup("upgrade", 1);
        panel.child(plate(LEFT, y + 19, LEFT_W, 24)
                .child(new ItemSlot().slot(new ModularSlot(depot.upgrade.storage, 0).slotGroup("upgrade")).background(GTGuiTextures.SLOT).pos(3, 3)
                        .tooltip(tip -> tip.addLine(Text.lang(KEY + "upgrade"))))
                .child(lang(KEY + "upgrade.name", TEXT).pos(25, 3))
                .child(lang(KEY + "upgrade.does", DIM).scale(0.8f).pos(25, 13)));
        panel.child(plate(LEFT, y + 46, LEFT_W, 15)
                .child(text(() -> Component.translatable("wfcore.gui.drone_port.charge", FormattingUtil.formatNumbers(view.get().stored()),
                        FormattingUtil.formatNumbers(DroneBaseMachine.CAPACITY)), TEXT).scale(0.85f).pos(4, 2))
                .child(bar(LEFT_W - 2, 3, () -> (double) view.get().stored() / DroneBaseMachine.CAPACITY,
                        () -> view.get().ready() == 0 && view.get().drones() > 0 ? ERR : OK).pos(1, 11)));

        int half = RIGHT_W / 2 - 1;
        panel.child(button(Component.translatable(KEY + "build"), half, 16, remote, () -> depot.salvage(false),
                () -> !view.get().salvage()).pos(RIGHT, TOP));
        panel.child(button(Component.translatable(KEY + "salvage"), half, 16, remote, () -> depot.salvage(true),
                () -> view.get().salvage()).pos(RIGHT + half + 2, TOP));
        panel.child(progress(view));
        panel.child(materials(view));
        panel.child(site(depot, data, view));
        panel.child(note(TOP + 206, RIGHT_W - 76, () -> view.get().tone(), () -> view.get().head(), () -> view.get().help())
                .child(button(Component.translatable(KEY + "cancel"), 58, 18, remote, depot::cancel).pos(RIGHT_W - 64, 8)
                        .setEnabledIf(w -> view.get().busy()))
                .child(button(Component.translatable(KEY + "build"), 58, 18, remote, depot::build, () -> true).pos(RIGHT_W - 64, 8)
                        .setEnabledIf(w -> !view.get().busy() && !view.get().salvage()))
                .child(button(Component.translatable(KEY + "salvage"), 58, 18, remote, depot::salvage, () -> true).pos(RIGHT_W - 64, 8)
                        .setEnabledIf(w -> !view.get().busy() && view.get().salvage())));
        return panel;
    }

    private static IWidget progress(Supplier<DepotView> view) {
        ParentWidget<?> glass = glass(RIGHT, TOP + 19, RIGHT_W, 40);
        glass.child(text(() -> Component.translatable(KEY + (!view.get().busy() ? "idle" : view.get().clearing() ? "clearing" : "building")), TEXT).pos(6, 6));
        glass.child(text(() -> Component.literal((int) (100 * view.get().progress()) + "%"), () -> view.get().tone() == 3 ? WARN : OK)
                .alignment(Alignment.CenterRight).pos(RIGHT_W - 56, 6).size(50, 9).setEnabledIf(w -> view.get().busy()));
        glass.child(bar(RIGHT_W - 12, 6, () -> view.get().progress(), () -> view.get().tone() == 3 ? WARN : OK).pos(6, 18));
        glass.child(text(() -> Component.translatable(KEY + "blocks", FormattingUtil.formatNumbers(view.get().done()),
                FormattingUtil.formatNumbers(view.get().total())), TEXT).scale(0.9f).pos(6, 27).setEnabledIf(w -> view.get().busy()));
        glass.child(text(() -> Component.translatable(KEY + "fitting", view.get().fitted(), view.get().fittings()), DIM).scale(0.9f)
                .alignment(Alignment.CenterRight).pos(RIGHT_W - 146, 27).size(140, 9).setEnabledIf(w -> view.get().fittings() > 0));
        return glass;
    }

    private static IWidget materials(Supplier<DepotView> view) {
        ParentWidget<?> glass = glass(RIGHT, TOP + 62, RIGHT_W, 84);
        glass.child(text(() -> Component.translatable(KEY + (view.get().salvage() ? "returns" : view.get().busy() ? "needed.still" : "needed")), TEXT).pos(6, 6));
        glass.child(text(() -> view.get().kinds() > DepotView.MATERIALS ? Component.translatable(KEY + "more", view.get().kinds() - DepotView.MATERIALS)
                : Component.translatable(KEY + (view.get().salvage() ? "returns.where" : "needed.where")), DIM).scale(0.85f)
                .alignment(Alignment.CenterRight).pos(RIGHT_W - 146, 6).size(140, 9));
        int w = (RIGHT_W - 12 - 8) / 2;
        for (int i = 0; i < DepotView.MATERIALS; i++) {
            int slot = i;
            Supplier<DepotView.Material> material = () -> slot < view.get().materials().size() ? view.get().materials().get(slot)
                    : new DepotView.Material(new PortView.Goods(ItemStack.EMPTY), 0, 1);
            java.util.function.IntSupplier tone = () -> material.get().have() < 0 ? DIM : material.get().have() >= material.get().count() ? OK
                    : material.get().have() > 0 ? WARN : ERR;
            glass.child(new ParentWidget<>().pos(6 + i % 2 * (w + 8), 19 + i / 2 * 15).size(w, 13)
                    .setEnabledIf(it -> slot < view.get().materials().size())
                    .child(text(() -> Component.literal(fit(material.get().item().stack().getHoverName(), 80)), TEXT).scale(0.85f).pos(0, 0))
                    .child(text(() -> Component.literal(material.get().have() < 0 ? amount(material.get().count())
                            : amount(material.get().have()) + " / " + amount(material.get().count())), tone).scale(0.85f)
                            .alignment(Alignment.CenterRight).pos(w - 50, 0).size(50, 8))
                    .child(bar(w, 2, () -> material.get().have() < 0 ? 1 : (double) material.get().have() / material.get().count(), tone).pos(0, 9)));
        }
        return glass;
    }

    private static IWidget site(ConstructionDepotMachine depot, PosGuiData data, Supplier<DepotView> view) {
        ParentWidget<?> plate = plate(RIGHT, TOP + 149, RIGHT_W, 54);
        corner(plate, 3, KEY + "from", depot, data, () -> depot.from, v -> depot.from = v, view, false);
        corner(plate, 21, KEY + "to", depot, data, () -> depot.to, v -> depot.to = v, view, true);
        plate.child(text(() -> Component.translatable(KEY + "distance", view.get().distance(), ConstructionDepotMachine.RANGE),
                () -> view.get().distance() > ConstructionDepotMachine.RANGE ? ERR : DIM).pos(6, 42));
        return plate;
    }

    private static void corner(ParentWidget<?> plate, int y, String key, ConstructionDepotMachine depot, PosGuiData data, LongSupplier get,
                               LongConsumer set, Supplier<DepotView> view, boolean far) {
        LongConsumer store = v -> {
            set.accept(v);
            depot.setChanged();
        };
        ParentWidget<?> row = new ParentWidget<>().pos(6, y).size(RIGHT_W - 10, 16);
        row.child(lang(key, TEXT).pos(0, 4));
        row.child(number(50, -COORD, COORD, () -> BlockPos.getX(get.getAsLong()),
                v -> store.accept(BlockPos.asLong(v, BlockPos.getY(get.getAsLong()), BlockPos.getZ(get.getAsLong())))).pos(30, 0));
        row.child(number(34, -2032, 2031, () -> BlockPos.getY(get.getAsLong()),
                v -> store.accept(BlockPos.asLong(BlockPos.getX(get.getAsLong()), v, BlockPos.getZ(get.getAsLong())))).pos(82, 0));
        row.child(number(50, -COORD, COORD, () -> BlockPos.getZ(get.getAsLong()),
                v -> store.accept(BlockPos.asLong(BlockPos.getX(get.getAsLong()), BlockPos.getY(get.getAsLong()), v))).pos(118, 0));
        row.child(button(Component.translatable(KEY + "spot"), 72, 16, depot.isRemote(),
                () -> store.accept(data.getPlayer().blockPosition().asLong())).pos(171, 0));
        plate.child(far ? row.setEnabledIf(w -> view.get().salvage()) : row);
    }
}
