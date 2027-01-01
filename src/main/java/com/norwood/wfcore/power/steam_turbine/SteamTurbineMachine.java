package com.norwood.wfcore.power.steam_turbine;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import brachy.modularui.api.drawable.Text;
import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.climate.Site;
import com.norwood.wfcore.power.desk.MotorDesk;
import com.norwood.wfcore.power.desk.MotorDeskPainter;
import com.norwood.wfcore.power.steam_turbine.client.SteamMist;
import com.norwood.wfcore.power.turbine.FlowMatch;
import com.norwood.wfcore.power.turbine.RotorControls;
import com.norwood.wfcore.power.turbine.RotorHost;
import com.norwood.wfcore.power.turbine.RotorRack;
import com.norwood.wfcore.power.turbine.TurbineRotors;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.SteamGrade;
import com.norwood.wfcore.sensor.client.MotorLoop;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;

import static com.norwood.wfcore.power.steam_turbine.SteamTurbineContent.*;

public class SteamTurbineMachine extends ReactorMachine implements RotorHost {

    private static final int SYNC_TICKS = 10;
    private static final int VALVE_STEP = 10;

    private final SteamTurbineSize size;
    @SaveField
    private final NotifiableItemStackHandler rotors;
    private final RotorRack rack;
    private final SteamTurbineSim sim;
    private final double[] optimal, efficiency, tolerance;
    private final int[] supply;
    private double shaftSize;

    /** Shaft speed, 1 = rated. */
    @SaveField
    @SyncToClient
    private double speed;
    @SaveField
    @SyncToClient
    private int valve;
    @SaveField
    @SyncToClient
    private double bearingWear;
    @SyncToClient
    private int output;
    @SyncToClient
    private int steamUse;
    @SyncToClient
    private boolean venting;
    @SyncToClient
    private boolean dryBearings;
    /** Stage whose steam waits without a rotor, or -1. */
    @SyncToClient
    private int unused = -1;
    @SyncToClient
    private int[] rotorData;
    /** Steam through each stage, then the flow that suits its rotor; mB/t. */
    @SyncToClient
    private int[] flows;

    private double sentSpeed, sentWear;
    private int sentOutput, sentUse;
    private boolean sentVenting, sentDry;
    private double waterCarry;
    @SyncToClient
    private int site;
    /** What the site does, in tenths of a percent: power, water back, spin-up time. */
    @SyncToClient
    int[] climate = new int[3];
    private double siteOutput = 1, siteWater, siteSpin = 1;

    /** Drawn turn per tick at rated speed; faster and the blades seem to run backwards. */
    private static final float TURN = 0.25F;
    @OnlyIn(Dist.CLIENT)
    private float angle, lastAngle;

    public SteamTurbineMachine(BlockEntityCreationInfo info, SteamTurbineSize size) {
        super(info, size.slices, "H");
        this.size = size;
        int stages = size.stages;
        rotors = attachTrait(new NotifiableItemStackHandler(stages, IO.NONE, IO.NONE));
        rack = new RotorRack(rotors, size == SteamTurbineSize.SMALL);
        sim = new SteamTurbineSim(stages);
        optimal = new double[stages];
        efficiency = new double[stages];
        tolerance = new double[stages];
        supply = new int[stages];
        rotorData = new int[stages];
        flows = new int[stages * 2];
    }

    public SteamTurbineSize size() {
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
        return speed <= 0.05;
    }

    @Override
    public Vec3 rotorAt(int stage) {
        return along(size.along[stage]);
    }

    @Override
    public Component rotorName(int stage) {
        return text("slot", steam(stage));
    }

    @Override
    public void rotorsChanged() {
        readRotors();
        setChanged();
    }

    /** Cell the model stands on. */
    public BlockPos origin() {
        return cell(size.side, 0, size.back);
    }

