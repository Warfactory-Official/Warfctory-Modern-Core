package com.norwood.wfcore.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.api.widget.Interactable;
import brachy.modularui.screen.ModularPanel;
import brachy.modularui.screen.viewport.GuiContext;
import brachy.modularui.utils.Alignment;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.TextWidget;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.machine.MissileLauncherMachine;
import com.wf.gemrender.ui.Canvas;
import com.wf.wflib.map.api.client.MapTool;
import com.wf.wflib.map.api.client.MapView;
import com.wf.wflib.map.api.client.WFMaps;
import com.wf.wflib.ui.api.EmbeddedScreen;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.function.IntConsumer;

/**
 * The installed map mod's fullscreen map, its toolbars cropped away, under a silo's range, target and missiles.
 * Click = target, drag / wheel = the map's own. One at a time.
 */
public final class MissileMap extends ParentWidget<MissileMap> implements Interactable {

    /** GUI px hidden per side: the map mod's toolbars, top and bottom also its status lines. */
    private static final int CROP = 31;
    private static final int CROP_Y = 36;
    private static final int CLICK_SLOP = 3;
    private static final int COORD_LIMIT = 30_000_000;

    private static final int EMPTY = 0xFF101418;
    private static final int PLATE = 0xE0101214;
    private static final int HALO = 0x90000000;
    private static final int SILO = 0xFF40A0FF;
    private static final int RANGE = 0xFFFFC24C;
    private static final int GUARDED = 0xFF54FF6A;
    private static final int TARGET = 0xFFFFFFFF;
    private static final int BEYOND = 0xFFFF5555;
    private static final int REAL = 0xFFFFE040;
    private static final int SIMULATED = 0xFF40E8FF;

    @Nullable
    private static EmbeddedScreen map;
    /** Of the picture on screen; null until its first frame. */
    @Nullable
    private static MapView view;

    private final MissileLauncherMachine silo;
    private final IntConsumer pickX;
    private final IntConsumer pickZ;
    private boolean opened;
    private boolean centred;
    private int lastX;
    private int lastZ;

    /** Local - absolute mouse, as last drawn. */
    private int offsetX;
    private int offsetY;
    private boolean pressed;
    private boolean moved;
    private int pressX;
    private int pressY;
    private double dragX;
    private double dragY;

    private MissileMap(MissileLauncherMachine silo, IntConsumer pickX, IntConsumer pickZ) {
        this.silo = silo;
        this.pickX = pickX;
        this.pickZ = pickZ;
        lastX = silo.getTargetX();
        lastZ = silo.getTargetZ();
        name("missile_map");
        background((ctx, x, y, w, h, theme) -> paint(ctx, x, y, w, h));
    }

    /** Client only. Without a map mod: a hint. */
    public static void attach(ModularPanel<?> panel, MissileLauncherMachine silo, int x, int y, int w, int h, IntConsumer pickX, IntConsumer pickZ) {
        if (WFMaps.hasFullscreen()) {
            panel.child(new MissileMap(silo, pickX, pickZ).pos(x, y).size(w, h));
        } else {
            panel.child(new TextWidget<>(Text.lang("wfcore.gui.launcher.no_map")).alignment(Alignment.Center).maxWidth(w).pos(x, y).size(w, h).name("no_map"));
        }
    }

    @Override
    public void onUpdate() {
        super.onUpdate();
        if (map == null) {
            map = new EmbeddedScreen();
        }
        if (!map.open()) {
            close();
            size();
            opened = true;
            WFMaps.plain(true);
            map.open(() -> {
                // JourneyMap opens over no screen but its own; EmbeddedScreen puts ours back.
                Minecraft.getInstance().screen = null;
                WFMaps.openFullscreen();
            });
        }
        if (view == null) {
            return;
        }
        if (!centred) {
            centred = true;
            BlockPos at = silo.getBlockPos();
            WFMaps.centreOn(map.screen(), at.getX(), at.getZ());
        }
        int x = silo.getTargetX();
        int z = silo.getTargetZ();
        if (silo.hasTarget() && (x != lastX || z != lastZ)) {
            lastX = x;
            lastZ = z;
            if (sx(x) < 0 || sx(x) > getArea().width || sy(z) < 0 || sy(z) > getArea().height) {
                WFMaps.centreOn(map.screen(), x, z);
            }
        }
    }

