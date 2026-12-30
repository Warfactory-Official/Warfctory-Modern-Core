package com.norwood.wfcore.power.desk;

import com.norwood.wfcore.power.turbine.RotorRack;
import com.norwood.wfcore.reactor.client.DeskPaint;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;

/** Desk of a turbine's or an engine's own window: three dials, two readouts, two rows of buttons, lamps, a side panel. */
public final class MotorDesk {

    public static final int WIDTH = 248, HEIGHT = 171, SIDE_X = 8, SIDE_Y = 22, SIDE_WIDTH = 64, SIDE_HEIGHT = 108, MAIN = 80, ROOM = WIDTH - MAIN - 8,
            FIRST_ROW = 99, SECOND_ROW = 116, BUTTON = 14;
    private static final String KEY = "wfcore.power.desk.";

    /** Shares of the full scale; {@code danger} 1 and {@code mark} -1 = none. */
    record Dial(String key, Supplier<String> value, DoubleSupplier share, DoubleSupplier danger, DoubleSupplier mark) {}

    record Lamp(String key, int colour, BooleanSupplier lit) {}

    final Component title;
    final List<Dial> dials = new ArrayList<>();
    final List<Lamp> lamps = new ArrayList<>();
    Supplier<Component> output = Component::empty, fuel = Component::empty, status = Component::empty;
    private final PanelSyncManager sync;
    private final ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT);

    public MotorDesk(Component title, PanelSyncManager sync) {
        this.title = title;
        this.sync = sync;
    }

    public static Component label(String key, Object... args) {
        return Component.translatable(KEY + key, args);
    }

    public MotorDesk dial(String key, Supplier<String> value, DoubleSupplier share, DoubleSupplier danger, DoubleSupplier mark, Supplier<Component> tip) {
        ParentWidget<?> glass = new ParentWidget<>().size(44, 44).pos(MotorDeskPainter.dialX(dials.size()) - 22, 22);
        desk.child(glass.tooltipDynamic(lines -> lines.addLine(Text.of(tip.get()))).tooltipAutoUpdate(true));
        dials.add(new Dial(key, value, share, danger, mark));
        return this;
    }

    public MotorDesk readouts(Supplier<Component> output, Supplier<Component> fuel) {
        this.output = output;
        this.fuel = fuel;
        return this;
    }

    public MotorDesk status(Supplier<Component> status) {
        this.status = status;
        return this;
    }

    public MotorDesk alarm(String key, BooleanSupplier lit) {
        lamps.add(new Lamp(key, DeskPaint.ALARM, lit));
        return this;
    }

    public MotorDesk caution(String key, BooleanSupplier lit) {
        lamps.add(new Lamp(key, DeskPaint.AMBER, lit));
        return this;
    }

    public MotorDesk button(String key, int x, int y, int width, Runnable action) {
        return button(key, x, y, width, 0, () -> false, action);
    }

    /** {@code action} runs on the server. {@code colour} while {@code lit}. */
    public MotorDesk button(String key, int x, int y, int width, int colour, BooleanSupplier lit, Runnable action) {
        sync.syncValue("desk_" + key, 0, new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (!sync.isClient()) action.run();
        }));
        ButtonWidget<?> button = new ButtonWidget<>().syncHandler("desk_" + key, 0).size(width, BUTTON).pos(x, y);
        desk.child(button.background((ctx, left, top, w, h, theme) -> DeskPaint.button(ctx.getGraphics(), left, top, w, h, label("button." + key),
                lit.getAsBoolean() ? colour : 0, button.isHovering())));
        return this;
    }

    public MotorDesk startStop(int y, int width, BooleanSupplier on, Runnable start, Runnable stop) {
        return button("start", MAIN, y, width, 0xFF2FA544, on, start).button("stop", MAIN + width + 3, y, width, 0xFFB3261E, () -> !on.getAsBoolean(), stop);
    }

    /** Minus, the value, plus. */
    public MotorDesk setting(String key, int x, int y, int width, Supplier<Component> value, Runnable less, Runnable more) {
        return setting(key, x, y, width, value, less, more, Component::empty);
    }

    /** {@code after} follows the setting's own tip. */
    public MotorDesk setting(String key, int x, int y, int width, Supplier<Component> value, Runnable less, Runnable more, Supplier<Component> after) {
        desk.child(new ParentWidget<>().size(width - 2 * BUTTON - 2, 12).pos(x + BUTTON + 1, y + 1)
                .background((ctx, left, top, w, h, theme) -> DeskPaint.plate(ctx.getGraphics(), left, top, w, value.get(), DeskPaint.CREAM))
                .tooltipDynamic(tip -> tip.addLine(Text.of(label("setting." + key).copy().append(after.get())))).tooltipAutoUpdate(true));
        return button(key + "_less", x, y, BUTTON, less).button(key + "_more", x + width - BUTTON, y, BUTTON, more);
    }

    /** Place on the side panel. */
    public MotorDesk child(ParentWidget<?> widget, int x, int y) {
        desk.child(widget.pos(SIDE_X + x, SIDE_Y + y));
        return this;
    }

    /** Place on the side panel. */
    public MotorDesk caption(Component text, int x, int y, int width) {
        return child(new ParentWidget<>().size(width, 9).background((ctx, left, top, w, h, theme) -> MotorDeskPainter.caption(ctx.getGraphics(), left, top, w, text)), x, y);
    }

    public MotorDesk slot(ModularSlot slot, Component name, int x, int y) {
        desk.child(new ItemSlot().slot(slot).background((ctx, left, top, w, h, theme) -> DeskPaint.bevel(ctx.getGraphics(), left, top, w, h, DeskPaint.SOCKET, DeskPaint.SHADE, DeskPaint.LIGHT))
                .tooltip(tip -> tip.addLine(Text.of(name))).pos(SIDE_X + x, SIDE_Y + y));
        return this;
    }

    public ParentWidget<?> build() {
        return desk.background((ctx, x, y, w, h, theme) -> MotorDeskPainter.paint(ctx.getGraphics(), x, y, this));
    }

    /** A rotor's slot, locked while {@code free} is false. */
    public static ModularSlot rotorSlot(RotorRack rack, int slot, String group, BooleanSupplier free) {
        return new ModularSlot(rack.slots.storage, slot) {

            @Override
            public boolean mayPlace(ItemStack stack) {
                return free.getAsBoolean() && rack.fits(stack);
            }

            @Override
            public boolean mayPickup(Player player) {
                return free.getAsBoolean();
            }
        }.slotGroup(group);
    }
}
