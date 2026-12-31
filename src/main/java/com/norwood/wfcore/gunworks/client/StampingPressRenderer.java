package com.norwood.wfcore.gunworks.client;

import com.norwood.wfcore.gunworks.StampDieItem;
import com.norwood.wfcore.gunworks.PowderShape;
import com.norwood.wfcore.common.data.WFItems;
import com.norwood.wfcore.WFCore;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import com.mojang.blaze3d.vertex.PoseStack;
import com.norwood.wfcore.client.render.gltf.DriveBelt;
import com.norwood.wfcore.gunworks.StampingPressMachine;
import com.norwood.wfcore.screen.client.Panel;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public class StampingPressRenderer extends GunworksRenderer<StampingPressMachine> {

    private static final MonitorDisplay<StampingPressMachine> DISPLAY = new MonitorDisplay<>("stamping_press", StampingPressMachine.class, StampingPressRenderer::paint);
    private static final DriveBelt BELT = new DriveBelt("press_belt", 2.1477F);
    private static final float BELT_R = 1.52F;
    /** As in tools/gunworks_models.py. */
    static final float DIE_Z = 1.25F, THROW = 0.25F, ROD = 1.5F, WHEELS = 1.5F / 0.16F;
    private static final float FED = 0.2F, FLYWHEEL = Mth.TWO_PI / StampingPressMachine.STROKE;
    private static final Workpiece.Blank BLANK = new Workpiece.Blank(0.13F, 0.095F, 0.006F, 0.045F, 48);
    /** Pieces move a pitch a stroke: magazine, rollers, die, table; the last row slides into the crate. */
    static final float PITCH = 0.3F, DIE = 0.75F, BED = 2.192F, ROW = 0.23F, EDGE = -1.35F, SLIDE_X = 2.16F, SLIDE_Y = 1.225F;
    static final float SLOPE = (float) Mth.atan2(SLIDE_Y, SLIDE_X), SLIDE = Mth.sqrt(SLIDE_X * SLIDE_X + SLIDE_Y * SLIDE_Y), OFF = 0.85F;
    /** Foot of the slide at the top. */
    private static final float PUNCH = 2.74F, PUNCH_HIGH = 0.6F;
    private static final int WAITING = 9, ROLLER_FACETS = 7;
    /** Pusher back, piles down a blank. */
    private static final float RETURNS = 0.25F, RETURNED = 0.42F, DROPS = 0.45F, DROPPED = 0.49F;
    private static final ItemStack SHEET = new ItemStack(Items.IRON_INGOT);
    private static final Matrix4f[] ABREAST = { new Matrix4f().translation(0, 0, -ROW), new Matrix4f(), new Matrix4f().translation(0, 0, ROW) }, ONE = { new Matrix4f() };
    private static final Matrix4f[][] HEAP = heap();

    public StampingPressRenderer(BlockEntityRendererProvider.Context context) {
        super("stamping_press", DISPLAY,
                StampingPressMachine.MONITOR_SIDE, StampingPressMachine.MONITOR_UP, StampingPressMachine.MONITOR_BACK, 6, 7);
    }

    /** One icon a powder shape, one for all gun parts. */
    public static void registerDieIcons() {
        ItemProperties.register(WFItems.STAMPING_DIE.get(), WFCore.id("die_shape"), (stack, level, entity, seed) -> {
            ResourceLocation shape = StampDieItem.shape(stack);
            if (shape == null) {
                return 0;
            }
            PowderShape powder = PowderShape.of(shape);
            return 1 + (powder == null ? PowderShape.values().length : powder.ordinal());
        });
    }

    /** Turn of the crank, 0 .. 1. */
    private static float crank(StampingPressMachine press, float partialTick) {
        float stroke = press.getStroke(partialTick);
        return press.getShape() == null ? stroke : Math.max(0, (stroke - StampingPressMachine.CLUTCH) / (1 - StampingPressMachine.CLUTCH));
    }

    private static float drop(float stroke) {
        float turn = Mth.TWO_PI * stroke, out = THROW * Mth.sin(turn);
        return THROW * Mth.cos(turn) - THROW + ROD - Mth.sqrt(ROD * ROD - out * out);
    }

    /** By row landed; later rows lie higher. */
    private static Matrix4f[][] heap() {
        RandomSource random = RandomSource.create(7);
        Matrix4f[][] heap = new Matrix4f[StampingPressMachine.CRATE][ABREAST.length];
        for (int i = 0; i < heap.length * ABREAST.length; i++) {
            heap[i / ABREAST.length][i % ABREAST.length] = new Matrix4f()
                    .translation(-3.8F + Mth.randomBetween(random, -0.28F, 0.28F), 0.52F + 0.12F * i / (heap.length * ABREAST.length), DIE_Z + Mth.randomBetween(random, -0.38F, 0.38F))
                    .rotateY(random.nextFloat() * Mth.TWO_PI).rotateX(Mth.randomBetween(random, -0.2F, 0.2F)).rotateZ(Mth.randomBetween(random, -0.15F, 0.15F));
        }
        return heap;
    }

    @Override
    boolean pose(StampingPressMachine press, float partialTick, String node, Matrix4f at) {
        boolean powder = press.getShape() != null;
        float stroke = crank(press, partialTick), turn = Mth.TWO_PI * stroke, up = THROW * Mth.cos(turn), out = THROW * Mth.sin(turn);
        switch (node) {
            case "crank" -> at.rotateX(turn);
            case "rod" -> at.translate(0, up - THROW, out).rotateX((float) Math.asin(out / ROD));
            case "ram" -> at.translate(0, drop(stroke), 0);
            case "stack" -> {
                at.translate(0, -BLANK.high() * ease(stroke, DROPS, DROPPED), 0);
                return !powder;
            }
            case "pusher" -> {
                at.translate(-PITCH * ease(stroke, 0, FED) * (1 - ease(stroke, RETURNS, RETURNED)), 0, 0);
                return !powder;
            }
            case "flywheel" -> at.rotateX(press.getTurned(partialTick) * FLYWHEEL);
            case "pulley" -> at.rotateX(press.getTurned(partialTick) * FLYWHEEL * WHEELS);
            case "sheet" -> {
                return !powder;
            }
            case "hopper" -> {
                return powder;
            }
            case "shoe" -> {
                at.translate(PowderSet.shoe(press.getStroke(partialTick)), 0, 0);
                return powder;
            }
            case "pinion" -> {
                at.rotateZ(PowderSet.shoe(press.getStroke(partialTick)) / PowderSet.PINION);
                return powder;
            }
            case "lit" -> {
                return press.isRunning();
            }
            default -> {
                if (node.startsWith("roller")) {
                    at.rotateZ(Mth.TWO_PI / 8 * ROLLER_FACETS * ease(stroke, 0, FED));
                    return !powder;
                }
            }
        }
        return true;
    }

    /** Blank {@code n} of the row leaving the table, model space. */
    private static Matrix4f leaving(int n, float stroke, Matrix4f lands) {
        if (stroke < FED) {
            return new Matrix4f().translation(EDGE + PITCH * (1 - ease(stroke, 0, FED)), BED, DIE_Z).mul(ABREAST[n]);
        }
        float on = SLIDE * Mth.square(Math.min(1, (stroke - FED) / (OFF - FED)));
        Matrix4f at = new Matrix4f().translation(EDGE - on * Mth.cos(SLOPE), BED - on * Mth.sin(SLOPE), DIE_Z).rotateZ(SLOPE * Math.min(1, on / PITCH)).mul(ABREAST[n]);
        float falls = Math.clamp((stroke - OFF) / (1 - OFF), 0, 1);
        if (falls == 0) {
            return at;
        }
        Vector3f from = at.getTranslation(new Vector3f()), to = lands.getTranslation(new Vector3f());
        Quaternionf turn = at.getUnnormalizedRotation(new Quaternionf()).slerp(lands.getUnnormalizedRotation(new Quaternionf()), falls);
        return new Matrix4f().translation(from.lerp(to, falls)).rotate(turn);
    }

    @Override
    void more(StampingPressMachine press, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        Matrix4f model = pose.last().pose();
        BELT.draw(new Matrix4f(model), press.getTurned(partialTick) * FLYWHEEL * BELT_R, light);
        if (press.getShape() != null) {
            PowderSet.draw(press, press.getStroke(partialTick), PUNCH + drop(crank(press, partialTick)), model, light);
            return;
        }
        ItemStack[] rows = press.getRows(), crate = press.getCrate();
        float stroke = press.getStroke(partialTick), fed = ease(stroke, 0, FED);
        int hit = rows[0].isEmpty() ? 0 : 1;
        ItemStack face = press.getMounted().isEmpty() ? ItemStack.EMPTY : press.getMaking();
        for (int station = 1; station <= Workpiece.STROKES && !face.isEmpty(); station++) {
            Workpiece.of(face, BLANK).draw(station, ABREAST,
                    new Matrix4f(model).translate(DIE - PITCH * station, PUNCH + drop(stroke), DIE_Z).rotateX(Mth.PI).scale(1, PUNCH_HIGH, 1), light);
        }
        for (int i = -WAITING; i < rows.length; i++) {
            ItemStack made = i < 1 ? ItemStack.EMPTY : rows[i - 1];
            if (i > 1 && made.isEmpty()) {
                continue;
            }
            Workpiece.of(made.isEmpty() ? SHEET : made, BLANK).draw(Math.clamp(i - 1 + hit, 0, Workpiece.STROKES), ABREAST,
                    new Matrix4f(model).translate(DIE - PITCH * (i - 1 + fed), BED, DIE_Z), light);
        }
        ItemStack last = rows[rows.length - 1];
        for (int n = 0; n < ABREAST.length && !last.isEmpty(); n++) {
            Workpiece.of(last, BLANK).draw(Workpiece.STROKES, ONE, new Matrix4f(model).mul(leaving(n, stroke, HEAP[press.getLanding()][n])), light);
        }
        for (int row = 0; row < crate.length; row++) {
            if (!crate[row].isEmpty()) {
                Workpiece.of(crate[row], BLANK).draw(Workpiece.STROKES, HEAP[row], new Matrix4f(model), light);
            }
        }
    }

    private static void paint(Panel panel, StampingPressMachine press) {
        panel.well(4, 15, 92, 40);
        panel.text(8, 19, I18n.get("wfcore.mill.screen.job"), Panel.CYAN);
        if (!press.getMaking().isEmpty()) {
            panel.text(8, 30, press.getMaking().getHoverName().getString(), 10, Panel.WHITE);
        }
        panel.bar(8, 42, 84, 8, press.getJob(0), Panel.FILL);
        panel.well(4, 59, 92, 40);
        panel.text(8, 63, I18n.get("wfcore.stamping.screen.strokes"), Panel.CYAN);
        panel.right(92, 80, Integer.toString(press.getStrokes()), Panel.LIME);
        MonitorDisplay.inner(panel, "wfcore.gun_table.screen.job", press.getJob(0), Panel.FILL);
        MonitorDisplay.outer(panel, "wfcore.mill.screen.quality", StampingPressMachine.QUALITY, MonitorDisplay.POOR, Panel.AMBER);
        MonitorDisplay.state(panel, press.isRunning() ? "wfcore.gun_table.screen.running" : "wfcore.mill.screen.idle", press.isRunning() ? Panel.GREEN : Panel.GREY);
    }
}
