package com.norwood.wfcore.power.engine;

import com.gregtechceu.gtceu.api.data.chemical.material.Material;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;

import com.norwood.wfcore.power.desk.MotorDesk;
import com.norwood.wfcore.power.desk.MotorDeskPainter;

import java.util.HashMap;
import java.util.Map;

/** Desk shared by the engines. */
final class EnginePanel {

    interface Engine {

        EngineReadout readout();

        /** Site temperature, °C. */
        int site();

        /** What the site does to the engine, a line each, every one after a line break. */
        default Component climate() {
            return Component.empty();
        }

        int timing();

        int charge();

        void setTiming(int degrees);

        void setCharge(int hundredths);

        boolean isWorkingEnabled();

        void setWorkingEnabled(boolean enabled);

        /** Air-cooled, and nothing to mend: no such lamps and buttons. */
        default boolean simple() {
            return false;
        }

        void repair();

        void unload();
    }

    private static final int CELL = 25, SHAFT = 6;

    private EnginePanel() {}

    static MotorDesk desk(Engine engine, Component title, PanelSyncManager sync) {
        double fullSpeed = EngineContent.MAX_RPM.get(), fullHeat = EngineContent.SEIZE_TEMPERATURE.get();
        MotorDesk desk = new MotorDesk(title, sync)
                .dial("speed", () -> engine.readout().rpm() + " rpm", () -> engine.readout().rpm() / fullSpeed, () -> 1.01, () -> -1,
                        () -> line("output", engine.readout().eu(), engine.readout().rpm()))
                .dial("block", () -> engine.readout().temperature() + " °C", () -> engine.readout().temperature() / fullHeat,
                        () -> EngineContent.WARNING_TEMPERATURE.get() / fullHeat, () -> -1,
                        () -> line("heat", engine.readout().temperature(), engine.readout().exhaust()).append("\n").append(Component.translatable("wfcore.power.climate.site", engine.site())).append(engine.climate()))
                .dial("exhaust", () -> engine.readout().exhaust() + " °C", () -> 0.8 * engine.readout().exhaust() / weakest(engine.readout()), () -> 0.8, () -> -1,
                        () -> MotorDesk.label("exhaust_limit", engine.readout().exhaust(), (int) weakest(engine.readout())))
                .readouts(() -> Component.literal(engine.readout().eu() + " EU/t"), () -> fuel(engine.readout()))
                .status(() -> status(engine))
                .alarm("knock", () -> engine.readout().knock() > 0)
                .alarm("no_oil", () -> !engine.readout().lubricated())
                .setting("timing", MotorDesk.MAIN, MotorDesk.FIRST_ROW, 78, () -> MotorDesk.label("timing", engine.timing()),
                        () -> engine.setTiming(engine.timing() - 1), () -> engine.setTiming(engine.timing() + 1), engine::climate)
                .setting("charge", MotorDesk.MAIN + 81, MotorDesk.FIRST_ROW, 78, () -> MotorDesk.label("charge", "%.2f".formatted(engine.charge() / 100.0)),
                        () -> engine.setCharge(engine.charge() - 5), () -> engine.setCharge(engine.charge() + 5))
                .startStop(MotorDesk.SECOND_ROW, 37, engine::isWorkingEnabled, () -> engine.setWorkingEnabled(true), () -> engine.setWorkingEnabled(false));
        if (engine.simple()) {
            desk.caution("no_set", () -> engine.readout().limits(0) == null);
        } else {
            desk.alarm("no_water", () -> !engine.readout().cooled()).alarm("blown", () -> blown(engine.readout()))
                    .button("repair", MotorDesk.MAIN + 80, MotorDesk.SECOND_ROW, 38, engine::repair);
        }
        return desk.caution("no_fuel", () -> engine.isWorkingEnabled() && engine.readout().fuel() == null);
    }