    @Override
    public void dispose() {
        close();
        super.dispose();
    }

    private void close() {
        if (opened) {
            opened = false;
            centred = false;
            view = null;
            map.close();
            WFMaps.plain(false);
        }
    }

    private void size() {
        double k = Minecraft.getInstance().getWindow().getGuiScale();
        map.size((int) Math.round((getArea().width + 2 * CROP) * k), (int) Math.round((getArea().height + 2 * CROP_Y) * k));
    }

    //////////////////// this widget's px <-> the map's GUI px <-> blocks ////////////////////

    private double unit() {
        return map.guiScale() * (getArea().width + 2.0 * CROP) / map.pixelWidth();
    }

    private double guiX(double local) {
        return (local + CROP) / unit();
    }

    private double guiY(double local) {
        return (local + CROP_Y) / unit();
    }

    private float sx(double blockX) {
        return (float) (view.toScreenX(blockX) * unit() - CROP);
    }

    private float sy(double blockZ) {
        return (float) (view.toScreenY(blockZ) * unit() - CROP_Y);
    }

    private int blockX(int local) {
        return Mth.clamp(Mth.floor((guiX(local) - view.toScreenX(0)) * view.blocksPerPixel()), -COORD_LIMIT, COORD_LIMIT);
    }

    private int blockZ(int local) {
        return Mth.clamp(Mth.floor((guiY(local) - view.toScreenY(0)) * view.blocksPerPixel()), -COORD_LIMIT, COORD_LIMIT);
    }

    /** The map may be turned to another dimension. */
    private static boolean here() {
        return view != null && view.dimension() == Minecraft.getInstance().level.dimension();
    }

    //////////////////// picture ////////////////////

    private void paint(GuiContext ctx, int x, int y, int w, int h) {
        int mouseX = ctx.getMouseX() - x;
        int mouseY = ctx.getMouseY() - y;
        offsetX = mouseX - ctx.getAbsMouseX();
        offsetY = mouseY - ctx.getAbsMouseY();
        boolean over = mouseX >= 0 && mouseX < w && mouseY >= 0 && mouseY < h;
        boolean open = map != null && map.open();
        if (open) {
            size();
            if (pressed) {
                drag(mouseX, mouseY);
            } else if (over) {
                map.pointer(guiX(mouseX), guiY(mouseY));
            }
        }
        Canvas canvas = Canvas.shared().begin(ctx.getGraphics());
        try {
            canvas.fill(x, y, x + w, y + h, EMPTY);
            if (!open) {
                return;
            }
            float u = CROP / (w + 2F * CROP);
            float v = CROP_Y / (h + 2F * CROP_Y);
            canvas.sprite(map.request(), x, y, x + w, y + h, u, 1 - v, 1 - u, v, 0xFFFFFFFF);
            if (!here()) {
                return;
            }
            canvas.pushClip(x, y, x + w, y + h);
            canvas.push().translate(x, y);
            marks(canvas);
            if (over) {
                BlockPos from = silo.launchPadPos();
                int bx = blockX(mouseX);
                int bz = blockZ(mouseY);
                String text = String.format(Locale.ROOT, "%d, %d: %,d m", bx, bz, Math.round(Math.hypot(bx - from.getX(), bz - from.getZ())));
                canvas.fill(2, h - 12, 8 + canvas.width(text) * 0.8F, h - 2, PLATE);
                canvas.push().translate(5, h - 10.5F).scale(0.8F);
                canvas.text(text, 0, 0, 0xFFFFFFFF, false);
                canvas.pop();
            }
            canvas.pop();
            canvas.popClip();
        } finally {
            canvas.end();
        }
    }

