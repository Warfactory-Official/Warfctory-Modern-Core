package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTBlocks;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.api.distmarker.Dist;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.HeatSource;
import com.norwood.wfcore.power.PlacementQuirk;
import com.norwood.wfcore.power.client.ChimneySmoke;
import com.norwood.wfcore.sensor.client.MotorLoop;

import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import static com.norwood.wfcore.power.heat.HeatContent.*;

/** Turns fuel into heat for the machine standing on it. The level sets the burn rate. */
public abstract class HeaterMachine extends HeatMachine implements HeatSource {

    /** Indices of {@link #readout}; MADE and LIMIT in EU/t, STORED and FUEL in thousandths. */
    public static final int MADE = 0, LIMIT = 1, STORED = 2, FUEL = 3, STATE = 4;
    /** Values of STATE. */
    public static final int RUNNING = 0, OFF = 1, TURNED_DOWN = 2, NO_FUEL = 3, UNUSED = 4, TOO_HIGH = 5;
    /** Ticks nothing asked for heat, and ticks of a period the fire was held back for want of room, that count. */
    private static final int LEFT_ALONE = 20, WAITED = 3, FARTHEST_CONTROLLER = 2, FLICKER_PERIOD = 220;

    @SaveField
    @SyncToClient
    private int level = 1;
    @SaveField
    private double buffer;
    /** Which way this bed is off; 0 before its first tick. */
    private int temper;
    @SaveField
    protected double fuel;
    private int lastBurnt = -SYNC_PERIOD * 2;
    @SyncToClient
    private boolean burning;
    @SyncToClient
    private int[] readout = new int[5];
    private double period;
    private int waited, lastDrawn, lastHearth = -LEFT_ALONE - 1;
    /** Client side: heat, stored, fuel, switch, level. */
    public final Needles needles = new Needles();

    public final HeatBed kind;
    /** The glowing part is switched on. */
    @SaveField
    protected boolean lit;

    protected HeaterMachine(BlockEntityCreationInfo info, HeatBed kind) {
        super(info, kind.slices, "");
        this.kind = kind;
    }

