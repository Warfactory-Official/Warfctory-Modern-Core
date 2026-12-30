package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.climate.Climate;
import com.norwood.wfcore.sensor.client.MotorLoop;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

import static com.norwood.wfcore.power.heat.StirlingContent.*;

/** Power from the difference between the fire and the air. Pressure takes more heat through; heat and pressure together burst the hot end. */
public class StirlingMachine extends HeatUserMachine {

    public static final String[][] SLICES = { { "CSC", "HHH", "AAA" }, { "CCC", "HHH", "AAA" }, { "CCC", "HHH", "AAA" } };
    public static final int MOST_BAR = 8, HEADS = 2;
    /** Indices of {@link #readout}; BAR and OUTPUT in tenths, SPEED, STRAIN, SHARE and EFFICIENCY in thousandths, LEFT in seconds until it bursts. */
    public static final int CELSIUS = 0, LIMIT = 1, BAR = 2, OUTPUT = 3, SPEED = 4, STRAIN = 5, SHARE = 6, STATE = 7, EFFICIENCY = 8, LEFT = 9;
    /** Values of STATE. */
    public static final int RUNNING = 0, OFF = 1, NO_PLUNGER = 2, NO_BED = 3, COLD = 4, STARVED = 5, TOO_HOT = 6, NO_PRESSURE = 7, WARMING_UP = 8;
    /** Order of {@link #needles}. */
    public static final int HEAT_DIAL = 0, BAR_DIAL = 1, POWER_DIAL = 2, SHARE_GLASS = 3, SWITCH = 4;
    /** EU/t at the end of the power dial. */
    public static final int POWER_SCALE = 20;
    private static final double WARM_UP = 0.25, TURNING = 0.2, ENOUGH = 0.85, HEAD_X = -1.2, HEAD_Y = 1.78, HEAD_Z = 1.14;
    private static final int RECOVERY = 600, WEAR_BITS = 8, WEAR_MASK = (1 << WEAR_BITS) - 1;
    /** Radians a tick at full speed. */
    private static final float TURN = 0.3F;

    @SaveField
    private final NotifiableItemStackHandler plunger;
    @SaveField
    private double celsius = Double.NaN;
    @SaveField
    private double bar, speed, strain;
    private double carry, owed, made, taken, wanted;
    private double air;

    /** Bar the handwheel is set to. */
    @SaveField
    @SyncToClient
    private int pressure = 4;
    /** Metal index above the low byte, percent worn in it. */
    @SyncToClient
    private int fitted;
    @SyncToClient
    private int[] readout = new int[10];

    /** Client side. */
    public final Needles needles = new Needles();
    private float angle, lastAngle;

