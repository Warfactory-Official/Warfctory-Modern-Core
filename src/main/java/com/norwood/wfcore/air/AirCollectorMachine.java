package com.norwood.wfcore.air;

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
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.Vec3;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.Tags;

import com.norwood.wfcore.air.client.AirFx;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.climate.Climate;
import com.norwood.wfcore.power.greenhouse.Exhaust;
import com.norwood.wfcore.power.heat.DeskControl;
import com.norwood.wfcore.power.heat.DeskOwner;
import com.norwood.wfcore.power.heat.Needles;
import com.norwood.wfcore.power.turbine.RotorHost;
import com.norwood.wfcore.power.turbine.RotorRack;
import com.norwood.wfcore.power.turbine.TurbineRotors;
import com.norwood.wfcore.reactor.ReactorMachine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static com.norwood.wfcore.air.AirContent.*;

/** Draws air through filters with three fans and takes it apart in a cold box. */
public class AirCollectorMachine extends ReactorMachine implements DeskOwner, RotorHost {

    public static final int FANS = 3, DRAWERS = 4, FILTERS = FANS * DRAWERS;
    /** Indices of {@link #readout}. Percents but STATE, FLOW (tenths of mB/t), POWER (EU/t), SMOKERS, SITE (bits) and VENTED (0 or 1). */
    public static final int STATE = 0, COLD = 1, FLOW = 2, POWER = 3, SPIN = 4, SMOKERS = 5, SITE = 6, VENTED = 7, DUST = 8;
    /** Values of STATE. */
    public static final int WORKING = 0, OFF = 1, NO_FANS = 2, NO_POWER = 3, COOLING = 4, FULL = 5, BLOCKED = 6, WEAK = 7;
    /** Bits of SITE. */
    public static final int ROOFED = 1, IN_CAVE = 2, IN_SWAMP = 4, IN_DESERT = 8, AT_SEA = 16, HIGH = 32;
    /** Indices of {@link #needles}. */
    public static final int COLD_DIAL = 0, FLOW_DIAL = 1, DUST_GLASS = 2, SWITCH = 3, SPIN_SPEED = 4;
    /** Of a drawer without filter. */
    public static final int NO_FILTER = -1;
    private static final int PERIOD = 20, LOOK = 100, WHOLE = 1_000_000;
    private static final double READY = 0.9, SPIN_UP = 0.15, SPIN_DOWN = 0.1, SPACING = 3, FAN_UP = 4, FAN_FRONT = 1, IDLE_COLD = 0.1;

    @SaveField
    final NotifiableItemStackHandler filters;
    @SaveField
    final NotifiableItemStackHandler rotors;
    private final RotorRack rack;
    @SyncToClient
    private int[] rotorData = new int[FANS];
    /** Percent, or {@link #NO_FILTER}. */
    @SyncToClient
    private int[] dirt = new int[FILTERS];
    @SyncToClient
    private int[] readout = { OFF, 0, 0, 0, 0, 0, 0, 0, 0 };
    /** {@code fluid=mB/t}, vented ones with a leading {@code !}. */
    @SyncToClient
    private String products = "";
    @SaveField
    @SyncToClient
    private int cut = 1;
    /** In millionths. */
    @SaveField
    private int cold, spin;

    private final double[] owed = new double[FILTERS], drawn = new double[FANS];
    private final Map<ResourceLocation, Double> carry = new HashMap<>();
    private List<AirMix.Gas> mix = List.of();
    private double density = 1, siteDust = 1, climate = 1;
    private int site, smokers;
    /** EU/t until the next step, and ticks of it paid. */
    private long draw;
    private int paid;

    /** Client side. */
    public final Needles needles = new Needles();
    private float angle, lastAngle;

    public AirCollectorMachine(BlockEntityCreationInfo info) {
        super(info, AirShape.SLICES, "");
        filters = attachTrait(new NotifiableItemStackHandler(FILTERS, IO.NONE, IO.NONE).setFilter(stack -> stack.is(FILTER.get())));
        rotors = attachTrait(new NotifiableItemStackHandler(FANS, IO.NONE, IO.NONE));
        rack = new RotorRack(rotors, true);
        Arrays.fill(dirt, NO_FILTER);
    }

    public int readout(int index) {
        return readout[index];
    }

    /** Percent, or {@link #NO_FILTER}. */
    public int dirt(int drawer) {
        return dirt[drawer];
    }

    public int cut() {
        return cut;
    }

    public String products() {
        return products;
    }

    void setCut(int next) {
        cut = Mth.clamp(next, 1, AirMix.CUTS);
        syncDataHolder.markClientSyncFieldDirty("cut");
        setChanged();
    }

