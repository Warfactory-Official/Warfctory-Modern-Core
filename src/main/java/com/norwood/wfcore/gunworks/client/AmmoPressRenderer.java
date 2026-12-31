package com.norwood.wfcore.gunworks.client;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.gunworks.AmmoPressMachine;
import com.norwood.wfcore.screen.client.Panel;
import com.wf.gemrender.gltf.GemRenderGltfModel;
import com.wf.wflib.ammo.api.Ammo;
import com.wf.wflib.ammo.api.client.AmmoModels;
import com.wf.wflib.ammo.api.AmmoItems;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Rounds true size, WFLib's own. */
public class AmmoPressRenderer extends GunworksRenderer<AmmoPressMachine> {

    private static final MonitorDisplay<AmmoPressMachine> DISPLAY = new MonitorDisplay<>("ammo_press", AmmoPressMachine.class, AmmoPressRenderer::paint);
    private static final float[] TRAYS = { 2.3F, 0.05F, -2.2F };
    private static final float STEP = 2.25F, TRAY_Z = 0.62F, POCKET = 1.3F, WIDE = 1.78F, DEEP = 1.36F, SUNK = 0.4F;
    private static final float GAP = 0.045F, SPACING = 4.4F;
    /** Of a step: lift down for the next tray, up with it; last tray down, its lift back up; trays along. */
    private static final float FETCHED = 0.035F, RISEN = 0.08F, SINKS = 0.845F, SUNKEN = 0.885F, MOVES = 0.92F;
    private static final float PLATEN = 1.9F;
    /** Strip out of its roller: stub, across the tray, m; coil turns whole facets of its 18. */
    private static final float STUB = 0.16F, STRIP = 1.54F, DRAWN = 0.135F, COIL = 11 * Mth.TWO_PI / 18;
    /** Filler's place between trays, off the middle of the tray. */
    private static final float HOME_X = 0.82F, HOME_Z = -DEEP / 2, LEAVES = 0.85F, BACK = 0.98F, RETRACTED = 0.35F;
    private static final float BOOM_Y = 2.95F, FILLER_Y = 2.42F, HANGS = 0.3F;
    private static final int HOSES = 10;
    /** Of the tray on the monitor. */
    private static final int MAP_COLUMNS = 12, MAP_ROWS = 6, BRASS = 0xFFC88C00;

    public AmmoPressRenderer(BlockEntityRendererProvider.Context context) {
        super("ammo_press", DISPLAY, AmmoPressMachine.MONITOR_SIDE,
                AmmoPressMachine.MONITOR_UP, AmmoPressMachine.MONITOR_BACK, 6, 5);
    }

    @Nullable
    private static ResourceLocation round(ItemStack stack) {
        var kind = AmmoItems.variantOf(stack);
        return kind == null ? null : kind.id();
    }

    private static float gap(ResourceLocation round) {
        return Math.max(GAP, AmmoModels.casingRadius(round) * SPACING);
    }

    private static float length(@Nullable ResourceLocation round) {
        return round == null ? 0 : Ammo.calibre(Ammo.variant(round).calibre()).overallMm() / 1000;
    }

    private static float filled(float clock) {
        return Math.clamp((clock - AmmoPressMachine.FILL_FROM) / (AmmoPressMachine.FILL_TO - AmmoPressMachine.FILL_FROM), 0, 1);
    }

    private static float x(int tray, float clock) {
        return tray == TRAYS.length - 1 ? TRAYS[tray] : TRAYS[tray] - STEP * ease(clock, MOVES, 1);
    }

    private static float y(int tray, float clock) {
        return tray == 0 ? -SUNK * (1 - ease(clock, FETCHED, RISEN)) : tray == TRAYS.length - 1 ? -SUNK * ease(clock, SINKS, SUNKEN) : 0;
    }

    private static float lift(int tray, float clock) {
        return tray == 0 ? clock < FETCHED ? -SUNK * ease(clock, 0, FETCHED) : y(0, clock) : y(tray, clock) + SUNK * ease(clock, SUNKEN, MOVES);
    }

    /** Travel of a platen onto the rounds of a tray. */
    private static float stroke(ItemStack rounds, float clock, float at) {
        return rounds.isEmpty() ? 0 : Math.min(0, POCKET + length(round(rounds)) - PLATEN) * press(clock, at);
    }

    /** Off the middle of the tray: x, height of the nozzle, z. */
    private static Vector3f filler(@Nullable ResourceLocation round, float clock) {
        Vector3f home = new Vector3f(HOME_X, RETRACTED, HOME_Z);
        if (round == null) {
            return home;
        }
        float gap = gap(round), rows = Mth.floor(WIDE / gap), row = Math.min(rows - 1E-3F, filled(clock) * rows), along = row % 2;
        float step = Math.max(0, Mth.floor(row) + ease(Mth.frac(row), 0, 0.15F) - 1);
        Vector3f work = new Vector3f(((rows - 1) / 2 - step) * gap, Ammo.calibre(Ammo.variant(round).calibre()).caseLengthMm() / 1000,
                (along < 1 ? along * 2 - 1 : 3 - along * 2) * DEEP / 2);
        return home.lerp(work, ease(clock, 0, AmmoPressMachine.FILL_FROM) * (1 - ease(clock, LEAVES, BACK)));
    }

