package com.norwood.wfcore.power.gas_turbine;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.climate.ClimateMath;
import com.norwood.wfcore.power.climate.Site;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.power.HeatSource;
import com.norwood.wfcore.power.client.ExhaustFx;
import com.norwood.wfcore.power.desk.MotorDesk;
import com.norwood.wfcore.power.desk.MotorDeskPainter;
import com.norwood.wfcore.power.turbine.RotorControls;
import com.norwood.wfcore.power.turbine.RotorHost;
import com.norwood.wfcore.power.turbine.RotorRack;
import com.norwood.wfcore.power.turbine.TurbineRotors;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.client.DeskPaint;
import com.norwood.wfcore.sensor.client.MotorLoop;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BooleanSupplier;

import static com.norwood.wfcore.power.gas_turbine.GasTurbineContent.*;

/** Fuel fluid, two rotors, one shaft. The exhaust heat is free to whoever draws it, else it is lost. */
public class GasTurbineMachine extends ReactorMachine implements HeatSource, RotorHost {

    public static final int COMPRESSOR = 0, TURBINE = 1;
    private static final int SYNC_TICKS = 10;
    private static final double AMBIENT_REFERENCE = 15;

    private final GasTurbineSize size;
    @SaveField
    private final NotifiableItemStackHandler rotors;
    private final RotorRack rack;

    @SaveField
    private int savedPhase, counter;
    @SaveField
    private double shaftRpm, shaftTemp, spool, shaftStress, fuelCredit, powerCarry;
    @SaveField
    @SyncToClient
    private int throttle;

    @SyncToClient
    private int phase, rpm, temp, output, optimum, stress, limit;
    @SyncToClient
    private boolean vented, dry;
    @SyncToClient
    private int[] rotorData = new int[2];
    @SyncToClient
    private String fuelName = "";
    @SyncToClient
    private int site;
    /** What the site does, in tenths: percent of power, °C of flame, percent of start-up time. */
    @SyncToClient
    int[] climate = new int[3];

    private final GasTurbineSim sim = new GasTurbineSim();
    @Nullable
    private ReactorTuning.FluidFuel fuel;
    private double ambient = AMBIENT_REFERENCE;
    private double siteOutput = 1, siteFlame, siteStart = 1;
    private double exhaust;
    private boolean exhaustDrawn;
    private final int[] sent = new int[9];
    private String sentFuel = "";

    private float angle, lastAngle;

    public GasTurbineMachine(BlockEntityCreationInfo info, GasTurbineSize size) {
        super(info, size.slices, "H");
        this.size = size;
        rotors = attachTrait(new NotifiableItemStackHandler(2, IO.NONE, IO.NONE));
        rack = new RotorRack(rotors, size == GasTurbineSize.SMALL);
    }

    public GasTurbineSize size() {
        return size;
    }

    @Override
    public RotorRack rack() {
        return rack;
    }

    @Override
    public int[] rotorData() {
        return rotorData;
    }

    @Override
    public boolean rotorsFree() {
        return phase == 0;
    }

    @Override
    public Vec3 rotorAt(int slot) {
        return along(slot == COMPRESSOR ? size.compressor : size.turbine, size.axis);
    }

    @Override
    public Component rotorName(int slot) {
        return text(slot == COMPRESSOR ? "compressor" : "turbine");
    }

    @Override
    public void rotorsChanged() {
        if (rack.read(rotorData)) syncDataHolder.markClientSyncFieldDirty("rotorData");
        setChanged();
    }

    /** Point over the shaft's column, {@code z} from the controller's face. */
    private Vec3 along(double z, double up) {
        return Vec3.atBottomCenterOf(cell(size.middle, 0, 0)).add(shaft().scale(z - 0.5)).add(0, up, 0);
    }

    private Vec3 shaft() {
        return Vec3.atLowerCornerOf(getFrontFacing().getOpposite().getNormal());
    }

    private BlockPos center() {
        return cell(size.middle, 2, size.slices.length / 2);
    }

    public NotifiableItemStackHandler getRotors() {
        return rotors;
    }

    public GasTurbineSim.Phase getPhase() {
        return GasTurbineSim.Phase.values()[savedPhase];
    }

    public int getOutput() {
        return output;
    }

    public int getRpm() {
        return rpm;
    }

