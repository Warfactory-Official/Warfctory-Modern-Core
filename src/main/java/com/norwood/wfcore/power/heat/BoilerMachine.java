package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.api.distmarker.Dist;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.climate.Ground;
import com.norwood.wfcore.power.climate.Site;
import com.norwood.wfcore.reactor.SteamGrade;
import com.norwood.wfcore.sensor.client.MotorLoop;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

import static com.norwood.wfcore.power.heat.HeatContent.*;

/** Water to steam of the chosen grade, or as superheater high pressure to superheated. Bursts when steam cannot leave. */
public class BoilerMachine extends HeatUserMachine {

    /** Indices of {@link #readout}; HEAT and SUPPLY in thousandths. */
    public static final int HEAT = 0, SUPPLY = 1, STATE = 2;
    /** Values of STATE. */
    public static final int RUNNING = 0, OFF = 1, NO_BED = 2, COLD = 3, DRY = 4, BLOCKED = 5, BURST = 6;
    private static final int GROAN_PERIOD = 45, COLD_AFTER = 600;
    private int lastHot = -COLD_AFTER - 1;
    private static final float RUNNING_GLOW = 0.32F, GLOW_STEP = 0.005F;

    public final BoilerKind kind;

    /** Ordinal of the {@link SteamGrade} it makes. */
    @SaveField
    @SyncToClient
    private int grade;
    @SaveField
    private double heat;
    @SaveField
    private int pressure;
    @SaveField
    @SyncToClient
    private boolean burst;

    @SyncToClient
    private int pressurePercent;
    @SaveField
    @SyncToClient
    private int steamRate;
    private double made, supplied;
    /** Steam out of the same heat where it stands. */
    private double steamShare = 1;
    /** What the height does to the steam, tenths of a percent. */
    @SyncToClient
    private int lift;
    @SyncToClient
    private int[] readout = new int[3];
    /** Client side: 0 cold to 1 about to burst. */
    private float glow = -1, lastGlow;
    /** Client side: pressure, steam, heat, supply, valve. */
    public final Needles needles = new Needles();

    public BoilerMachine(BlockEntityCreationInfo info, BoilerKind kind) {
        super(info, kind.slices, "DH");
        this.kind = kind;
        grade = kind.strongest.ordinal();
    }

    public boolean isSuperheater() {
        return kind == BoilerKind.SUPERHEATER;
    }

    public SteamGrade grade() {
        return SteamGrade.values()[grade];
    }

    /** Next weaker grade, after the weakest the strongest again. */
    public void turnGrade() {
        if (isSuperheater()) return;
        grade = grade == 0 ? kind.strongest.ordinal() : grade - 1;
        sync("grade");
    }

    public boolean isBurst() {
        return burst;
    }

    @Override
    public DeskControl control() {
        return switch (kind) {
            case SMALL, BRONZE -> DeskControl.WHEEL;
            case STEEL, SUPERHEATER -> DeskControl.LEVER;
            case TITANIUM, TUNGSTENSTEEL -> DeskControl.BUTTON;
        };
    }

    /** Whether the player picks the steam it makes. */
    public boolean hasGrades() {
        return kind.strongest != SteamGrade.LOW && !isSuperheater();
    }

    public int readout(int index) {
        return readout[index];
    }

    public int getPressurePercent() {
        return pressurePercent;
    }

    public int getSteamRate() {
        return steamRate;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (isRemote() || isSuperheater()) return;
        steamShare = Ground.steam((ServerLevel) getLevel(), base());
        lift = (int) Math.round(1000 * (steamShare - 1));
        sync("lift");
    }

    /** Line after a line break, empty where height does nothing. */
    Component heightLine() {
        return Site.lines(new int[] { lift }, "steam");
    }

    /** Steam at full heat, mB/t. */
    public int fullSteamRate() {
        return (int) Math.round(kind.rate.get() * (1 + lift / 1000.0) / euPerMb());
    }

    public int secondsToBurst() {
        return (int) Math.ceil(BURST_TICKS.get() * (100 - pressurePercent) / 100 / 20);
    }

    private double euPerMb() {
        return isSuperheater() ? superheatCost() : grade().euPerMb;
    }

    public float getGlow(float partialTick) {
        return Mth.lerp(partialTick, lastGlow, Math.max(0, glow));
    }