    public StirlingMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "H");
        plunger = attachTrait(new NotifiableItemStackHandler(1, IO.NONE, IO.NONE));
    }

    @Override
    public DeskControl control() {
        return DeskControl.LEVER;
    }

    public int readout(int index) {
        return readout[index];
    }

    public int pressure() {
        return pressure;
    }

    public double speed() {
        return speed;
    }

    public void setPressure(int value) {
        pressure = Mth.clamp(value, 0, MOST_BAR);
        sync("pressure");
    }

    public NotifiableItemStackHandler plungerSlot() {
        return plunger;
    }

    /** What is fitted, either side. */
    @Nullable
    StirlingContent.Metal metal() {
        return StirlingContent.metal(isRemote() ? fitted >> WEAR_BITS : packed() >> WEAR_BITS);
    }

    /** Percent. */
    int worn() {
        return fitted & WEAR_MASK;
    }

    /** ARGB of the metal fitted, 0 = none. */
    public int color() {
        StirlingContent.Metal metal = metal();
        return metal == null ? 0 : metal.material().getMaterialARGB();
    }

    private int packed() {
        ItemStack stack = plunger.getStackInSlot(0);
        StirlingContent.Metal metal = StirlingContent.metal(stack);
        return metal == null ? 0 : metal.index() << WEAR_BITS | 100 * stack.getDamageValue() / Math.max(1, stack.getMaxDamage());
    }

    void plungerChanged() {
        strain = 0;
        fitted = packed();
        sync("fitted");
    }

    /** The flywheels stand still; either side. */
    public boolean stopped() {
        return isRemote() ? readout[SPEED] == 0 : speed == 0;
    }

    /** Point of the model, x counted right from its middle, z back from its front. */
    private Vec3 point(double x, double y, double z) {
        Direction right = getFrontFacing().getClockWise(), back = getFrontFacing().getOpposite();
        return base().getBottomCenter().add(right.getStepX() * x + back.getStepX() * (z - 1.5), y, right.getStepZ() * x + back.getStepZ() * (z - 1.5));
    }

    public Vec3 head(int side) {
        return point(HEAD_X, HEAD_Y, 1.5 + (2 * side - 1) * HEAD_Z);
    }

    /** Casing the hot end lies in. */
    public BlockPos headBlock(int side) {
        return cell(0, 1, 2 * side);
    }

    public float angle(float partialTick) {
        return Mth.lerp(partialTick, lastAngle, angle);
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (isRemote()) return;
        air = Climate.ambient(getLevel(), base());
        if (Double.isNaN(celsius)) celsius = air;
        fitted = packed();
        sync("fitted");
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        needles.move(readout[CELSIUS] / BoilerDesk.DIAL, readout[BAR] / 10F / MOST_BAR, readout[OUTPUT] / 10F / POWER_SCALE, readout[SHARE] / 1000F, isWorkingEnabled() ? 1 : 0);
        float turning = readout[SPEED] / 1000F;
        lastAngle = angle;
        angle += TURN * turning;
        if (angle >= Mth.TWO_PI) {
            angle -= Mth.TWO_PI;
            lastAngle -= Mth.TWO_PI;
        }
        MotorLoop.keep(this, WFSounds.STIRLING_RUN.get(), base().above(), 1, () -> isFormed() && turning > 0 ? 0.4 + 0.6 * turning : 0);
        if (!isFormed()) return;
        StirlingControls.keep(this);
        if (readout[SHARE] > 0 && getLevel().random.nextInt(4) == 0) {
            Vec3 at = head(getLevel().random.nextInt(HEADS));
            getLevel().addParticle(ParticleTypes.SMALL_FLAME, at.x + 0.1 * getLevel().random.nextGaussian(), at.y - 0.42, at.z + 0.1 * getLevel().random.nextGaussian(), 0, 0.012, 0);
        }
    }

    @Override
    protected boolean showsRunning() {
        return speed >= TURNING;
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        age++;
        StirlingContent.Metal metal = metal();
        boolean on = isWorkingEnabled() && metal != null;
        if (metal == null) bar = 0;
        else if (bar > pressure) bar = Math.max(pressure, bar - 2 * FILLING.get());
        else if (on) bar = Math.min(pressure, bar + FILLING.get());

        HeaterMachine bed = bed(level);
        double asked = on ? HEAT.get() * bar * Math.max(WARM_UP, speed) : 0;
        double got = asked > 0 && bed != null ? bed.drawHeat(asked) : 0;
        celsius += ((got > 0 ? StirlingSim.hotEnd(bed.temperature(), air, got, asked) : air) - celsius) / WARMING.get();
        speed = HeatSim.spin(speed, on && bar >= 1 ? StirlingSim.speed(celsius - air, STALL.get(), FULL.get()) : 0, INERTIA.get());
        double efficiency = StirlingSim.efficiency(celsius, air, QUALITY.get());
        double work = speed >= TURNING ? got * efficiency + carry : 0;
        long eu = (long) work;
        carry = work - eu;
        if (eu > 0) hatches.generate(eu);
        made += eu;
        taken += got;
        wanted += asked;

        double limit = metal == null ? 0 : StirlingSim.limit(metal.heat(), bar, DERATING.get());
        boolean over = metal != null && celsius > limit;
        if (over) {
            strain += (1 + (celsius - limit) / BURST_RUSH.get()) / (20 * BURST_SECONDS.get());
            if (age % 20 == 0) voices.play(level, headBlock(age / 20 % HEADS), WFSounds.BOILER_VALVE.get(), 72, (float) (0.4 + strain));
            if (strain >= 1) {
                burst(level);
                over = false;
            }
        } else {
            strain = Math.max(0, strain - 1.0 / RECOVERY);
        }
        if (speed >= TURNING) wear(level, speed / 20);
        if (age % SYNC_PERIOD == 0) report(bed, on, over, limit, efficiency);
    }

    private void wear(ServerLevel level, double seconds) {
        owed += seconds;
        if (owed < 1) return;
        owed--;
        ItemStack stack = plunger.getStackInSlot(0).copy();
        if (stack.isEmpty()) return;
        stack.setDamageValue(stack.getDamageValue() + 1);
        boolean spent = stack.getDamageValue() >= stack.getMaxDamage();
        plunger.setStackInSlot(0, spent ? ItemStack.EMPTY : stack);
        if (spent) level.playSound(null, headBlock(0), SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 1.5F, 0.7F);
    }

    private void burst(ServerLevel level) {
        plunger.setStackInSlot(0, ItemStack.EMPTY);
        plungerChanged();
        bar = 0;
        for (int side = 0; side < HEADS; side++) {
            Vec3 at = head(side);
            level.explode(null, at.x, at.y + 0.7, at.z, (float) BLAST.get(), Level.ExplosionInteraction.NONE);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 20, 0.3, 0.3, 0.3, 0.05);
            level.playSound(null, BlockPos.containing(at), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 3, 0.7F);
        }
        level.playSound(null, base().above(), WFSounds.BOILER_BURST.get(), SoundSource.BLOCKS, 3, 1.3F);
    }

    private void report(@Nullable HeaterMachine bed, boolean on, boolean over, double limit, double efficiency) {
        double share = wanted == 0 ? 0 : taken / wanted;
        int state = metal() == null ? NO_PLUNGER : over ? TOO_HOT : !on ? OFF : bed == null ? NO_BED : pressure == 0 ? NO_PRESSURE :
                taken == 0 ? COLD : speed < TURNING ? WARMING_UP : share < ENOUGH ? STARVED : RUNNING;
        int[] next = { (int) Math.round(celsius), (int) Math.round(limit), (int) Math.round(10 * bar), (int) Math.round(10 * made / SYNC_PERIOD), (int) Math.round(1000 * speed),
                (int) Math.round(1000 * strain), (int) Math.round(1000 * share), state,
                (int) Math.round(1000 * efficiency), over ? (int) Math.ceil(BURST_SECONDS.get() * (1 - strain) / (1 + (celsius - limit) / BURST_RUSH.get())) : 0 };
        made = taken = wanted = 0;
        if (packed() != fitted) {
            fitted = packed();
            sync("fitted");
        }
        if (Arrays.equals(next, readout)) return;
        readout = next;
        sync("readout");
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(BoilerDesk.WIDTH, BoilerDesk.HEIGHT).margin(4, 2)
                .child(StirlingDesk.build(this, syncManager))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(6, 6).setEnabledIf(box -> !isFormed())));
    }
}