    /** Point on the shaft, {@code z} from the model's origin. */
    private Vec3 along(double z) {
        return Vec3.atBottomCenterOf(origin()).add(shaft().scale(z - size.before)).add(0, size.axis, 0);
    }

    private Vec3 shaft() {
        return Vec3.atLowerCornerOf((size.lengthwise ? getFrontFacing().getClockWise() : getFrontFacing().getOpposite()).getNormal());
    }

    public NotifiableItemStackHandler getRotors() {
        return rotors;
    }

    public double getSpeed() {
        return speed;
    }

    void setSpeed(double value) {
        speed = value;
    }

    public double getBearingWear() {
        return bearingWear;
    }

    public int getOutput() {
        return output;
    }

    public int getSteamUse() {
        return steamUse;
    }

    public int getValve() {
        return valve;
    }

    public void setValve(int percent) {
        valve = Mth.clamp(percent, 0, (int) Math.round(100 * OVERFEED.get()));
        syncDataHolder.markClientSyncFieldDirty("valve");
        setChanged();
    }

    public int color(int stage) {
        return RotorRack.color(rotorData, stage);
    }

    @OnlyIn(Dist.CLIENT)
    public float rotorAngle(float partialTick) {
        return lastAngle + (angle - lastAngle) * partialTick;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (isRemote()) return;
        Site at = Site.at(getLevel(), origin());
        double most = SITE_OUTPUT_MAX.get();
        siteOutput = 1 - Math.clamp(at.beyond() * SITE_OUTPUT.get(), -most, most);
        siteWater = at.heat() > 0 ? HOT_WATER_LOSS.get() : 0;
        siteSpin = 1 + Math.min(FROST_SPIN_MAX.get(), at.frost() * FROST_SPIN.get());
        site = (int) Math.round(at.celsius());
        climate = new int[] { (int) Math.round(1000 * (siteOutput - 1)), (int) Math.round(-1000 * siteWater), (int) Math.round(1000 * (siteSpin - 1)) };
        syncDataHolder.markClientSyncFieldDirty("site");
        syncDataHolder.markClientSyncFieldDirty("climate");
    }

    @Override
    protected boolean isReacting() {
        return speed > 0.05;
    }

    @Override
    protected boolean inDanger() {
        return speed >= limit(TRIP_SPEED) || bearingWear >= WEAR_WARNING.get();
    }

    /** Shaft speed {@code setting} allows the weakest rotor. */
    private double limit(ReactorTuning.Setting setting) {
        double least = 1;
        for (int i = 0; i < size.stages; i++) {
            TurbineRotors.Metal metal = RotorRack.metal(rotorData, i);
            if (metal != null) least = Math.min(least, metal.throwLimit());
        }
        return 1 + (setting.get() - 1) * least;
    }

    private void readRotors() {
        shaftSize = 0;
        for (int i = 0; i < size.stages; i++) {
            TurbineRotors.Metal metal = rack.metal(i);
            optimal[i] = metal == null ? 0 : size.optimal(i, metal.stats().getPower(), metal.flow());
            if (metal == null) continue;
            shaftSize += size.bulk(metal.stats().getPower()) * metal.inertia();
            efficiency[i] = SteamTurbineSim.efficiency(metal.stats().getEfficiency(), ROTOR_LOSS.get());
            tolerance[i] = metal.tolerance();
        }
        if (rack.read(rotorData)) syncDataHolder.markClientSyncFieldDirty("rotorData");
        hatches.reserve(optimal[size.stages - 1] > 0 ? GTMaterials.DistilledWater.getFluid() : null);
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        boolean sync = getOffsetTimer() % SYNC_TICKS == 0;
        readRotors();
        for (int i = 0; i < size.stages; i++) {
            supply[i] = optimal[i] > 0 ?
                    (int) Math.ceil(hatches.available(size.grade(i).fluid()) / Math.max(1, CHEST_TICKS.get())) : 0;
        }
        sim.admit(optimal, supply, isWorkingEnabled() ? valve / 100.0 : 0, OVERFEED.get());

        double work = 0;
        int vented = 0;
        steamUse = 0;
        for (int i = 0; i < size.stages; i++) {
            if (sim.drawn[i] > 0) steamUse += hatches.drain(size.grade(i).fluid(), sim.drawn[i]);
            double effective = FlowMatch.effective(sim.flow[i], optimal[i], OVERFEED_PENALTY.get(), tolerance[i]);
            work += effective * size.grade(i).euPerMb / 4 * efficiency[i];
            int spare = sim.surplus[i];
            if (spare > 0) vented += spare - hatches.fill(size.grade(i + 1).fluid(), spare);
        }
        condense(sim.flow[size.stages - 1]);
        venting = vented > 0;
        turn(work * coolingFactor() * (speed < SYNC_SPEED.get() ? 1 / siteSpin : siteOutput));
        lubricate();
        if (sync) wearRotors(level);

        if (speed >= limit(BURST_SPEED) || bearingWear >= 1) {
            lose(level);
            return;
        }
        if (sync) {
            sound(level);
            sendReadout();
        }
    }