    /** Ground cell below the middle fan. */
    public BlockPos foot() {
        return cell(AirShape.MIDDLE, 0, AirShape.WALL);
    }

    /** Point {@code side}, {@code up} and {@code back} from the middle of {@link #foot}'s floor. */
    public Vec3 point(double side, double up, double back) {
        return Vec3.atBottomCenterOf(foot()).add(Vec3.atLowerCornerOf(getFrontFacing().getClockWise().getNormal()).scale(side))
                .add(Vec3.atLowerCornerOf(getFrontFacing().getOpposite().getNormal()).scale(back)).add(0, up, 0);
    }

    /** Client side: radians. */
    public float angle(float partialTick) {
        return Mth.lerp(partialTick, lastAngle, angle);
    }

    @Override
    public DeskControl control() {
        return DeskControl.LEVER;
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
        return readout[SPIN] == 0;
    }

    @Override
    public Vec3 rotorAt(int slot) {
        return point((slot - 1) * SPACING, FAN_UP, -FAN_FRONT);
    }

    @Override
    public Component rotorName(int slot) {
        return AirDesk.text("fan", slot + 1);
    }

    @Override
    public void rotorsChanged() {
        if (rack.read(rotorData)) syncDataHolder.markClientSyncFieldDirty("rotorData");
        setChanged();
    }

    /** For tests. */
    void chill() {
        cold = spin = WHOLE;
    }

    boolean warms() {
        return cold < WHOLE;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (getLevel() instanceof ServerLevel level) survey(level);
    }

    /** The air of this place; only weather and neighbours change later. */
    private void survey(ServerLevel level) {
        BlockPos at = foot();
        Holder<Biome> biome = level.getBiome(at);
        int height = at.getY() - level.getSeaLevel();
        boolean sky = level.dimensionType().hasSkyLight();
        site = 0;
        boolean covered = sky;
        for (int fan = 0; fan < FANS; fan++) covered &= !level.canSeeSky(mouth(fan));
        if (covered) site |= height < -CAVE_DEPTH.get() ? ROOFED | IN_CAVE : ROOFED;
        if (biome.is(Tags.Biomes.IS_SWAMP)) site |= IN_SWAMP;
        if (biome.is(Tags.Biomes.IS_DESERT) || biome.is(Tags.Biomes.IS_BADLANDS)) site |= IN_DESERT;
        if (biome.is(Tags.Biomes.IS_OCEAN)) site |= AT_SEA;
        mix = AirMix.of(level.dimension().location());
        density = 1;
        if (sky) {
            density = AirSim.density(height, THIN_SCALE.get(), THINNEST.get());
            double up = Mth.clamp(height / LIGHT_GAS_HEIGHT.get(), 0, 2);
            if (height >= LIGHT_GAS_HEIGHT.get() / 2) site |= HIGH;
            if (up > 0) mix = AirMix.with(mix, AirMix.HEIGHT, up);
            if ((site & IN_CAVE) != 0) mix = AirMix.with(mix, AirMix.CAVE, 1);
            if ((site & IN_SWAMP) != 0) mix = AirMix.with(mix, AirMix.SWAMP, 1);
        }
        siteDust = density * ((site & IN_DESERT) != 0 ? DESERT_DUST.get() : (site & AT_SEA) != 0 ? SEA_DUST.get() : 1);
        climate = AirSim.climate(Climate.ambient(level, at), COLD_PER_DEGREE.get(), CLIMATE_MOST.get());
        smokers = Exhaust.count(level, at, SMOKE_REACH.asInt(), Integer.MAX_VALUE);
    }