    public double getStress() {
        return shaftStress;
    }

    public int getThrottle() {
        return throttle;
    }

    public int color(int slot) {
        return RotorRack.color(rotorData, slot);
    }

    /** On the client. */
    public boolean isBurning() {
        return phase == GasTurbineSim.Phase.RUNNING.ordinal() ||
                phase == GasTurbineSim.Phase.STARTING.ordinal() && temp > site;
    }

    public boolean isVented() {
        return vented;
    }

    public void adjustThrottle(int steps) {
        throttle = Mth.clamp(throttle + steps, 0, MAX_THROTTLE.asInt());
        syncDataHolder.markClientSyncFieldDirty("throttle");
        setChanged();
    }

    /** Rotor angle of the client, radians. */
    public float getAngle(float partialTick) {
        return Mth.lerp(partialTick, lastAngle, angle);
    }

    @Override
    public double heat() {
        return exhaust;
    }

    @Override
    public double drawHeat(double wanted) {
        double given = Math.min(wanted, exhaust);
        exhaust -= given;
        if (given > 0) exhaustDrawn = true;
        return given;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (isRemote()) return;
        Site at = Site.at(getLevel(), cell(size.middle, 1, size.slices.length / 2 + 1));
        ambient = at.celsius();
        double most = COLD_MAX.get();
        siteOutput = Math.clamp(ClimateMath.turbineOutput(ambient, AMBIENT_REFERENCE, COLD_PER_DEGREE.get(), most) - (at.humid() ? HUMID_LOSS.get() : 0), 1 - most, 1 + most);
        siteFlame = (at.beyond() == 0 ? 0 : ambient - 20) - (at.humid() ? HUMID_FLAME.get() : 0);
        siteStart = 1 + Math.min(FROST_START_MAX.get(), at.frost() * FROST_START.get());
        climate = new int[] { (int) Math.round(1000 * (siteOutput - 1)), (int) Math.round(10 * siteFlame), (int) Math.round(1000 * (siteStart - 1)) };
        syncDataHolder.markClientSyncFieldDirty("climate");
        site = (int) Math.round(ambient);
        syncDataHolder.markClientSyncFieldDirty("site");
        fuel = null;
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        exhaust = 0;
        if (!isRemote() && savedPhase != 0) savedPhase = GasTurbineSim.Phase.STOPPING.ordinal();
        spool = 0;
    }

    @Override
    protected boolean isReacting() {
        return savedPhase == GasTurbineSim.Phase.RUNNING.ordinal() ||
                savedPhase == GasTurbineSim.Phase.STARTING.ordinal();
    }

    @Override
    protected boolean inDanger() {
        return shaftStress >= WARN.get();
    }

    private void chooseFuel() {
        if (fuel != null && hatches.available(fuel.fluid()) > 0) return;
        for (ReactorTuning.FluidFuel row : TUNING.fluidFuels()) {
            if (hatches.available(row.fluid()) > 0) {
                if (fuel != null) fuelCredit = 0;
                fuel = row;
                return;
            }
        }
    }

    double siteOutput() {
        return siteOutput;
    }

    @Nullable
    private GasTurbineSim.Spec spec() {
        if (rack.read(rotorData)) syncDataHolder.markClientSyncFieldDirty("rotorData");
        TurbineRotors.Metal in = rack.metal(COMPRESSOR), out = rack.metal(TURBINE);
        if (in == null || out == null) return null;
        double efficiency = EFFICIENCY.get() * (1 + (out.stats().getEfficiency() - 100) * EFFICIENCY_PER_POINT.get());
        double idle = IDLE_SHARE.get() * 100 / in.stats().getEfficiency();
        double flame = (fuel == null ? FLAME.fallback() : fuel.row().get(FLAME)) + siteFlame;
        return new GasTurbineSim.Spec(size.air(in.stats().getPower(), in.flow()), size.power(out.stats().getPower(), out.flow()), efficiency, idle,
                GasTurbineSize.flameLimit(out.material().getBlastTemperature(), out.extraHeat()), flame, siteOutput(), out.tolerance());
    }