    private void condense(int lowSteam) {
        waterCarry += lowSteam * SteamGrade.LOW.euPerMb / SteamGrade.EU_PER_WATER_MB * Math.max(0, WATER_RETURN.get() - siteWater);
        int water = (int) waterCarry;
        if (water > 0) {
            hatches.fill(GTMaterials.DistilledWater.getFluid(), water);
            waterCarry -= water;
        }
    }

    /** Adds {@code work} EU to the flywheel, takes losses and feeds the energy hatches. */
    private void turn(double work) {
        double rated = size.inertia() * Math.max(0.3, shaftSize);
        double energy = speed * speed * rated + work;
        energy = Math.max(0, energy - (FRICTION.get() + WINDAGE.get() * speed * speed * speed) * rated);
        double floor = SYNC_SPEED.get() * SYNC_SPEED.get() * rated;
        output = 0;
        long offer = Math.min((long) (energy - floor), hatches.outputLimit());
        if (offer > 0) {
            long taken = hatches.generate(offer);
            energy -= taken;
            output = (int) taken;
        }
        speed = Math.sqrt(energy / rated);
    }

    private void lubricate() {
        if (speed <= 0.05 || size == SteamTurbineSize.SMALL) {
            dryBearings = false;
            return;
        }
        if (getOffsetTimer() % 20 == 0) {
            int need = LUBRICANT.asInt();
            dryBearings = hatches.drain(GTMaterials.Lubricant.getFluid(), need) < need;
        }
        if (dryBearings) bearingWear = Math.min(1, bearingWear + speed / DRY_TICKS.get());
    }

    private void wearRotors(ServerLevel level) {
        if (speed <= 0.05) return;
        double points = SYNC_TICKS / ROTOR_WEAR_TICKS.get() * (speed > limit(TRIP_SPEED) ? 5 : speed);
        for (int i = 0; i < size.stages; i++) {
            if (optimal[i] <= 0 || !rack.wear(i, points * sim.flow[i] / optimal[i])) continue;
            rack.spend(level, i, rotorAt(i), shaft(), WFSounds.TURBINE_BURST.get(), 1.2F);
            setWorkingEnabled(false);
        }
    }

    /** Packs new grease into stopped bearings. */
    public void repack() {
        int need = REPACK.asInt();
        if (speed > 0.05 || bearingWear == 0 || hatches.available(GTMaterials.Lubricant.getFluid()) < need) return;
        hatches.drain(GTMaterials.Lubricant.getFluid(), need);
        bearingWear = 0;
        syncDataHolder.markClientSyncFieldDirty("bearingWear");
        setChanged();
    }

    private BlockPos middle() {
        return size.lengthwise ? cell(size.side, 1, size.back) : cell(size.side, 1, 2);
    }