    /** Cell in front of a fan, outside the structure. */
    private BlockPos mouth(int fan) {
        return BlockPos.containing(rotorAt(fan)).relative(getFrontFacing(), AirShape.WALL);
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        if (draw > 0 && hatches.consume(draw)) paid++;
        if (getOffsetTimer() % LOOK == 0) survey(level);
        if (getOffsetTimer() % PERIOD != 0) return;
        double share = draw == 0 ? 0 : paid / (double) PERIOD;
        long wanted = draw;
        paid = 0;
        draw = 0;
        load();
        boolean works = isWorkingEnabled(), wasReady = cold >= READY * WHOLE;
        double turning = spin / (double) WHOLE, seconds = PERIOD / 20.0, air = 0;
        cold = (int) Mth.clamp(cold + WHOLE * seconds / 60 * (works && share > 0 ? share / climate / CHILL_MINUTES.get() : -1 / WARM_MINUTES.get()), 0, WHOLE);
        for (int fan = 0; fan < FANS; fan++) {
            double through = drawn[fan] * share;
            air += through;
            if (through > 0) wear(level, fan, through / AIR.get(), seconds);
        }
        boolean room = mix.stream().anyMatch(gas -> gas.cut() <= cut && hatches.space(gas.fluid(), 1) > 0), vented = false;
        String made = "";
        if (wasReady && air > 0) {
            StringBuilder list = new StringBuilder();
            vented = distil(air, list);
            made = list.toString();
        }

        if (rack.read(rotorData)) syncDataHolder.markClientSyncFieldDirty("rotorData");
        boolean fans = false, free = false;
        double plan = 0, drive = 0;
        for (int fan = 0; fan < FANS; fan++) {
            TurbineRotors.Metal metal = rack.metal(fan);
            drawn[fan] = 0;
            if (metal == null) continue;
            fans = true;
            BlockPos mouth = mouth(fan);
            if (level.getBlockState(mouth).isCollisionShapeFullBlock(level, mouth)) continue;
            free = true;
            double size = metal.flow() * metal.stats().getPower() / 100.0;
            drawn[fan] = AIR.get() * size * open(fan) * density * ((site & ROOFED) != 0 ? ROOFED_FLOW.get() : 1) * turning;
            plan += drawn[fan];
            drive += FAN_EU.get() * size * 100 / metal.stats().getEfficiency();
        }
        boolean run = works && fans && free && room;
        if (run) {
            double need = drive + Math.max(IDLE_COLD * AIR.get() * FANS, plan) * COLD_EU.get() * climate, carried = Math.min(1, hatches.inputLimit() / need);
            draw = Math.max(1, Math.round(need * carried));
            for (int fan = 0; fan < FANS; fan++) drawn[fan] *= carried;
        } else {
            Arrays.fill(drawn, 0);
            if (works && fans && cold > 0) draw = Math.max(1, Math.round(IDLE_COLD * AIR.get() * FANS * COLD_EU.get() * climate));
        }
        boolean powered = wanted == 0 || share > 0;
        spin = !fans ? 0 : (int) Mth.clamp(spin + WHOLE * (run && powered ? SPIN_UP : -SPIN_DOWN), 0, WHOLE);

        int[] next = new int[readout.length];
        next[STATE] = !works ? OFF : !fans ? NO_FANS : !free ? BLOCKED : !room ? FULL : !powered ? NO_POWER : cold < READY * WHOLE ? COOLING : wanted > 0 && share < 1 ? WEAK : WORKING;
        next[COLD] = Math.round(cold / 10_000F);
        next[FLOW] = (int) Math.round(10 * air);
        next[POWER] = (int) Math.min(Integer.MAX_VALUE, draw);
        next[SPIN] = (int) Math.ceil(spin / 10_000.0);
        next[SMOKERS] = smokers;
        next[SITE] = site;
        next[VENTED] = vented ? 1 : 0;
        next[DUST] = (int) Math.round(100 * dust());
        sync(next, made);
        setChanged();
    }

    private void sync(int[] next, String made) {
        if (!Arrays.equals(next, readout)) {
            readout = next;
            syncDataHolder.markClientSyncFieldDirty("readout");
        }
        if (!made.equals(products)) {
            products = made;
            syncDataHolder.markClientSyncFieldDirty("products");
        }
        int[] soot = new int[FILTERS];
        for (int i = 0; i < FILTERS; i++) soot[i] = percent(filters.getStackInSlot(i));
        if (!Arrays.equals(soot, dirt)) {
            dirt = soot;
            syncDataHolder.markClientSyncFieldDirty("dirt");
        }
    }

    private static int percent(ItemStack filter) {
        return filter.isEmpty() ? NO_FILTER : filter.is(CLOGGED.get()) ? 100 : 100 * filter.getDamageValue() / filter.getMaxDamage();
    }

    private double dust() {
        return AirSim.dust(siteDust, smokers, SMOKE_DUST.get(), DUST_MOST.get());
    }

    /** Fresh filters from the bus into empty drawers and for clogged ones, if those have somewhere to go. */
    private void load() {
        for (int i = 0; i < FILTERS; i++) {
            ItemStack old = filters.getStackInSlot(i);
            if (!old.isEmpty() && (!old.is(CLOGGED.get()) || !hatches.fits(old))) continue;
            ItemStack fresh = hatches.take(stack -> stack.is(FILTER.get()));
            if (fresh.isEmpty()) return;
            if (!old.isEmpty()) hatches.give(old);
            filters.setStackInSlot(i, fresh);
            owed[i] = 0;
        }
    }