    /** Heavy rotors answer slower, weak ones fail sooner. */
    private GasTurbineSim.Rates rates() {
        TurbineRotors.Metal in = rack.metal(COMPRESSOR), out = rack.metal(TURBINE);
        double inertia = (in.inertia() + out.inertia()) / 2;
        return new GasTurbineSim.Rates((int) Math.round(IGNITION.get() + (STARTUP.get() - IGNITION.get()) * Math.sqrt(inertia) * siteStart), IGNITION.asInt(), SPOOL.get() / inertia, RPM_RATE.get() / inertia,
                TEMP_RATE.get(), IDLE_TEMP.get(), RICH_TEMP.get(), OVERFEED.get(), STRESS_TICKS.get() * out.throwLimit(), EXHAUST.get());
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        vented = exhaust > 0 && !exhaustDrawn;
        exhaustDrawn = false;
        boolean sync = getOffsetTimer() % SYNC_TICKS == 0;
        GasTurbineSim.Phase before = getPhase();
        if (before == GasTurbineSim.Phase.OFF && !sync) return;

        sim.phase = before;
        sim.counter = counter;
        sim.rpm = shaftRpm;
        sim.temp = before == GasTurbineSim.Phase.OFF ? ambient : shaftTemp;
        sim.spool = spool;
        sim.stress = shaftStress;

        chooseFuel();
        GasTurbineSim.Spec spec = spec();
        boolean lubricated = hatches.available(GTMaterials.Lubricant.getFluid()) > 0;
        dry = !lubricated;
        if (spec == null) {
            sim.stop();
            if (sim.rpm > 0) sim.rpm = Math.max(0, sim.rpm - RPM_RATE.get());
            if (sim.rpm <= 0) sim.phase = GasTurbineSim.Phase.OFF;
            sim.power = 0;
            sim.heat = 0;
        } else {
            GasTurbineSim.Rates rates = rates();
            boolean supplied = fuel != null && (hatches.available(fuel.fluid()) > 0 || fuelCredit > 0);
            boolean turning = before == GasTurbineSim.Phase.STARTING || before == GasTurbineSim.Phase.RUNNING;
            boolean run = isWorkingEnabled() && supplied && (turning || lubricated);
            double burned = burn(sim.demand(spec, rates));
            sim.step(run, burned, spec, rates, ambient, throttle);
            sim.power *= coolingFactor();
            optimum = (int) Math.round(100 * spec.optimumFuel() / spec.air());
            limit = (int) spec.tempLimit();
        }

        savedPhase = sim.phase.ordinal();
        counter = sim.counter;
        shaftRpm = sim.rpm;
        shaftTemp = sim.temp;
        spool = sim.spool;
        shaftStress = sim.stress;
        exhaust = sim.heat;

        powerCarry += sim.power;
        long eu = (long) powerCarry;
        powerCarry -= eu;
        if (eu > 0) hatches.generate(eu);

        if (spec != null && isReacting()) {
            lubricate();
            wearRotors(level, spec);
        }
        if (shaftStress >= 1) {
            lose(level);
            return;
        }
        sounds(level, before);
        if (sync) sendReadout(level);
    }

    /** Burns up to {@code wanted} EU of fuel. */
    private double burn(double wanted) {
        if (wanted <= 0 || fuel == null) return 0;
        double energy = fuel.row().get(ENERGY);
        double need = wanted / energy;
        if (fuelCredit < need) fuelCredit += hatches.drain(fuel.fluid(), (int) Math.ceil(need - fuelCredit));
        double used = Math.min(need, fuelCredit);
        fuelCredit -= used;
        return used * energy;
    }

    private void lubricate() {
        if (getOffsetTimer() % LUBE_TICKS.asInt() == 0) hatches.drain(GTMaterials.Lubricant.getFluid(), 1);
    }

    private void wearRotors(ServerLevel level, GasTurbineSim.Spec spec) {
        double points = 1 / WEAR_TICKS.get() + Math.max(0, shaftTemp - spec.tempLimit()) / 100 * HOT_WEAR.get();
        if (dry) points += DRY_WEAR.get();
        for (int slot = COMPRESSOR; slot <= TURBINE; slot++) {
            if (!rack.wear(slot, points)) continue;
            rack.spend(level, slot, rotorAt(slot), shaft(), WFSounds.TURBINE_BURST.get(), 1.2F);
            setWorkingEnabled(false);
        }
    }

