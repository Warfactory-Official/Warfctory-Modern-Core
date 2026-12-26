package com.norwood.wfcore.integration.combinedassault.drone;

import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import brachy.modularui.api.drawable.IDrawable;
import brachy.modularui.api.drawable.Text;
import brachy.modularui.drawable.GuiTextures;
import brachy.modularui.drawable.ItemDrawable;
import brachy.modularui.drawable.Rectangle;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.value.sync.IntSyncValue;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;
import brachy.modularui.widgets.SlotGroupWidget;
import brachy.modularui.widgets.TextWidget;
import brachy.modularui.widgets.textfield.TextFieldWidget;

/** Pieces the drone station and server rack screens share. */
public final class DroneScreen {

    public static final int WIDTH = 440, HEIGHT = 278;
    public static final int LEFT = 8, LEFT_W = 162, RIGHT = 178, RIGHT_W = WIDTH - RIGHT - 8, TOP = 30;
    public static final int INVENTORY = HEIGHT - 8 - 76;
    public static final int PLAIN = 0, GOOD = 1, BAD = 2, WAITING = 3;
    public static final int TEXT = 0xFFE8E4DE, DIM = 0xFFB8AEA3, OK = 0xFF6CC277, WARN = 0xFFE9A94F, ERR = 0xFFF08A7D;
    private static final int DARK = 0xFF2B2826, EDGE = 0xFF141617, TRACK = 0xFF2A2F31;
    private static final int[] TONES = {DARK, 0xFF2F4A35, 0xFF8F2219, 0xFF7A4A12};

    private DroneScreen() {}

    public static ModularPanel<?> panel(String name, MetaMachine machine) {
        return panel(name, machine, WIDTH, HEIGHT).child(SlotGroupWidget.playerInventory(false).pos(LEFT, INVENTORY));
    }

    /** Title bar only. */
    public static ModularPanel<?> panel(String name, MetaMachine machine, int width, int height) {
        ModularPanel<?> panel = ModularPanel.defaultPanel(name, width, height);
        ItemStack block = machine.getDefinition().asStack();
        return panel.child(new ParentWidget<>().pos(4, 4).size(width - 8, 21).background(framed(DARK, EDGE))
                .child(icon(() -> block).pos(4, 2))
                .child(text(() -> block.getHoverName(), TEXT).pos(25, 7)));
    }

    public static IDrawable framed(int fill, int border) {
        Rectangle back = new Rectangle().color(fill), line = new Rectangle().color(border).hollow(1f);
        return (ctx, x, y, w, h, theme) -> {
            back.draw(ctx, x, y, w, h, theme);
            line.draw(ctx, x, y, w, h, theme);
        };
    }

    public static ParentWidget<?> plate(int x, int y, int w, int h) {
        return new ParentWidget<>().pos(x, y).size(w, h).background(framed(DARK, EDGE));
    }

    public static ParentWidget<?> glass(int x, int y, int w, int h) {
        return new ParentWidget<>().pos(x, y).size(w, h).background(GuiTextures.DISPLAY);
    }

    public static ParentWidget<?> icon(Supplier<ItemStack> stack) {
        ItemDrawable drawable = new ItemDrawable();
        return new ParentWidget<>().size(16).background((ctx, x, y, w, h, theme) -> {
            if (!stack.get().isEmpty()) {
                drawable.item(stack.get());
                drawable.draw(ctx, x, y, w, h, theme);
            }
        });
    }

    public static TextWidget<?> text(Supplier<Component> text, int color) {
        return text(text, () -> color);
    }

    public static TextWidget<?> text(Supplier<Component> text, IntSupplier color) {
        return new TextWidget<>(Text.dynamic(text)).color(color);
    }

    public static TextWidget<?> lang(String key, int color) {
        return new TextWidget<>(Text.lang(key)).color(color);
    }

    public static ParentWidget<?> bar(int w, int h, DoubleSupplier share, IntSupplier color) {
        return new ParentWidget<>().size(w, h).background((ctx, x, y, bw, bh, theme) -> {
            new Rectangle().color(TRACK).draw(ctx, x, y, bw, bh, theme);
            int filled = (int) Math.ceil(bw * Math.clamp(share.getAsDouble(), 0, 1));
            if (filled > 0) {
                new Rectangle().color(color.getAsInt()).draw(ctx, x, y, filled, bh, theme);
            }
        });
    }

    public static ButtonWidget<?> button(Component label, int w, int h, boolean remote, Runnable server) {
        return button(label, w, h, remote, server, () -> false);
    }

    /** @param lit drawn as the chosen one of a group */
    public static ButtonWidget<?> button(Component label, int w, int h, boolean remote, Runnable server, BooleanSupplier lit) {
        ButtonWidget<?> button = button(label, w, h, lit);
        button.syncHandler(new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (!remote) {
                server.run();
            }
        }));
        return button;
    }

    /** Client only until it is given a handler. */
    public static ButtonWidget<?> button(Component label, int w, int h, BooleanSupplier lit) {
        ButtonWidget<?> button = new ButtonWidget<>();
        Rectangle on = new Rectangle().color(0xFFA4281D), edge = new Rectangle().color(0xFFD8695E).hollow(1f);
        button.size(w, h).background((ctx, x, y, bw, bh, theme) -> {
            if (lit.getAsBoolean()) {
                on.draw(ctx, x, y, bw, bh, theme);
                edge.draw(ctx, x, y, bw, bh, theme);
            } else {
                (button.isHovering() ? GuiTextures.MC_BUTTON_HOVERED : GuiTextures.MC_BUTTON).draw(ctx, x, y, bw, bh, theme);
            }
        }).overlay(Text.of(label).color(0xFFFFFFFF).shadow(true));
        return button;
    }

    /** Result of the last order, else what the station waits for. */
    public static ParentWidget<?> note(int y, int textWidth, IntSupplier tone, Supplier<Component> title, Supplier<Component> help) {
        return new ParentWidget<>().pos(RIGHT, y).size(RIGHT_W, HEIGHT - 8 - y)
                .background((ctx, x, by, w, h, theme) -> framed(TONES[tone.getAsInt()], EDGE).draw(ctx, x, by, w, h, theme))
                .child(text(title, 0xFFFFFFFF).pos(6, 4).size(textWidth, 9))
                .child(text(help, TEXT).pos(6, 14).size(textWidth, 9));
    }

    public static TextFieldWidget number(int width, int min, int max, IntSupplier get, IntConsumer set) {
        TextFieldWidget field = new TextFieldWidget();
        field.size(width, 16).setNumbers(min, max);
        field.value(new IntSyncValue(get, v -> set.accept(Math.clamp(v, min, max))).allowC2S());
        return field;
    }

    /** Client. */
    public static String fit(Component text, int width) {
        return Minecraft.getInstance().font.plainSubstrByWidth(text.getString(), width);
    }

    public static String amount(int count) {
        return count < 10_000 ? Integer.toString(count) : count < 1_000_000 ? count / 1000 + "k" : count / 1_000_000 + "M";
    }
}