    /** The block from above, one cell a cylinder; slots of one slice sit side by side. */
    static void bank(MotorDesk desk, Engine engine, int slots) {
        int rows = (slots + 1) / 2, height = Math.min(24, 100 / rows), top = (MotorDesk.SIDE_HEIGHT - height * rows) / 2;
        desk.child(new ParentWidget<>().size(SHAFT, height * rows).background((ctx, x, y, w, h, theme) -> MotorDeskPainter.shaft(ctx.getGraphics(), x, y, h)),
                4 + CELL, top);
        Map<Material, ItemStack> sets = new HashMap<>();
        for (int i = 0; i < slots; i++) {
            int slot = i;
            ParentWidget<?> cell = new ParentWidget<>().size(CELL, height - 1);
            cell.background((ctx, x, y, w, h, theme) -> MotorDeskPainter.cylinder(ctx.getGraphics(), x, y, w, h, set(sets, engine.readout().limits(slot)), slot % 2 == 0, engine.readout().wear(slot), cell.isHovering()));
            desk.child(cell.tooltipDynamic(tip -> {
                tip.addLine(Text.of(line("probe.cylinder", slot + 1)));
                tip.addLine(Text.of(fitted(engine.readout(), slot)));
            }).tooltipAutoUpdate(true), 4 + slot % 2 * (CELL + SHAFT), top + slot / 2 * height);
        }
    }

    private static ItemStack set(Map<Material, ItemStack> sets, EngineContent.Limits limits) {
        return limits == null ? ItemStack.EMPTY : sets.computeIfAbsent(limits.material(), material -> EngineCylinderItem.of(EngineContent.CYLINDER.get(), material));
    }

    static Component fitted(EngineReadout readout, int slot) {
        int wear = readout.wear(slot);
        if (wear < -1) return line("probe.blown").withStyle(ChatFormatting.RED);
        EngineContent.Limits limits = readout.limits(slot);
        return limits == null ? line("probe.empty") : line("probe.fitted", limits.material().getLocalizedName(), wear);
    }

    private static Component status(Engine engine) {
        EngineReadout readout = engine.readout();
        if (readout.temperature() >= EngineContent.WARNING_TEMPERATURE.get()) return line("warning").withStyle(ChatFormatting.RED);
        if (!readout.lubricated()) return line("dry_lube").withStyle(ChatFormatting.RED);
        if (!readout.cooled()) return line("dry_coolant").withStyle(ChatFormatting.RED);
        if (readout.knock() > 0) return line("knock", readout.knock()).withStyle(ChatFormatting.RED);
        if (blown(readout)) return line("probe.blown").withStyle(ChatFormatting.RED);
        if (readout.cranking()) return line("cold_start").withStyle(ChatFormatting.YELLOW);
        if (!engine.isWorkingEnabled()) return MotorDesk.label("stopped").copy().withStyle(ChatFormatting.GRAY);
        if (engine.simple() && readout.limits(0) == null) return line("probe.empty").withStyle(ChatFormatting.GOLD);
        if (readout.fuel() == null) return line("no_fuel").withStyle(ChatFormatting.GOLD);
        MutableComponent traits = Component.empty();
        for (Component trait : readout.fuelTraits()) traits.append(traits.getSiblings().isEmpty() ? "" : ", ").append(trait);
        return traits.getSiblings().isEmpty() ? line("smooth").withStyle(ChatFormatting.GREEN) : traits;
    }

    private static Component fuel(EngineReadout readout) {
        return readout.fuel() == null ? line("no_fuel") : readout.fuel().getFluidType().getDescription();
    }

    private static boolean blown(EngineReadout readout) {
        for (int i = 0; i < readout.slots(); i++) if (readout.wear(i) < -1) return true;
        return false;
    }

    /** Least heat limit of the fitted cylinders, °C. */
    private static double weakest(EngineReadout readout) {
        double least = Double.MAX_VALUE;
        for (int i = 0; i < readout.slots(); i++) {
            EngineContent.Limits limits = readout.limits(i);
            if (limits != null) least = Math.min(least, limits.heat());
        }
        return least == Double.MAX_VALUE ? 1000 : least;
    }

    private static MutableComponent line(String key, Object... args) {
        return Component.translatable("wfcore.power.engine." + key, args);
    }
}