    private void sound(ServerLevel level) {
        BlockPos middle = middle();
        if (inDanger()) {
            if (speed >= limit(TRIP_SPEED)) voices.play(level, middle, WFSounds.OVERSPEED.get(), 36, 4);
            else alarm(level, middle);
        }
        if (venting) voices.play(level, middle, WFSounds.STEAM_RELEASE.get(), 100, 1.5F);
    }

    private void sendReadout() {
        if (Math.abs(speed - sentSpeed) >= 0.005 || (speed == 0 && sentSpeed != 0)) {
            sentSpeed = speed;
            syncDataHolder.markClientSyncFieldDirty("speed");
        }
        if (Math.abs(bearingWear - sentWear) >= 0.005) {
            sentWear = bearingWear;
            syncDataHolder.markClientSyncFieldDirty("bearingWear");
        }
        if (output != sentOutput) {
            sentOutput = output;
            syncDataHolder.markClientSyncFieldDirty("output");
        }
        if (steamUse != sentUse) {
            sentUse = steamUse;
            syncDataHolder.markClientSyncFieldDirty("steamUse");
        }
        if (venting != sentVenting) {
            sentVenting = venting;
            syncDataHolder.markClientSyncFieldDirty("venting");
        }
        if (dryBearings != sentDry) {
            sentDry = dryBearings;
            syncDataHolder.markClientSyncFieldDirty("dryBearings");
        }
        boolean moved = false;
        for (int i = 0; i < size.stages; i++) {
            int best = (int) Math.round(optimal[i]);
            moved |= flows[i] != sim.flow[i] || flows[size.stages + i] != best;
            flows[i] = sim.flow[i];
            flows[size.stages + i] = best;
        }
        if (moved) syncDataHolder.markClientSyncFieldDirty("flows");
        int waiting = size.stages - 1;
        while (waiting >= 0 && (optimal[waiting] > 0 || hatches.available(size.grade(waiting).fluid()) == 0)) waiting--;
        if (waiting != unused) {
            unused = waiting;
            syncDataHolder.markClientSyncFieldDirty("unused");
        }
        if (speed > 0) setChanged();
    }

