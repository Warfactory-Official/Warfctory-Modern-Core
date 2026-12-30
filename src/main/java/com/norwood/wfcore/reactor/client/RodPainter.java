package com.norwood.wfcore.reactor.client;

import com.norwood.wfcore.reactor.RodHost;
import com.norwood.wfcore.screen.client.Terminal;
import com.wf.gemrender.ui.Canvas;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.Item;

import static com.norwood.wfcore.screen.client.Terminal.*;

/** Icon of a fuel rod over a bar of what is left in it. {@link RodHost#rodShare} values. */
public final class RodPainter {

    private static final int SOCKET = 0xFF000060;

    private RodPainter() {}

    /**
     * @param kind {@link RodHost#rodKind}
     * @param tile rows it takes; twice as many columns
     */
    public static void rod(Terminal t, byte rod, int kind, float x, float y, int tile, float time) {
        Canvas canvas = t.canvas;
        float r = 8 * tile;
        canvas.fill(x - r + 1, y - r + 1, x + r - 1, y + r - 1, SOCKET);
        if (rod == RodHost.NO_ROD) {
            canvas.frame(x - r + 2 * tile, y - r + 2 * tile, x + r - 2 * tile, y + r - 2 * tile, Math.max(1, tile / 2), GREY);
            return;
        }
        boolean breeds = rod >= RodHost.BREEDER, spent = rod == RodHost.SPENT;
        if (spent && time % 20 < 10) canvas.fill(x - r + 1, y - r + 1, x + r - 1, y + r - 1, RED);
        canvas.sprite(icon(kind), x - r, y - r, x + r, y + r, WHITE);
        if (spent) return;
        float fuel = (breeds ? rod - RodHost.BREEDER : rod) / (float) RodHost.FULL;
        float left = x - r + 2 * tile, wide = 12 * tile, top = y + r - 2 * tile;
        canvas.fill(left, top, left + wide, top + tile, BLACK);
        canvas.fill(left, top, left + Math.round(wide * fuel), top + tile, breeds ? LIGHT_CYAN : fuel > 0.6F ? LIGHT_GREEN : fuel > 0.3F ? YELLOW : LIGHT_RED);
    }

    private static TextureAtlasSprite icon(int kind) {
        return Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(Item.byId(kind)).getParticleIcon();
    }
}