    /** Between boom and filler. */
    private static Vector3f hose(Vector3f filler, float t) {
        float u = 1 - t, down = BOOM_Y - (BOOM_Y - FILLER_Y) * t * t * (3 - 2 * t) - HANGS * t * u * u + HANGS * t * t * u;
        float over = t * t * (3 - 2 * t);
        return new Vector3f(TRAYS[1] + filler.x * over, down, TRAY_Z + filler.z * over);
    }

    /** 0 = up, 1 = on the tray. */
    private static float press(float clock, float at) {
        return clock < at ? Mth.square(Math.clamp((clock - at + 0.09F) / 0.09F, 0, 1)) : 1 - ease(clock, at + 0.03F, at + 0.14F);
    }

    @Override
    boolean pose(AmmoPressMachine press, float partialTick, String node, Matrix4f at) {
        float clock = press.getLine().getClock(press, partialTick);
        ResourceLocation filling = round(press.getLine().at(1));
        switch (node) {
            case "tray0", "tray1", "tray2" -> {
                int tray = node.charAt(4) - '0';
                at.translate(x(tray, clock) - TRAYS[tray], y(tray, clock), 0);
            }
            case "lift0" -> at.translate(0, lift(0, clock), 0);
            case "lift2" -> at.translate(0, lift(2, clock), 0);
            case "ram" -> at.translate(0, stroke(press.getLine().at(0), clock, AmmoPressMachine.HIT), 0);
            case "seater" -> at.translate(0, stroke(press.getLine().at(2), clock, AmmoPressMachine.SEATED), 0);
            case "coil" -> at.rotateX(press.getLine().at(0).isEmpty() ? 0 : COIL * ease(clock, RISEN, DRAWN));
            case "strip" -> at.scale(1, 1, press.getLine().at(0).isEmpty() || clock >= AmmoPressMachine.HIT ? STUB : Mth.lerp(ease(clock, RISEN, DRAWN), STUB, STRIP));
            case "gantry" -> at.translate(filler(filling, clock).x, 0, 0);
            case "filler" -> at.translate(filler(filling, clock).mul(1, 0, 1));
            case "nozzle" -> at.translate(filler(filling, clock));
            default -> {
                if (node.startsWith("hose")) {
                    int k = Integer.parseInt(node.substring(4));
                    Vector3f filler = filler(filling, clock), low = hose(filler, 1 - (float) k / HOSES), way = hose(filler, 1 - (k + 1F) / HOSES).sub(low);
                    at.translation(low).rotate(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(way).normalize())).scale(1, way.length() * HOSES / (BOOM_Y - FILLER_Y), 1);
                }
            }
        }
        return true;
    }

    @Override
    void more(AmmoPressMachine press, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float clock = press.getLine().getClock(press, partialTick);
        for (int tray = 0; tray < TRAYS.length; tray++) {
            ResourceLocation round = round(press.getLine().at(tray));
            if (round == null || tray == 0 && clock < AmmoPressMachine.HIT) {
                continue;
            }
            GemRenderGltfModel shell = AmmoModels.casing(round), whole = AmmoModels.cartridge(round);
            if (shell == null || whole == null) {
                continue;
            }
            float gap = gap(round);
            int rows = Mth.floor(WIDE / gap), deep = Mth.floor(DEEP / gap);
            boolean seated = tray == 2 && clock >= AmmoPressMachine.SEATED;
            for (int row = 0; row < rows; row++) {
                boolean powder = tray == 2 || tray == 1 && row < filled(clock) * rows;
                Matrix4f at = new Matrix4f(pose.last().pose()).translate(x(tray, clock) + ((rows - 1) / 2F - row) * gap, POCKET - 0.004F + y(tray, clock), TRAY_Z);
                RoundRows.draw(seated ? whole : shell, powder && !seated, deep, gap, at, light);
            }
        }
    }

    private static void paint(Panel panel, AmmoPressMachine press) {
        ItemStack making = press.getMaking();
        ResourceLocation round = round(making);
        panel.well(4, 15, 120, 84);
        panel.text(8, 19, making.isEmpty() ? "--" : making.getHoverName().getString(), 14, Panel.CYAN);
        int full = press.isRunning() ? Math.round(filled(press.getJob(0)) * MAP_COLUMNS * MAP_ROWS) : 0;
        for (int i = 0; i < MAP_COLUMNS * MAP_ROWS; i++) {
            int x = 10 + i % MAP_COLUMNS * 9, y = 31 + i / MAP_COLUMNS * 9, rim = i < full ? Panel.AMBER : Panel.OFF;
            panel.fill(x + 1, y, 5, 7, rim);
            panel.fill(x, y + 1, 7, 5, rim);
            panel.fill(x + 1, y + 1, 5, 5, i < full ? BRASS : Panel.BLACK);
        }
        if (round != null) {
            panel.text(8, 88, I18n.get("wfcore.ammo_press.screen.tray"), Panel.CYAN);
            panel.right(120, 88, Integer.toString(Mth.floor(WIDE / gap(round)) * Mth.floor(DEEP / gap(round))), Panel.LIME);
        }
        MonitorDisplay.outer(panel, "wfcore.gun_table.screen.job", press.getJob(0), 0, Panel.FILL);
        MonitorDisplay.state(panel, press.isRunning() ? "wfcore.gun_table.screen.running" : "wfcore.mill.screen.idle", press.isRunning() ? Panel.GREEN : Panel.GREY);
    }
}