    /** Mean of the fan's drawers; an empty one lets everything through, grit too. */
    private double open(int fan) {
        double sum = 0;
        for (int i = fan * DRAWERS; i < (fan + 1) * DRAWERS; i++) {
            int soot = percent(filters.getStackInSlot(i));
            sum += soot == NO_FILTER ? 1 : AirSim.open(soot / 100.0, CLOGGED_FLOW.get());
        }
        return sum / DRAWERS;
    }

    /** @param load 1 = a plain fan at full flow */
    private void wear(ServerLevel level, int fan, double load, double seconds) {
        int bare = 0;
        for (int i = fan * DRAWERS; i < (fan + 1) * DRAWERS; i++) {
            ItemStack filter = filters.getStackInSlot(i);
            if (filter.isEmpty()) bare++;
            if (!filter.is(FILTER.get())) continue;
            owed[i] += filter.getMaxDamage() * seconds / 60 / FILTER_MINUTES.get() * load * dust();
            int whole = (int) owed[i];
            if (whole == 0) continue;
            owed[i] -= whole;
            ItemStack dirtier = filter.copy();
            dirtier.setDamageValue(filter.getDamageValue() + whole);
            filters.setStackInSlot(i, dirtier.getDamageValue() >= filter.getMaxDamage() ? CLOGGED.asStack() : dirtier);
        }
        double grit = 1 + GRIT_WEAR.get() * dust() * bare / DRAWERS;
        if (rack.wear(fan, seconds / FAN_WEAR_SECONDS.get() * grit)) {
            rack.spend(level, fan, rotorAt(fan), Vec3.atLowerCornerOf(getFrontFacing().getNormal()), WFSounds.AIR_FAN_BREAK.get(), 1);
        }
    }

    /** @return true when some gas found no tank */
    private boolean distil(double air, StringBuilder list) {
        double taken = air * PERIOD * AirSim.taken(cut, AirMix.CUTS, PUREST.get());
        boolean vented = false;
        for (AirMix.Gas gas : mix) {
            if (gas.cut() > cut) continue;
            Fluid fluid = gas.fluid();
            double amount = taken * gas.share() + carry.getOrDefault(gas.id(), 0.0);
            int whole = (int) amount;
            carry.put(gas.id(), amount - whole);
            boolean lost = whole > 0 ? hatches.pour(fluid, whole) < whole : hatches.space(fluid, 1) == 0;
            vented |= lost;
            list.append(list.isEmpty() ? "" : ";").append(lost ? "!" : "").append(gas.id()).append('=')
                    .append(String.format(Locale.ROOT, "%.2f", taken * gas.share() / PERIOD));
        }
        return vented;
    }

    /** Client side: what a line of {@link #products} says. */
    public List<Component> productLines() {
        List<Component> lines = new ArrayList<>();
        if (products.isEmpty()) return lines;
        for (String one : products.split(";")) {
            boolean lost = one.charAt(0) == '!';
            String[] pair = one.substring(lost ? 1 : 0).split("=");
            Component name = net.minecraft.core.registries.BuiltInRegistries.FLUID.get(ResourceLocation.parse(pair[0])).getFluidType().getDescription();
            lines.add(AirDesk.text(lost ? "product_lost" : "product", name, pair[1]));
        }
        return lines;
    }

    @Override
    protected boolean isReacting() {
        return readout[STATE] == WORKING || readout[STATE] == WEAK || readout[STATE] == COOLING;
    }

    @Override
    protected boolean inDanger() {
        return false;
    }

    @Override
    protected void melt(ServerLevel level) {}

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        draw = 0;
        paid = 0;
        Arrays.fill(drawn, 0);
        if (isRemote()) return;
        spin = 0;
        int[] next = new int[readout.length];
        next[STATE] = OFF;
        next[COLD] = readout[COLD];
        sync(next, "");
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        for (int i = 0; i < FILTERS; i++) Block.popResource(getLevel(), getBlockPos(), filters.getStackInSlot(i));
        for (int i = 0; i < FANS; i++) Block.popResource(getLevel(), getBlockPos(), rotors.getStackInSlot(i));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        needles.move(readout[COLD] / 100F, readout[FLOW] / 10F / (2 * FANS * (float) AIR.get()), Math.min(1, readout[DUST] / (100F * (float) DUST_MOST.get())), isWorkingEnabled() ? 1 : 0, readout[SPIN] / 100F);
        lastAngle = angle;
        angle += 0.55F * needles.at(SPIN_SPEED, 1);
        if (angle > Mth.TWO_PI) {
            angle -= Mth.TWO_PI;
            lastAngle -= Mth.TWO_PI;
        }
        if (isFormed()) AirFx.keep(this);
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(AirDesk.build(this, syncManager)
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(6, 6).setEnabledIf(box -> !isFormed())));
    }
}
