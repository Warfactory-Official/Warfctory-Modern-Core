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

/** Pieces the drone station screens share. */
final class DroneScreen {

    static final int WIDTH = 440, HEIGHT = 278;
    static final int LEFT = 8, LEFT_W = 162, RIGHT = 178, RIGHT_W = WIDTH - RIGHT - 8, TOP = 30;
    static final int INVENTORY = HEIGHT - 8 - 76;
    static final int PLAIN = 0, GOOD = 1, BAD = 2, WAITING = 3;
    static final int TEXT = 0xFFE8E4DE, DIM = 0xFFB8AEA3, OK = 0xFF6CC277, WARN = 0xFFE9A94F, ERR = 0xFFF08A7D;
    private static final int DARK = 0xFF2B2826, EDGE = 0xFF141617, TRACK = 0xFF2A2F31;
    private static final int[] TONES = {DARK, 0xFF2F4A35, 0xFF8F2219, 0xFF7A4A12};

    private DroneScreen() {}

    static ModularPanel<?> panel(String name, MetaMachine machine) {
        ModularPanel<?> panel = ModularPanel.defaultPanel(name, WIDTH, HEIGHT);
        ItemStack block = machine.getDefinition().asStack();
        panel.child(new ParentWidget<>().pos(4, 4).size(WIDTH - 8, 21).background(framed(DARK, EDGE))
                .child(icon(() -> block).pos(4, 2))
                .child(text(() -> block.getHoverName(), TEXT).pos(25, 7)));
        return panel.child(SlotGroupWidget.playerInventory(false).pos(LEFT, INVENTORY));
    }

    static IDrawable framed(int fill, int border) {
        Rectangle back = new Rectangle().color(fill), line = new Rectangle().color(border).hollow(1f);
        return (ctx, x, y, w, h, theme) -> {
            back.draw(ctx, x, y, w, h, theme);
            line.draw(ctx, x, y, w, h, theme);
        };
    }

    static ParentWidget<?> plate(int x, int y, int w, int h) {
        return new ParentWidget<>().pos(x, y).size(w, h).background(framed(DARK, EDGE));
    }

    static ParentWidget<?> glass(int x, int y, int w, int h) {
        return new ParentWidget<>().pos(x, y).size(w, h).background(GuiTextures.DISPLAY);
    }

    static ParentWidget<?> icon(Supplier<ItemStack> stack) {
        ItemDrawable drawable = new ItemDrawable();
        return new ParentWidget<>().size(16).background((ctx, x, y, w, h, theme) -> {
            if (!stack.get().isEmpty()) {
                drawable.item(stack.get());
                drawable.draw(ctx, x, y, w, h, theme);
            }
        });
    }

    static TextWidget<?> text(Supplier<Component> text, int color) {
        return text(text, () -> color);
    }

    static TextWidget<?> text(Supplier<Component> text, IntSupplier color) {
        return new TextWidget<>(Text.dynamic(text)).color(color);
    }

    static TextWidget<?> lang(String key, int color) {
        return new TextWidget<>(Text.lang(key)).color(color);
    }

    static ParentWidget<?> bar(int w, int h, DoubleSupplier share, IntSupplier color) {
        return new ParentWidget<>().size(w, h).background((ctx, x, y, bw, bh, theme) -> {
            new Rectangle().color(TRACK).draw(ctx, x, y, bw, bh, theme);
            int filled = (int) Math.ceil(bw * Math.clamp(share.getAsDouble(), 0, 1));
            if (filled > 0) {
                new Rectangle().color(color.getAsInt()).draw(ctx, x, y, filled, bh, theme);
            }
        });
    }

    static ButtonWidget<?> button(Component label, int w, int h, boolean remote, Runnable server) {
        return button(label, w, h, remote, server, () -> false);
    }

    /** @param lit drawn as the chosen one of a group */
    static ButtonWidget<?> button(Component label, int w, int h, boolean remote, Runnable server, BooleanSupplier lit) {
        ButtonWidget<?> button = button(label, w, h, lit);
        button.syncHandler(new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (!remote) {
                server.run();
            }
        }));
        return button;
    }

    /** Client only until it is given a handler. */
    static ButtonWidget<?> button(Component label, int w, int h, BooleanSupplier lit) {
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
    static ParentWidget<?> note(int y, int textWidth, IntSupplier tone, Supplier<Component> title, Supplier<Component> help) {
        return new ParentWidget<>().pos(RIGHT, y).size(RIGHT_W, HEIGHT - 8 - y)
                .background((ctx, x, by, w, h, theme) -> framed(TONES[tone.getAsInt()], EDGE).draw(ctx, x, by, w, h, theme))
                .child(text(title, 0xFFFFFFFF).pos(6, 4).size(textWidth, 9))
                .child(text(help, TEXT).pos(6, 14).size(textWidth, 9));
    }

    static TextFieldWidget number(int width, int min, int max, IntSupplier get, IntConsumer set) {
        TextFieldWidget field = new TextFieldWidget();
        field.size(width, 16).setNumbers(min, max);
        field.value(new IntSyncValue(get, v -> set.accept(Math.clamp(v, min, max))).allowC2S());
        return field;
    }

    /** Client. */
    static String fit(Component text, int width) {
        return Minecraft.getInstance().font.plainSubstrByWidth(text.getString(), width);
    }

    static String amount(int count) {
        return count < 10_000 ? Integer.toString(count) : count < 1_000_000 ? count / 1000 + "k" : count / 1_000_000 + "M";
    }
}