    /** The formed bed whose core lies under {@code base}. */
    @Nullable
    public static HeaterMachine under(ServerLevel level, BlockPos base) {
        BlockPos under = base.below();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            for (int away = 1; away <= FARTHEST_CONTROLLER; away++) {
                if (level.getBlockEntity(under.relative(side, away)) instanceof HeaterMachine heater && heater.isFormed() && heater.coreTop().equals(under)) return heater;
            }
        }
        return null;
    }

    /** Uppermost block of the core. */
    public BlockPos coreTop() {
        return base().above();
    }

    private void light(boolean on) {
        if (lit == on) return;
        lit = on;
        glow(on);
    }

    protected void glow(boolean on) {
        for (BlockPos pos : cells("F")) {
            if (!getLevel().isLoaded(pos)) continue;
            BlockState state = getLevel().getBlockState(pos);
            if (state.is(kind.glowing.get())) getLevel().setBlock(pos, state.setValue(GTBlockStateProperties.ACTIVE, on), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        if (!isRemote()) light(false);
    }

    public boolean isLit() {
        return isFormed() && isWorkingEnabled() && level > 0 && (burning || buffer > 0);
    }

    /** Degrees Celsius the fire settles at, without its flicker. */
    public double temperature() {
        HeatContent.Fire fire = HeatContent.FIRES.get(kind);
        double share = (level - 1.0) / (maxLevel() - 1);
        return Mth.lerp(share, fire.low().get(), fire.high().get()) + fire.quirk().get() * quirk(temper, level);
    }

    /** How far bed {@code temper} is off at {@code level}, -1 to 1. */
    static double quirk(int temper, int level) {
        double a = (temper & 0xFF) * Math.TAU / 256, b = (temper >> 8 & 0xFF) * Math.TAU / 256;
        return 0.6 * Math.sin(a + 1.1 * level) + 0.4 * Math.sin(b + 2.3 * level);
    }

    /** Share of a step's heat that bed {@code temper} makes at {@code level}. The top step is exact, some boilers need all of it. */
    double output(int temper, int level) {
        return kind == HeatBed.ELECTRIC || level == maxLevel() ? 1 : 1 + HeatContent.OUTPUT_QUIRK.get() * quirk(temper, level);
    }

    /** Degrees the fire is off at {@code time}. */
    public double flicker(long time) {
        return HeatContent.FIRES.get(kind).flicker().get() * Math.sin(Math.TAU * ((time + temper % FLICKER_PERIOD) % FLICKER_PERIOD) / FLICKER_PERIOD);
    }

    public abstract int maxLevel();

    protected abstract double heatPerLevel();

    /** Burns for one tick; returns the heat made, at most {@code wanted}. */
    protected abstract double produce(double wanted);

    /** How full the hatches are with what it burns, 0 to 1. */
    protected abstract double supply();

    public int readout(int index) {
        return readout[index];
    }

    public int getLevelSetting() {
        return level;
    }

    public void setLevelSetting(int value) {
        level = Mth.clamp(value, 0, maxLevel());
        sync("level");
    }

    @Override
    protected boolean showsRunning() {
        return burning;
    }

    public boolean isBurning() {
        return burning;
    }

    @Override
    public double heat() {
        return buffer;
    }

    /** {@link #drawHeat} for work that needs the bed's temperature more than its heat. */
    double drawForHearth(double wanted) {
        lastHearth = age;
        return drawHeat(wanted);
    }

    @Override
    public double drawHeat(double wanted) {
        lastDrawn = age;
        double taken = Math.max(0, Math.min(wanted, buffer));
        buffer -= taken;
        return taken;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        needles.move(readout[MADE] / (float) Math.max(1, readout[LIMIT]), readout[STORED] / 1000F, readout[FUEL] / 1000F, isWorkingEnabled() ? 1 : 0, level / (float) maxLevel());
        if (isFormed() && burning && kind != HeatBed.ELECTRIC) smoke();
        MotorLoop.keep(this, sound().get(), base().above(), 1, () -> burning ? 0.5 + 0.5 * level / maxLevel() : 0);
    }

    /** Up the back, unless what stands on it has a chimney. */
    @OnlyIn(Dist.CLIENT)
    private void smoke() {
        if (getLevel().getBlockState(coreTop().above()).is(GTBlocks.CASING_PRIMITIVE_BRICKS.get())) return;
        Direction back = getFrontFacing().getOpposite();
        int side = getLevel().random.nextBoolean() ? 1 : -1;
        Vec3 at = base().getBottomCenter().add(0, 1.7, 0).relative(back, kind.width / 2.0 + 0.2).relative(back.getClockWise(), side * (kind.width / 2.0 - 0.6));
        ChimneySmoke.keep(this, side, at, 0.1, 0.6F * level / maxLevel(), kind == HeatBed.OIL ? ChimneySmoke.FUMES : ChimneySmoke.COAL);
    }

    @Override
    protected void tickReactor(ServerLevel world) {
        age++;
        if (temper == 0) temper = 1 + (int) Long.remainderUnsigned(PlacementQuirk.at(world, getBlockPos()), 0xFFFF);
        double rate = level * heatPerLevel() * output(temper, level);
        double made = 0;
        buffer = HeatSim.cool(buffer, BUFFER_LOSS.get());
        double room = BUFFER.get() - buffer;
        if (isWorkingEnabled() && rate > 0) {
            made = produce(Math.min(rate, room));
            buffer += made;
            if (made > 0) lastBurnt = age;
            if (rate > room) waited++;
        }
        period += made;
        if (age % SYNC_PERIOD == 0) {
            boolean on = made > 0 || age - lastBurnt < SYNC_PERIOD * 2;
            if (on != lit) {
                if (!on) world.playSound(null, base().above(), WFSounds.METAL_COOL_DOWN.get(), SoundSource.BLOCKS, 1, 1);
                else if (kind == HeatBed.OIL) world.playSound(null, base().above(), WFSounds.OIL_BURNER_LIGHT.get(), SoundSource.BLOCKS, 1.5F, 1);
            }
            light(on);
            if (on != burning) {
                burning = on;
                sync("burning");
            }
            int[] next = { (int) Math.round(period / SYNC_PERIOD), (int) Math.round(maxLevel() * heatPerLevel()), (int) (1000 * Math.min(1, buffer / BUFFER.get())),
                    (int) Math.round(1000 * supply()), state() };
            period = 0;
            waited = 0;
            if (!Arrays.equals(next, readout)) {
                readout = next;
                sync("readout");
            }
        }
    }

    private Supplier<SoundEvent> sound() {
        return switch (kind) {
            case BRICK -> WFSounds.FIRE_PIT_RUN;
            case STEEL -> WFSounds.FIREBOX_RUN;
            case OIL -> WFSounds.OIL_BURNER_RUN;
            case ELECTRIC -> WFSounds.HEATING_COIL_RUN;
        };
    }

    @Override
    public DeskControl control() {
        return switch (kind) {
            case BRICK, OIL -> DeskControl.WHEEL;
            case STEEL -> DeskControl.LEVER;
            case ELECTRIC -> DeskControl.BUTTON;
        };
    }

    private int state() {
        if (!isWorkingEnabled()) return OFF;
        if (level == 0) return TURNED_DOWN;
        if (period == 0) return NO_FUEL;
        if (age - lastDrawn > LEFT_ALONE) return UNUSED;
        return waited >= WAITED && age - lastHearth > LEFT_ALONE ? TOO_HIGH : RUNNING;
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(BoilerDesk.WIDTH, BoilerDesk.HEIGHT).margin(4, 2)
                .child(BedDesk.build(this, syncManager))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(6, 6).setEnabledIf(box -> !isFormed())));
    }
}
