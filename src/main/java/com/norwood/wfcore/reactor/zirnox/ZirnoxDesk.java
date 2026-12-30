package com.norwood.wfcore.reactor.zirnox;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.reactor.client.DeskPaint;
import com.norwood.wfcore.reactor.zirnox.client.ZirnoxDeskPainter;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.drawable.ItemDrawable;
import brachy.modularui.value.sync.GenericSyncValue;
import brachy.modularui.value.sync.InteractionSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.ButtonWidget;

/** The reactor's own window: an analogue desk with the data of {@link ZirnoxPage}. Rods are shown, not handed out. */
public final class ZirnoxDesk {

    public static final int WIDTH = 316, HEIGHT = 204, MAP_X = 8, MAP_Y = 24, TILE = 18, GRID = 7;
    private static final String KEY = "wfcore.screen.zirnox.";

    private ZirnoxDesk() {}

    static ParentWidget<?> build(ZirnoxMachine reactor, PanelSyncManager sync) {
        GenericSyncValue<RegistryFriendlyByteBuf, CompoundTag> value = GenericSyncValue
                .<RegistryFriendlyByteBuf, CompoundTag>builder(CompoundTag.class)
                .getter(reactor::desk).setter(data -> {})
                .serializer((buf, data) -> buf.writeNbt(data)).deserializer(buf -> buf.readNbt())
                .equalsDefault().copyImmutable().build();
        sync.syncValue("desk", 0, value);
        Supplier<CompoundTag> data = value::getValue;

        ParentWidget<?> desk = new ParentWidget<>().size(WIDTH, HEIGHT)
                .background((ctx, x, y, w, h, theme) -> ZirnoxDeskPainter.paint(ctx.getGraphics(), x, y, data.get(), reactor.trend()));
        int slot = 0;
        for (int row = 0; row < GRID; row++) {
            for (int column = 1 - row % 2; column < GRID; column += 2) {
                desk.child(rod(data, slot++).pos(MAP_X + 4 + column * TILE, MAP_Y + 4 + row * TILE));
            }
        }
        BooleanSupplier on = () -> data.get().getBoolean("on");
        desk.child(button(reactor, sync, ZirnoxPage.LESS, "less", 0, () -> false).pos(218, 124));
        desk.child(button(reactor, sync, ZirnoxPage.MORE, "more", 0, () -> false).pos(264, 124));
        desk.child(button(reactor, sync, ZirnoxPage.START, "start", 0xFF2FA544, on).pos(218, 144));
        desk.child(button(reactor, sync, ZirnoxPage.STOP, "stop", 0xFFB3261E, () -> !on.getAsBoolean()).pos(264, 144));
        return desk;
    }

    private static ParentWidget<?> rod(Supplier<CompoundTag> data, int slot) {
        ItemDrawable icon = new ItemDrawable();
        ParentWidget<?> tile = new ParentWidget<>().size(TILE).background((ctx, x, y, w, h, theme) -> {
            ItemStack rod = rodAt(data.get(), slot);
            byte share = share(data.get(), slot);
            ZirnoxDeskPainter.socket(ctx.getGraphics(), x, y, share);
            if (rod.isEmpty()) return;
            icon.item(rod);
            icon.draw(ctx, x + 1, y + 1, 16, 16, theme);
            ZirnoxDeskPainter.life(ctx.getGraphics(), x, y, share);
        });
        tile.tooltipDynamic(tip -> {
            ItemStack rod = rodAt(data.get(), slot);
            byte share = share(data.get(), slot);
            if (rod.isEmpty()) {
                tip.addLine(Text.lang(KEY + "channel_empty"));
                return;
            }
            tip.addLine(Text.of(rod.getHoverName()));
            if (share == RodHost.SPENT) tip.addLine(Text.lang(KEY + "channel_spent"));
            else tip.addLine(Text.of(Component.translatable(KEY + "channel_left", Math.round(100 * RodHost.left(share)))));
        }).tooltipAutoUpdate(true);
        return tile;
    }

    private static ItemStack rodAt(CompoundTag data, int slot) {
        int[] kinds = data.getIntArray("kinds");
        return slot < kinds.length ? new ItemStack(Item.byId(kinds[slot])) : ItemStack.EMPTY;
    }

    private static byte share(CompoundTag data, int slot) {
        byte[] rods = data.getByteArray("rods");
        return slot < rods.length ? rods[slot] : RodHost.NO_ROD;
    }
    /** @param colour while {@code lit}, 0 = always plain */
    private static ButtonWidget<?> button(ZirnoxMachine reactor, PanelSyncManager sync, int id, String key, int colour, BooleanSupplier lit) {
        ButtonWidget<?> button = new ButtonWidget<>();
        InteractionSyncHandler press = new InteractionSyncHandler().setOnMousePressed(mouse -> {
            if (!reactor.isRemote()) reactor.pressScreen(id);
        });
        sync.syncValue("desk_" + key, 0, press);
        button.size(44, 16).syncHandler("desk_" + key, 0);
        button.background((ctx, x, y, w, h, theme) -> DeskPaint.button(ctx.getGraphics(), x, y, w, h,
                Component.translatable(KEY + "desk." + key), lit.getAsBoolean() ? colour : 0, button.isHovering()));
        return button;
    }
}