    /** The weakest rotor leaves the casing, of equals the largest; the others drop. */
    @Override
    protected void melt(ServerLevel level) {
        int thrown = -1;
        for (int i = 0; i < size.stages; i++) {
            TurbineRotors.Metal metal = rack.metal(i);
            if (metal != null && (thrown < 0 || metal.throwLimit() <= rack.metal(thrown).throwLimit())) thrown = i;
        }
        Vec3 from = along(size.along[Math.max(0, thrown)]);
        BlockPos at = BlockPos.containing(from).atY(cell(size.side, 1, size.back).getY());
        boolean small = size == SteamTurbineSize.SMALL;
        level.playSound(null, at, WFSounds.TURBINE_BURST.get(), SoundSource.BLOCKS, 5, small ? 1.2F : 1);
        level.explode(null, from.x, from.y, from.z, (float) (BURST_POWER.get() * size.violence()), Level.ExplosionInteraction.BLOCK);
        if (thrown >= 0) rack.launch(level, thrown, from, shaft(), false);
        for (int i = 0; i < size.stages; i++) {
            ItemStack rest = rotors.getStackInSlot(i);
            if (!rest.isEmpty()) Block.popResource(level, at.above(2), rest);
            rotors.setStackInSlot(i, ItemStack.EMPTY);
        }
        RandomSource random = level.random;
        for (int i = 0; i < DEBRIS.get() * size.violence(); i++) {
            BlockPos over = at.offset(random.nextInt(5) - 2, 2 + random.nextInt(2), random.nextInt(5) - 2);
            if (!level.getBlockState(over).isAir()) continue;
            FallingBlockEntity debris = FallingBlockEntity.fall(level, over, size.casing.getDefaultState());
            debris.setDeltaMovement(random.nextGaussian() * 0.6, 0.4 + random.nextDouble(), random.nextGaussian() * 0.6);
            debris.hurtMarked = true;
        }
        for (BlockPos pos : cells("H")) {
            if (random.nextInt(8) == 0 && level.getBlockState(pos.above()).isAir()) {
                level.setBlockAndUpdate(pos.above(), BaseFireBlock.getState(level, pos.above()));
            }
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        lastAngle = angle;
        if (!isFormed()) return;
        RotorControls.keep(this);
        boolean small = size == SteamTurbineSize.SMALL;
        MotorLoop.keep(this, WFSounds.STEAM_TURBINE_RUN.get(), middle(), small ? 1.2F : 2.5F, () -> Math.min(1, speed));
        angle += (float) speed * TURN;
        if (angle > Mth.TWO_PI) {
            angle -= Mth.TWO_PI;
            lastAngle -= Mth.TWO_PI;
        }
        Level level = getLevel();
        RandomSource random = level.random;
        double over = size.stages < 3 ? 1 : 2;
        if (steamUse > 0 || venting) SteamMist.keep(this, shaft(), speed, venting);
        if (speed >= limit(TRIP_SPEED)) puff(level, random, stage(random), over / 2, ParticleTypes.LAVA, 0);
        if (bearingWear >= WEAR_WARNING.get() || dryBearings) {
            puff(level, random, random.nextBoolean() ? -3 : 7, 1, ParticleTypes.LARGE_SMOKE, 0.02);
        }
    }

    private float stage(RandomSource random) {
        return size.along[random.nextInt(size.stages)];
    }

    @OnlyIn(Dist.CLIENT)
    private void puff(Level level, RandomSource random, float z, double up, ParticleOptions particle, double rise) {
        Vec3 at = along(z + random.nextFloat() - 0.5F);
        level.addParticle(particle, at.x, at.y + up, at.z, 0, rise, 0);
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    private Component status() {
        if (speed >= limit(TRIP_SPEED)) return text("overspeed").withStyle(ChatFormatting.RED);
        if (bearingWear >= WEAR_WARNING.get()) return text("bearings").withStyle(ChatFormatting.RED);
        if (dryBearings) return text("dry").withStyle(ChatFormatting.RED);
        if (RotorRack.isWearingOut(rotorData)) return Component.translatable("wfcore.power.rotor.wearing_out").withStyle(ChatFormatting.RED);
        if (unfitted()) return text("no_rotor").withStyle(ChatFormatting.GRAY);
        if (speed >= SYNC_SPEED.get() + 0.05) return text("backed_up").withStyle(ChatFormatting.GOLD);
        if (unused >= 0) return text("unused", steam(unused)).withStyle(ChatFormatting.GOLD);
        if (venting) return text("venting").withStyle(ChatFormatting.GOLD);
        if (!isWorkingEnabled() || valve == 0) return text("shut").withStyle(ChatFormatting.GOLD);
        return text("running").withStyle(ChatFormatting.GREEN);
    }

    private boolean unfitted() {
        return Arrays.stream(rotorData).allMatch(c -> c == 0);
    }

    private double slack(int stage) {
        TurbineRotors.Metal metal = RotorRack.metal(rotorData, stage);
        return 0.05 + (metal == null ? 0 : metal.tolerance());
    }

    /** Steam through a stage against what its rotor wants. */
    private Component match(int stage) {
        int flow = flows[stage], best = flows[size.stages + stage];
        if (best == 0) return text("slot", steam(stage));
        double off = (double) flow / best - 1, slack = slack(stage);
        return text("match", steam(stage), flow, best).withStyle(off < -slack ? ChatFormatting.GOLD : off > slack ? ChatFormatting.RED : ChatFormatting.GREEN);
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager sync, UISettings settings) {
        boolean bearings = size == SteamTurbineSize.LARGE;
        double fullSpeed = 1.5 * TRIP_SPEED.get() / 1.15, fullValve = OVERFEED.get();
        MotorDesk desk = new MotorDesk(getDefinition().asStack().getHoverName(), sync)
                .dial("speed", () -> Math.round(speed * RATED_RPM.get()) + " rpm", () -> speed / fullSpeed, () -> limit(TRIP_SPEED) / fullSpeed, () -> SYNC_SPEED.get() / fullSpeed,
                        () -> text("speed", (int) Math.round(speed * RATED_RPM.get())).append("\n").append(Component.translatable("wfcore.power.climate.site", site))
                                .append(Site.lines(climate, "power", "water", "spin")))
                .dial("valve", () -> valve + " %", () -> valve / 100.0 / fullValve, () -> 1.01, () -> 1 / fullValve, () -> text("valve", valve));
        if (bearings) desk.dial("bearings", () -> Math.round(bearingWear * 100) + " %", () -> bearingWear, WEAR_WARNING::get, () -> -1, () -> text("wear", (int) Math.round(bearingWear * 100)));
        else desk.dial("steam", () -> steamUse + " mB", () -> steamUse == 0 ? 0 : 0.5, () -> 1.01, () -> -1, () -> MotorDesk.label("steam_use", steamUse));
        desk.readouts(() -> Component.literal(output + " EU/t"), () -> MotorDesk.label("steam_use", steamUse))
                .status(this::status)
                .alarm("overspeed", () -> speed >= limit(TRIP_SPEED))
                .alarm("worn", () -> RotorRack.isWearingOut(rotorData));
        if (bearings) desk.alarm("no_oil", () -> dryBearings).alarm("bearings", () -> bearingWear >= WEAR_WARNING.get());
        desk.caution("venting", () -> venting).caution("no_rotor", () -> unused >= 0 || unfitted())
                .button("valve_less", MotorDesk.MAIN, MotorDesk.FIRST_ROW, 78, () -> setValve(valve - VALVE_STEP))
                .button("valve_more", MotorDesk.MAIN + 81, MotorDesk.FIRST_ROW, 78, () -> setValve(valve + VALVE_STEP))
                .startStop(MotorDesk.SECOND_ROW, bearings ? 51 : 78, this::isWorkingEnabled, () -> setWorkingEnabled(true), () -> setWorkingEnabled(false));
        if (bearings) desk.button("repack", MotorDesk.MAIN + 108, MotorDesk.SECOND_ROW, 51, this::repack);
        sync.registerSlotGroup("turbine_rotors", 1);
        for (int i = 0; i < size.stages; i++) {
            int stage = i, y = 4 + 26 * i;
            ParentWidget<?> gauge = new ParentWidget<>().size(37, 20).background((ctx, x, top, w, h, theme) -> {
                MotorDeskPainter.caption(ctx.getGraphics(), x, top, w, MotorDesk.label("steam." + size.grade(stage).name().toLowerCase(Locale.ROOT)));
                int best = flows[size.stages + stage];
                MotorDeskPainter.flow(ctx.getGraphics(), x, top + 10, w, 8, best == 0 ? 0 : (double) flows[stage] / best, slack(stage));
            });
            desk.child(gauge.tooltipDynamic(tip -> tip.addLine(Text.of(match(stage)))).tooltipAutoUpdate(true), 24, y)
                    .slot(MotorDesk.rotorSlot(rack, stage, "turbine_rotors", this::rotorsFree), text("slot", steam(stage)), 4, y);
        }
        mainWidget.child(new ParentWidget<>().size(MotorDesk.WIDTH, MotorDesk.HEIGHT).margin(4, 2)
                .child(desk.build().setEnabledIf(shown -> isFormed()))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(sync)).setEnabledIf(box -> !isFormed())));
    }

    private Component steam(int stage) {
        return size.grade(stage).fluid().getFluidType().getDescription();
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("wfcore.power.steam_turbine." + key, args);
    }
}