    private void sounds(ServerLevel level, GasTurbineSim.Phase before) {
        GasTurbineSim.Phase now = getPhase();
        if (now == GasTurbineSim.Phase.STARTING && counter == IGNITION.asInt()) {
            play(level, WFSounds.GAS_TURBINE_START.get(), 3, 1);
        } else if (now == GasTurbineSim.Phase.STOPPING && before != now) {
            play(level, WFSounds.GAS_TURBINE_STOP.get(), 3, 1);
        }
    }

    private void play(ServerLevel level, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, center(), sound, SoundSource.BLOCKS, volume, pitch);
    }

    private void sendReadout(ServerLevel level) {
        phase = savedPhase;
        rpm = (int) Math.round(shaftRpm);
        temp = (int) Math.round(shaftTemp);
        output = (int) Math.round(sim.power);
        stress = (int) Math.round(shaftStress * 100);
        mark(0, "phase", phase);
        mark(1, "rpm", rpm);
        mark(2, "temp", temp);
        mark(3, "output", output);
        mark(4, "stress", stress);
        mark(5, "optimum", optimum);
        mark(6, "limit", limit);
        mark(7, "vented", vented ? 1 : 0);
        mark(8, "dry", dry ? 1 : 0);
        fuelName = fuel == null ? "" : BuiltInRegistries.FLUID.getKey(fuel.fluid()).toString();
        if (!fuelName.equals(sentFuel)) {
            sentFuel = fuelName;
            syncDataHolder.markClientSyncFieldDirty("fuelName");
        }
        if (isReacting()) setChanged();
        if (inDanger()) voices.play(level, center(), WFSounds.OVERSPEED.get(), 36, 4);
    }

    private void mark(int index, String field, int value) {
        if (sent[index] != value) {
            sent[index] = value;
            syncDataHolder.markClientSyncFieldDirty(field);
        }
    }

    /** The turbine rotor leaves through the casing; the compressor drops. */
    @Override
    protected void melt(ServerLevel level) {
        Vec3 from = rotorAt(TURBINE);
        level.playSound(null, BlockPos.containing(from), WFSounds.TURBINE_BURST.get(), SoundSource.BLOCKS, 5, size == GasTurbineSize.SMALL ? 1.2F : 1);
        level.explode(null, from.x, from.y + 0.5, from.z, (float) (BURST_POWER.get() * size.violence()), true, Level.ExplosionInteraction.BLOCK);
        rack.launch(level, TURBINE, from, shaft(), false);
        Block.popResource(level, BlockPos.containing(rotorAt(COMPRESSOR)), rotors.getStackInSlot(COMPRESSOR));
        rotors.setStackInSlot(COMPRESSOR, ItemStack.EMPTY);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y + 1.5, from.z, 80, 1.5, 1, 1.5, 0.05);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        lastAngle = angle;
        if (!isFormed()) return;
        RotorControls.keep(this);
        MotorLoop.keep(this, WFSounds.GAS_TURBINE_RUN.get(), center(), size == GasTurbineSize.SMALL ? 1.5F : 3, () -> Math.min(1, rpm / 100.0));
        angle += rpm * 0.002F;
        if (angle > Mth.TWO_PI * 64) {
            angle -= Mth.TWO_PI * 64;
            lastAngle -= Mth.TWO_PI * 64;
        }
        Level level = getLevel();
        RandomSource random = level.random;
        if (vented) {
            float load = phase == GasTurbineSim.Phase.RUNNING.ordinal() ? 0.35F + 0.65F * Math.min(1, rpm / 100F) : 0.6F;
            boolean rich = throttle > optimum * 1.1;
            ExhaustFx.keep(this, along(size.exhaust, size.mouth), new Vec3(0, 1, 0), size.reach, rich ? load * 1.4F : load, rich ? 0.75F : 0.3F, rich ? 0x303030 : 0x8A8A8A, true);
        }
        if (stress >= WARN.get() * 100) {
            Vec3 hot = along(size.turbine + random.nextFloat() - 0.5F, size.axis + 0.8);
            level.addParticle(ParticleTypes.LAVA, hot.x, hot.y, hot.z, 0, 0, 0);
        }
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    private Component status() {
        if (stress >= WARN.get() * 100) return text("danger", stress).withStyle(ChatFormatting.RED);
        if (RotorRack.isWearingOut(rotorData)) return Component.translatable("wfcore.power.rotor.wearing_out").withStyle(ChatFormatting.RED);
        if (rotorData[COMPRESSOR] == 0 || rotorData[TURBINE] == 0) return text("no_rotors").withStyle(ChatFormatting.RED);
        if (phase == 0 && !isWorkingEnabled()) return text("off").withStyle(ChatFormatting.GRAY);
        if (dry) return text("no_lubricant").withStyle(ChatFormatting.RED);
        return switch (GasTurbineSim.Phase.values()[phase]) {
            case OFF -> text("no_fuel").withStyle(ChatFormatting.GOLD);
            case STARTING -> text("starting").withStyle(ChatFormatting.YELLOW);
            case RUNNING -> text("running").withStyle(ChatFormatting.GREEN);
            case STOPPING -> text("stopping").withStyle(ChatFormatting.GOLD);
        };
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager sync, UISettings settings) {
        double full = MAX_THROTTLE.get();
        MotorDesk desk = new MotorDesk(getDefinition().asStack().getHoverName(), sync)
                .dial("shaft", () -> rpm + " %", () -> rpm / 120.0, () -> 1, () -> -1, () -> text("rpm", rpm))
                .dial("flame", () -> temp + " °C", () -> limit == 0 ? 0 : 0.8 * temp / limit, () -> 0.8, () -> -1,
                        () -> text("temp", temp, limit).append("\n").append(Component.translatable("wfcore.power.climate.site", site)).append(Site.lines(climate, "power", "flame", "start")))
                .dial("throttle", () -> throttle + " %", () -> throttle / full, () -> 1.01, () -> optimum / full, () -> text("throttle", throttle, optimum))
                .readouts(() -> Component.literal(output + " EU/t"), () -> fuelName.isEmpty() ? text("no_fuel") :
                        BuiltInRegistries.FLUID.get(ResourceLocation.parse(fuelName)).getFluidType().getDescription())
                .status(this::status)
                .alarm("blades", () -> stress >= WARN.get() * 100)
                .alarm("worn", () -> RotorRack.isWearingOut(rotorData))
                .alarm("no_oil", () -> dry)
                .caution("no_rotor", () -> rotorData[COMPRESSOR] == 0 || rotorData[TURBINE] == 0)
                .caution("no_fuel", () -> isWorkingEnabled() && fuelName.isEmpty())
                .button("minus10", MotorDesk.MAIN, MotorDesk.FIRST_ROW, 37, () -> adjustThrottle(-10))
                .button("minus1", MotorDesk.MAIN + 41, MotorDesk.FIRST_ROW, 37, () -> adjustThrottle(-1))
                .button("plus1", MotorDesk.MAIN + 82, MotorDesk.FIRST_ROW, 37, () -> adjustThrottle(1))
                .button("plus10", MotorDesk.MAIN + 123, MotorDesk.FIRST_ROW, 37, () -> adjustThrottle(10))
                .startStop(MotorDesk.SECOND_ROW, 78, this::isWorkingEnabled, () -> setWorkingEnabled(true), () -> setWorkingEnabled(false));
        sync.registerSlotGroup("gas_turbine_rotors", 1);
        for (int slot = COMPRESSOR; slot <= TURBINE; slot++) {
            int at = slot, y = 6 + 52 * slot;
            Component name = text(slot == COMPRESSOR ? "compressor" : "turbine");
            desk.child(new ParentWidget<>().size(56, 44).background((ctx, x, top, w, h, theme) -> {
                MotorDeskPainter.caption(ctx.getGraphics(), x, top, w, name);
                DeskPaint.plate(ctx.getGraphics(), x, top + 32, w, rotorData[at] == 0 ? MotorDesk.label("empty") : MotorDesk.label("left", 100 - RotorRack.worn(rotorData, at)), DeskPaint.CREAM);
            }), 4, y).slot(MotorDesk.rotorSlot(rack, slot, "gas_turbine_rotors", this::rotorsFree), name, 23, y + 11);
        }
        mainWidget.child(new ParentWidget<>().size(MotorDesk.WIDTH, MotorDesk.HEIGHT).margin(4, 2)
                .child(desk.build().setEnabledIf(shown -> isFormed()))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(sync)).setEnabledIf(box -> !isFormed())));
    }

    private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("wfcore.power.gas_turbine." + key, args);
    }
}
