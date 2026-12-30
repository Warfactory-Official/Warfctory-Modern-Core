package com.norwood.wfcore.screen.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.norwood.wfcore.screen.ControlScreenBlock;
import com.norwood.wfcore.screen.ControlScreenBlockEntity;
import com.norwood.wfcore.screen.ScreenLink;
import com.norwood.wfcore.screen.ScreenPages;
import com.wf.gemrender.ui.Canvas;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

import org.jetbrains.annotations.Nullable;

public class ControlScreenRenderer implements BlockEntityRenderer<ControlScreenBlockEntity> {

    private static final float FRONT = -2 / 16F + 0.002F;
    /** Distance from which a screen shows its big number, in screen heights. */
    private static final float FAR = 2.5F;
    private static final Map<String, PagePainter> PAGES = new HashMap<>();

    public ControlScreenRenderer(BlockEntityRendererProvider.Context context) {}

    public static void register(String page, PagePainter painter) {
        PAGES.put(page, painter);
    }

    @Override
    public void render(ControlScreenBlockEntity screen, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!screen.leads()) return;
        float bezel = 2 * ControlScreenBlockEntity.BEZEL;
        float[] pointed = pointed(screen);
        Shown shown = new Shown(screen, pointed, far(screen), screen.getLevel().getGameTime() + partialTick);
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-screen.getBlockState().getValue(ControlScreenBlock.FACING).toYRot()));
        pose.translate((screen.width() - 1) / 2F, (screen.height() - 1) / 2F, FRONT);
        Glass.draw(pose, buffers, screen, screen.width() - bezel, screen.height() - bezel, screen.unitsWide(), screen.unitsHigh(),
                pointed != null, canvas -> paint(canvas, shown));
        pose.popPose();
    }

    private static boolean far(ControlScreenBlockEntity screen) {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()
                .distanceTo(bounds(screen).getCenter()) > Math.max(5, FAR * screen.height());
    }

    /** Where the player looks at the glass, null = elsewhere. */
    @Nullable
    private static float[] pointed(ControlScreenBlockEntity screen) {
        if (!(Minecraft.getInstance().hitResult instanceof BlockHitResult hit) || hit.getType() == BlockHitResult.Type.MISS ||
                hit.getDirection() != screen.getBlockState().getValue(ControlScreenBlock.FACING) ||
                ControlScreenBlock.leader(screen.getLevel(), hit.getBlockPos()) != screen) {
            return null;
        }
        return screen.glass(hit.getLocation());
    }

    @Override
    public boolean shouldRenderOffScreen(ControlScreenBlockEntity screen) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 128;
    }

    @Override
    public AABB getRenderBoundingBox(ControlScreenBlockEntity screen) {
        return bounds(screen);
    }

    private static AABB bounds(ControlScreenBlockEntity screen) {
        return new AABB(screen.getBlockPos()).minmax(new AABB(screen.getBlockPos()
                .relative(ControlScreenBlock.right(screen.getBlockState()), screen.width() - 1).above(screen.height() - 1)));
    }

    private record Shown(ControlScreenBlockEntity screen, @Nullable float[] pointed, boolean far, float time) {}

    private static void paint(Canvas canvas, Shown shown) {
        ControlScreenBlockEntity screen = shown.screen;
        float width = screen.unitsWide(), height = screen.unitsHigh();
        float px = shown.pointed == null ? -1 : shown.pointed[0], py = shown.pointed == null ? -1 : shown.pointed[1];
        List<ScreenLink> links = screen.links();
        if (links.isEmpty()) {
            message(new Terminal(canvas, width, height), "idle", I18n.get("wfcore.screen.idle.help"));
        } else {
            float top = ScreenPages.top(links.size());
            CompoundTag data = screen.data();
            PagePainter page = data == null ? null : PAGES.get(data.getString("page"));
            canvas.push().translate(0, top);
            Terminal terminal = new Terminal(canvas, width, height - top);
            if (page == null) {
                ScreenLink link = links.get(screen.tab());
                message(terminal, "no_signal", I18n.get(link.name()) + " " + link.at().pos().toShortString());
            } else {
                List<ScreenPages.Button> buttons = ScreenPages.buttons(data, width, height - top);
                page.paint(terminal, data, buttons, shown.far, ScreenPages.at(buttons, px, py - top), shown.time);
            }
            canvas.pop();
            if (top > 0) tabs(new Terminal(canvas, width, height), screen, px, py);
        }
        Glass.cursor(canvas, shown.pointed);
        canvas.font(null);
    }

    private static void tabs(Terminal terminal, ControlScreenBlockEntity screen, float px, float py) {
        List<ScreenLink> links = screen.links();
        terminal.line(0, Terminal.BLACK);
        for (ScreenPages.Button tab : ScreenPages.tabs(links.size(), terminal.width)) {
            boolean on = tab.id() == screen.tab(), hovered = tab.holds(px, py);
            terminal.canvas.fill(tab.x(), 0, tab.x() + tab.width() - 2, tab.height(), hovered ? Terminal.WHITE : on ? Terminal.CYAN : Terminal.DARK);
            String name = tab.id() + 1 + " " + I18n.get(links.get(tab.id()).name());
            int room = Math.max(0, ScreenPages.columns(tab.width()) - 2);
            terminal.glyphs(name.substring(0, Math.min(room, name.length())), tab.x() + Terminal.CELL, 0, hovered || on ? Terminal.BLACK : Terminal.GREY);
        }
    }

    /** A dialog in the middle; {@code below} breaks between words. */
    private static void message(Terminal terminal, String key, String below) {
        terminal.clear(Terminal.BLUE);
        int columns = Math.min(terminal.columns, 40), room = columns - 2;
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : below.split(" ")) {
            if (!line.isEmpty() && line.length() + 1 + word.length() > room) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
        }
        lines.add(line.toString());
        int rows = Math.min(terminal.rows, lines.size() + 3), left = (terminal.columns - columns) / 2, top = (terminal.rows - rows) / 2;
        if (columns < terminal.columns) terminal.fill(left + 1, top + 1, columns, rows, Terminal.BLACK);
        terminal.fill(left, top, columns, rows, Terminal.GREY);
        terminal.fill(left, top, columns, 1, Terminal.RED);
        terminal.putCentred(left, top, columns, I18n.get("wfcore.screen." + key), Terminal.WHITE);
        for (int i = 0; i < Math.min(lines.size(), rows - 1); i++) terminal.putCentred(left, top + 1 + i + (rows > lines.size() + 1 ? 1 : 0), columns, lines.get(i), Terminal.BLACK);
    }
}