    private void marks(Canvas canvas) {
        BlockPos pad = silo.launchPadPos();
        float x = sx(pad.getX() + 0.5);
        float y = sy(pad.getZ() + 0.5);
        double range = silo.missileRange();
        if (!Double.isNaN(range)) {
            float r = (float) (range / view.blocksPerPixel() * unit());
            canvas.ring(x, y, r, 3, HALO);
            canvas.ring(x, y, r, 1.5F, silo.intercepts() ? GUARDED : RANGE);
        }
        if (silo.hasTarget() && !silo.intercepts()) {
            float tx = sx(silo.getTargetX() + 0.5);
            float ty = sy(silo.getTargetZ() + 0.5);
            int colour = silo.outOfRange() ? BEYOND : TARGET;
            canvas.line(x, y, tx, ty, 2.5F, HALO);
            canvas.line(x, y, tx, ty, 1, colour);
            canvas.ring(tx, ty, 4, 3, HALO);
            canvas.ring(tx, ty, 4, 1.5F, colour);
            canvas.line(tx - 7, ty, tx + 7, ty, 1, colour);
            canvas.line(tx, ty - 7, tx, ty + 7, 1, colour);
        }
        canvas.fill(x - 4, y - 4, x + 4, y + 4, PLATE);
        canvas.fill(x - 2.5F, y - 2.5F, x + 2.5F, y + 2.5F, SILO);
        ListTag missiles = silo.getTelemetrySnapshot().getList("TrackedMissiles", Tag.TAG_COMPOUND);
        for (int i = 0; i < missiles.size(); i++) {
            CompoundTag missile = missiles.getCompound(i);
            float mx = sx(missile.getDouble("X"));
            float my = sy(missile.getDouble("Z"));
            canvas.disc(mx, my, 3.5F, PLATE);
            canvas.disc(mx, my, 2.5F, missile.getBoolean("Simulated") ? SIMULATED : REAL);
        }
    }

    //////////////////// input ////////////////////

    private int mouseX() {
        return getContext().getAbsMouseX() + offsetX;
    }

    private int mouseY() {
        return getContext().getAbsMouseY() + offsetY;
    }

    @Override
    public Result onMousePressed(int button) {
        if (button != 0 || view == null) {
            return Result.IGNORE;
        }
        letGo();
        pressed = true;
        pressX = mouseX();
        pressY = mouseY();
        return Result.SUCCESS;
    }

    /** Every frame while pressed. The map hears of a press only once it drags: a plain click is ours. */
    private void drag(int x, int y) {
        if (!moved) {
            if (Math.hypot(x - pressX, y - pressY) <= CLICK_SLOP) {
                return;
            }
            moved = true;
            dragX = guiX(pressX);
            dragY = guiY(pressY);
            map.pointer(dragX, dragY);
            map.press(0);
            // JourneyMap pans from its first drag on.
            map.drag(0, 0, 0);
        }
        double gx = guiX(x);
        double gy = guiY(y);
        if (gx != dragX || gy != dragY) {
            map.pointer(gx, gy);
            map.drag(0, gx - dragX, gy - dragY);
            dragX = gx;
            dragY = gy;
        }
    }

    @Override
    public boolean onMouseReleased(int button) {
        if (button == 0) {
            if (pressed && !moved && here()) {
                pickX.accept(blockX(pressX));
                pickZ.accept(blockZ(pressY));
            }
            letGo();
        }
        return false;
    }

    private void letGo() {
        if (moved && map.open()) {
            map.release(0);
        }
        pressed = false;
        moved = false;
    }

    @Override
    public boolean onMouseScrolled(double byX, double byY) {
        if (view != null) {
            map.scroll(byY);
        }
        return true;
    }

    /** Only for {@link #view}: the map mod's own transform, from inside its draw. */
    @EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Transform implements MapTool {

        @SubscribeEvent
        static void onClientSetup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> WFMaps.TOOLS.register(WFCore.id("missile_map"), 0, new Transform()));
        }

        @Override
        public boolean available() {
            return map != null && EmbeddedScreen.current() == map;
        }

        @Override
        public void render(Canvas canvas, MapView current) {
            view = current;
        }
    }
}