    @Override
    protected boolean showsRunning() {
        return steamRate > 0;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        needles.move(pressurePercent / 100F, steamRate / (float) Math.max(1, fullSteamRate()), readout[HEAT] / 1000F, readout[SUPPLY] / 1000F, isWorkingEnabled() ? 1 : 0);
        float target = pressurePercent > 0 ? Mth.lerp(pressurePercent / 100F, RUNNING_GLOW, 1) : steamRate > 0 ? RUNNING_GLOW : 0;
        if (glow < 0) glow = target;
        lastGlow = glow;
        glow = burst ? 0 : Mth.approach(glow, target, GLOW_STEP);
        MotorLoop.keep(this, (kind.strongest == SteamGrade.SUPERHEATED ? WFSounds.SUPERHEAT_RUN : WFSounds.BOILER_RUN).get(), base().above(1), 1, () -> steamRate > 0 ? 1 : 0);
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        age++;
        if (burst) {
            if (age % 10 == 0) puff(level, 3);
            if (readout[STATE] != BURST) {
                readout = new int[] { 0, 0, BURST };
                sync("readout");
            }
            return;
        }
        boolean on = isWorkingEnabled();
        double rate = kind.rate.get();
        HeaterMachine bed = bed(level);
        boolean cold = heat < 0.05 * rate && age - lastHot > COLD_AFTER;
        if (on && bed != null) heat += bed.drawHeat(Math.min(rate, 2 * rate - heat));
        if (heat >= 0.05 * rate) {
            if (cold) level.playSound(null, base().above(1), WFSounds.BOILER_WARM_UP.get(), SoundSource.BLOCKS, 1, 1);
            lastHot = age;
        }
        supplied += Math.min(1, (heat + (bed == null ? 0 : bed.heat())) / rate);
        boolean blocked = false, dry = false;
        if (on && heat > 0) {
            SteamGrade grade = grade();
            boolean fed = isSuperheater() ? hatches.available(SteamGrade.HIGH_PRESSURE.fluid()) > 0 :
                    hatches.available(Fluids.WATER) > 0 ||
                            hatches.available(GTMaterials.DistilledWater.getFluid()) > 0;
            blocked = fed && hatches.space(grade.fluid(), 1) == 0;
            dry = !fed;
            if (!blocked) {
                double used = isSuperheater() ? superheat() : boil(grade, Math.min(rate, heat) * steamShare);
                heat = Math.max(0, heat - used / steamShare);
                made += used;
            }
        }
        if (!blocked) heat = HeatSim.cool(heat, IDLE_LOSS.get());

        if (!blocked) pressure = Math.max(0, pressure - 4);
        else if (surroundingsTick(level)) pressure++;
        if (pressure >= BURST_TICKS.asInt()) {
            burstOpen(level);
            return;
        }
        if (blocked && age % GROAN_PERIOD == 0 && level.random.nextFloat() < 0.2F + pressure / BURST_TICKS.get()) {
            level.playSound(null, base().above(1), WFSounds.BOILER_GROAN.get(), SoundSource.BLOCKS, 1.5F, 0.8F + 0.35F * level.random.nextFloat());
        }
        if (pressure > BURST_TICKS.get() / 3 && age % 20 == 0) {
            float share = (float) (pressure / BURST_TICKS.get());
            voices.play(level, base().above(1), WFSounds.BOILER_VALVE.get(), 72, 0.5F + share);
            puff(level, (int) (20 * share));
        }
        if (age % SYNC_PERIOD == 0) {
            int percent = (int) (100 * pressure / BURST_TICKS.get());
            int flow = (int) Math.round(made / euPerMb() / SYNC_PERIOD);
            double filled = isSuperheater() ? hatches.filled(SteamGrade.HIGH_PRESSURE.fluid()) :
                    hatches.filled(Fluids.WATER, GTMaterials.DistilledWater.getFluid());
            int state = !on ? OFF : blocked ? BLOCKED : dry ? DRY : made > 0 ? RUNNING : bed == null ? NO_BED : COLD;
            int[] next = { (int) (1000 * Math.min(1, supplied / SYNC_PERIOD)), (int) Math.round(1000 * filled), state };
            supplied = 0;
            if (!Arrays.equals(next, readout)) {
                readout = next;
                sync("readout");
            }
            made = 0;
            if (percent != pressurePercent || flow != steamRate) {
                pressurePercent = percent;
                steamRate = flow;
                sync("pressurePercent", "steamRate");
            }
        }
    }

    /** A hatch on a chunk border may face pipes that stand still. */
    private boolean surroundingsTick(ServerLevel level) {
        for (var part : getParts()) {
            if (!level.shouldTickBlocksAt(part.getBlockPos().relative(part.getFrontFacing()))) return false;
        }
        return true;
    }

    private static double superheatCost() {
        return SteamGrade.SUPERHEATED.euPerMb - SteamGrade.HIGH_PRESSURE.euPerMb;
    }

    private double superheat() {
        int room = hatches.space(SteamGrade.SUPERHEATED.fluid(), Integer.MAX_VALUE);
        int steam = hatches.available(SteamGrade.HIGH_PRESSURE.fluid());
        int amount = HeatSim.superheat(heat, superheatCost(), steam, room);
        if (amount == 0) return 0;
        hatches.fill(SteamGrade.SUPERHEATED.fluid(), hatches.drain(SteamGrade.HIGH_PRESSURE.fluid(), amount));
        return amount * superheatCost();
    }

    private void puff(ServerLevel level, int count) {
        var top = base().above(height);
        level.sendParticles(ParticleTypes.CLOUD, top.getX() + 0.5, top.getY(), top.getZ() + 0.5, count, 0.8, 0.2, 0.8,
                0.05);
    }

    private void burstOpen(ServerLevel level) {
        burst = true;
        pressure = 0;
        heat = 0;
        pressurePercent = 0;
        steamRate = 0;
        readout = new int[] { 0, 0, BURST };
        sync("burst", "pressurePercent", "steamRate", "readout");
        var at = base().above(1);
        level.explode(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, (float) BURST_BLAST.get(),
                Level.ExplosionInteraction.NONE);
        level.playSound(null, at, WFSounds.BOILER_BURST.get(), SoundSource.BLOCKS, 4, 1);
        puff(level, 80);
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(BoilerDesk.WIDTH, BoilerDesk.HEIGHT).margin(4, 2)
                .child(BoilerDesk.build(this, syncManager))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(6, 6).setEnabledIf(box -> !isFormed())));
    }
}
