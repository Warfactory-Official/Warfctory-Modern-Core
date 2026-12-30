package com.norwood.wfcore.reactor.research;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.IControllable;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.sound.Voices;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.screen.MachineScreens;
import com.norwood.wfcore.screen.ScreenFeed;
import com.norwood.wfcore.screen.ScreenSource;
import com.norwood.wfcore.reactor.Meltdown;
import com.norwood.wfcore.reactor.OpenCore;
import com.norwood.wfcore.reactor.ReactorFuelState;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.ScramControls;
import com.norwood.wfcore.reactor.ScramHost;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;

import static com.norwood.wfcore.reactor.research.ResearchReactorContent.*;

/** Reactor to stand in a pool of the player's own: the water next to it cools and shields it. No power, isotopes only. */
public class ResearchReactorMachine extends MetaMachine implements IMuiMachine, IControllable, ScramHost {

    public static final int BLOCKS = 3, CAPSULES = 4;
    /** Water blocks that can touch it: three round each block, one under and one above. */
    public static final int MOST_WATER = 4 * BLOCKS + 2;
    private static final int CORE_WATER = 8;
    /** Indices of {@link #readout}; ROD and TARGET are percent withdrawn. */
    public static final int STATUS = 0, HEAT = 1, FLUX = 2, ROD = 3, TARGET = 4, WATER = 5, MELTS_AT = 6;
    private static final int READOUTS = 7;
    /** Order in which plates are filled in by hand: the middle has the most neighbours. */
    private static final int[] ORDER = { 5, 6, 1, 2, 9, 10, 4, 7, 0, 3, 8, 11 };
    private static final int SYNC_PERIOD = 10, POOL_PERIOD = 20, BUCKET = 1000;
    private static final double GLOW_FLUX = 120, BUTTON_Y = 2.59, BUTTON_OUT = 0.6, CAPSULE_Y = 0.5, CAPSULE_OUT = 0.4, FULL_LEAK_FLUX = 300;

    public enum Status {
        SCRAMMED,
        IDLE,
        RUNNING,
        HOT
    }

    @SaveField
    private final NotifiableItemStackHandler fuel;
    @SaveField
    private final NotifiableItemStackHandler targets;
    private final ResearchReactorSim sim = new ResearchReactorSim();
    @SaveField
    private long[] plateFlux = new long[0];
    @SaveField
    @SyncToClient
    private boolean workingEnabled = true;
    @SaveField
    private int rodSetting;
    @SaveField
    private float rodLevel;
    @SaveField
    private double temperatureExact = 20;
    @SaveField
    private double evaporated;

    @SyncToClient
    private int[] readout = new int[READOUTS];
    /** Item ids of the plates, then of the capsules. */
    @SyncToClient
    private int[] slotItems = new int[ResearchReactorSim.PLATES + CAPSULES];
    /** Percent worn, or percent of the dose received. */
    @SyncToClient
    private int[] slotWear = new int[ResearchReactorSim.PLATES + CAPSULES];
    /** Until the dose is full at the present flux; -1 = never. */
    @SyncToClient
    private int[] secondsLeft = { -1, -1, -1, -1 };

    private final Voices voices = new Voices();
    @Nullable
    private TickableSubscription tick;
    private double flux;
    /** Server side. */
    private ScreenSource screen;
    private int water = -1, dryCore;
    private boolean lost;
    /** Client side. */
    private float button, buttonBefore, glow, glowBefore, lift, liftBefore;

    public ResearchReactorMachine(BlockEntityCreationInfo info) {
        super(info);
        fuel = attachTrait(new Rack(ResearchReactorSim.PLATES, stack -> TUNING.fuel(stack) != null) {

            @Override
            ItemStack finished(ItemStack stack) {
                return TUNING.fuel(stack) == null ? stack : ItemStack.EMPTY;
            }
        });
        targets = attachTrait(new Rack(CAPSULES, stack -> TARGETS.fuel(stack) != null) {

            @Override
            ItemStack finished(ItemStack stack) {
                ItemStack out = product(stack);
                return TARGETS.fuel(out) == null ? out : ItemStack.EMPTY;
            }
        });
    }

    /** One item a slot; pipes put in what fits and take only what is finished. */
    private abstract static class Rack extends NotifiableItemStackHandler {

        Rack(int slots, Predicate<ItemStack> fits) {
            super(slots, IO.NONE, IO.BOTH, size -> new CustomItemStackHandler(size) {

                @Override
                public int getSlotLimit(int slot) {
                    return 1;
                }
            });
            setFilter(fits);
        }

        /** What a pipe gets for {@code stack}, or nothing. */
        abstract ItemStack finished(ItemStack stack);

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            ItemStack stack = getStackInSlot(slot), out = stack.isEmpty() || amount < 1 ? ItemStack.EMPTY : finished(stack).copy();
            if (!out.isEmpty() && !simulate) setStackInSlot(slot, ItemStack.EMPTY);
            return out;
        }
    }

    /** The isotope once a capsule's dose is full, else the capsule itself. */
    static ItemStack product(ItemStack capsule) {
        ReactorTuning.Fuel row = TARGETS.fuel(capsule);
        return row != null && ReactorFuelState.of(capsule).burnup() >= 1 ? row.spentStack() : capsule;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (isRemote()) return;
        sim.restore(plateFlux);
        screen = MachineScreens.of(this);
        tick = subscribeServerTick(tick, this::run);
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (tick != null) tick.unsubscribe();
        tick = null;
    }

    public int readout(int index) {
        return readout[index];
    }

    /** Capsules follow the plates. */
    public int slotItem(int slot) {
        return slotItems[slot];
    }

    public int slotWear(int slot) {
        return slotWear[slot];
    }

    public boolean slotSpent(int plate) {
        return slotItems[plate] == BuiltInRegistries.ITEM.getId(PLATE_SPENT.get());
    }

    public int secondsLeft(int capsule) {
        return secondsLeft[capsule];
    }

    public Status shownStatus() {
        return Status.values()[readout[STATUS]];
    }

    public double flux() {
        return flux;
    }

    public double temperature() {
        return temperatureExact;
    }

    void setTemperature(double celsius) {
        temperatureExact = celsius;
    }

    public NotifiableItemStackHandler fuelSlots() {
        return fuel;
    }

    public NotifiableItemStackHandler targetSlots() {
        return targets;
    }

    /** Percent the rods are to be withdrawn. */
    public void setRodSetting(int percent) {
        rodSetting = Mth.clamp(percent, 0, 100);
        setChanged();
    }

    /** Percent of travel the rods go further out. */
    public void moveRods(int step) {
        setRodSetting(rodSetting + step);
    }

    /** Plates may be handled. Either side. */
    public boolean rodsIn() {
        return isRemote() ? readout[ROD] == 0 : rodLevel <= 0;
    }

    /** Where the next plate goes in, or the next one comes out; -1 = none. */
    int nextPlate(boolean take) {
        int last = -1;
        for (int slot : ORDER) {
            ItemStack plate = fuel.getStackInSlot(slot);
            if (plate.isEmpty()) {
                if (!take) return slot;
            } else if (take) {
                if (TUNING.fuel(plate) == null) return slot;
                last = slot;
            }
        }
        return last;
    }

    /** {@link #nextPlate} on the client, from what it was sent. */
    int shownPlate(boolean take) {
        int last = -1;
        for (int slot : ORDER) {
            if (slotItems[slot] == 0) {
                if (!take) return slot;
            } else if (take) {
                if (TUNING.fuel(new ItemStack(BuiltInRegistries.ITEM.byId(slotItems[slot]))) == null) return slot;
                last = slot;
            }
        }
        return last;
    }

    /** Side a capsule hangs on: clockwise from the front, seen from above. */
    private Direction side(int capsule) {
        Direction side = getFrontFacing();
        for (int i = 0; i < capsule; i++) side = side.getClockWise();
        return side;
    }

    public Vec3 capsulePoint(int capsule) {
        return getBlockPos().getBottomCenter().add(0, CAPSULE_Y, 0).relative(side(capsule), CAPSULE_OUT);
    }

    public Vec3 core() {
        return getBlockPos().getCenter();
    }

    @Override
    public BlockPos scramBlock() {
        return getBlockPos().above(BLOCKS - 1);
    }

    @Override
    public Vec3 scramButton() {
        return getBlockPos().getBottomCenter().add(0, BUTTON_Y, 0).relative(getFrontFacing(), BUTTON_OUT);
    }

    @Override
    public void hitScram() {
        setWorkingEnabled(!workingEnabled);
        getLevel().playSound(null, scramBlock(), SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 1, workingEnabled ? 1.2F : 0.6F);
    }

    @Override
    public boolean isWorkingEnabled() {
        return workingEnabled;
    }

    @Override
    public void setWorkingEnabled(boolean enabled) {
        if (workingEnabled == enabled) return;
        workingEnabled = enabled;
        if (!enabled && getLevel() instanceof ServerLevel level) voices.play(level, scramBlock(), WFSounds.SCRAM.get(), 14, 2);
        syncDataHolder.markClientSyncFieldDirty("workingEnabled");
    }

    public float getButton(float partialTick) {
        return Mth.lerp(partialTick, buttonBefore, button);
    }

    /** 0 dark to 1. */
    public float getGlow(float partialTick) {
        return Mth.lerp(partialTick, glowBefore, glow);
    }

    /** Share the rods are withdrawn. */
    public float getLift(float partialTick) {
        return Mth.lerp(partialTick, liftBefore, lift);
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        buttonBefore = button;
        button = Mth.approach(button, workingEnabled ? 0 : 1, 0.34F);
        glowBefore = glow;
        glow += 0.15F * ((float) (1 - Math.exp(-readout[FLUX] / GLOW_FLUX)) - glow);
        liftBefore = lift;
        lift += 0.2F * (readout[ROD] / 100F - lift);
        ScramControls.keep(this);
        ResearchReactorControls.keep(this);
        if (glow > 0.02F) bubble(getLevel(), getLevel().random);
    }

    private void bubble(Level level, RandomSource random) {
        if (random.nextFloat() > 0.15F + 0.85F * glow) return;
        Direction side = Direction.from2DDataValue(random.nextInt(4));
        Vec3 at = getBlockPos().getBottomCenter().relative(side, 0.56).relative(side.getClockWise(), random.nextDouble() - 0.5).add(0, 0.2 + 0.6 * random.nextDouble(), 0);
        level.addParticle(readout[HEAT] >= 100 ? ParticleTypes.BUBBLE_COLUMN_UP : ParticleTypes.BUBBLE, at.x, at.y, at.z, 0, 0.05 + 0.1 * glow, 0);
        if (random.nextInt(60) == 0) {
            level.playLocalSound(at.x, at.y, at.z, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.3F + 0.4F * glow, 0.8F + 0.3F * random.nextFloat(), false);
        }
    }

    private void run() {
        if (!(getLevel() instanceof ServerLevel level) || lost) return;
        long time = getOffsetTimer();
        if (water < 0 || time % POOL_PERIOD == 0) countWater(level);
        rodLevel = Mth.approach(rodLevel, workingEnabled ? rodSetting / 100F : 0, (float) ROD_SPEED.get());

        double poison = 0;
        for (int i = 0; i < CAPSULES; i++) {
            ReactorTuning.Fuel row = TARGETS.fuel(targets.getStackInSlot(i));
            if (row != null) poison += row.get(ABSORPTION);
        }
        for (int i = 0; i < ResearchReactorSim.PLATES; i++) {
            ReactorTuning.Fuel row = TUNING.fuel(fuel.getStackInSlot(i));
            if (row == null) sim.empty(i);
            else sim.plate(i, ResearchReactorSim.Reaction.values()[(int) row.get(REACTION)], row.get(REACTIVITY));
        }
        flux = sim.step(rodLevel / (1 + poison));
        burn();
        irradiate();
        cool(level);
        if (temperatureExact > MELTDOWN_TEMPERATURE.get()) {
            melt(level);
            return;
        }
        if (time % POOL_PERIOD == 0) {
            alarm(level);
            if (flux > 1 && dryCore > 0) {
                double rad = DRY_RADIATION.get() * dryCore / CORE_WATER * Math.min(1, flux / FULL_LEAK_FLUX);
                OpenCore.radiate(level, List.of(new OpenCore.Opening(getBlockPos().getBottomCenter(), rad)));
            }
        }
        if (time % SYNC_PERIOD == 0) report();
        ScreenFeed.serve(level, getBlockPos(), screen);
    }

    private void burn() {
        for (int i = 0; i < ResearchReactorSim.PLATES; i++) {
            ItemStack stack = fuel.getStackInSlot(i);
            ReactorTuning.Fuel row = TUNING.fuel(stack);
            if (row == null) continue;
            double life = row.get(LIFE);
            if (life <= 0 || sim.wear(i) <= 0) continue;
            double burnup = ReactorFuelState.of(stack).burnup() + sim.wear(i) / life;
            if (burnup >= 1) {
                sim.empty(i);
                fuel.setStackInSlot(i, row.spentStack());
            } else {
                wear(fuel, stack, burnup);
            }
        }
    }

    private void irradiate() {
        if (flux <= 0) return;
        for (int i = 0; i < CAPSULES; i++) {
            ItemStack stack = targets.getStackInSlot(i);
            ReactorTuning.Fuel row = TARGETS.fuel(stack);
            if (row == null) continue;
            double received = ReactorFuelState.of(stack).burnup() + flux / 20 / row.get(DOSE);
            if (received >= 1 + OVEREXPOSURE.get()) targets.setStackInSlot(i, WASTE.asStack());
            else wear(targets, stack, received);
        }
    }

    private static void wear(NotifiableItemStackHandler slots, ItemStack stack, double share) {
        ReactorFuelState state = ReactorFuelState.of(stack);
        new ReactorFuelState(share, 0, state.coreHeat(), state.skinHeat()).write(stack);
        slots.onContentsChanged();
    }

    private void cool(ServerLevel level) {
        double hot = temperatureExact + flux * HEAT_PER_FLUX.get();
        double removed = water > 0 ? (hot - 20) * POOL_COOLING.get() * water / FULL_COOLING_WATER.get() : DRY_COOLING.get();
        temperatureExact = Math.max(20, hot - removed);
        if (water == 0 || flux <= 0 && temperatureExact < 100) return;
        evaporated += EVAPORATION.get() + flux * EVAPORATION_PER_FLUX.get();
        if (evaporated < BUCKET) return;
        evaporated -= BUCKET;
        boilOff(level);
    }

    private static boolean isWater(Level level, BlockPos pos) {
        return level.getFluidState(pos).isSourceOfType(Fluids.WATER);
    }

    /** Takes one block off the surface next to the reactor. */
    private void boilOff(ServerLevel level) {
        for (int up = BLOCKS - 1; up >= 0; up--) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos.MutableBlockPos at = getBlockPos().above(up).relative(side).mutable();
                if (!isWater(level, at)) continue;
                while (isWater(level, at.above())) at.move(Direction.UP);
                if (level.getBlockState(at).is(Blocks.WATER)) {
                    level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
                    countWater(level);
                    return;
                }
            }
        }
    }

    private void countWater(ServerLevel level) {
        int touching = (isWater(level, getBlockPos().below()) ? 1 : 0) + (isWater(level, getBlockPos().above(BLOCKS)) ? 1 : 0);
        dryCore = CORE_WATER;
        for (int up = 0; up < BLOCKS; up++) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (!isWater(level, getBlockPos().above(up).relative(side))) continue;
                touching++;
                if (up < CORE_WATER / 4) dryCore--;
            }
        }
        water = touching;
    }

    private void alarm(ServerLevel level) {
        double warning = WARNING_TEMPERATURE.get();
        if (temperatureExact < warning) return;
        double share = (temperatureExact - warning) / Math.max(1, MELTDOWN_TEMPERATURE.get() - warning);
        voices.play(level, scramBlock(), WFSounds.PLANT_ALARM.get(), 80, 4);
        Vec3 top = scramBlock().above().getBottomCenter();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, top.x, top.y + 0.2, top.z, (int) (4 + 16 * share), 0.5, 0.2, 0.5, 0.02);
    }

    private void melt(ServerLevel level) {
        if (lost) return;
        lost = true;
        for (int i = 0; i < ResearchReactorSim.PLATES; i++) fuel.setStackInSlot(i, ItemStack.EMPTY);
        for (int i = 0; i < CAPSULES; i++) targets.setStackInSlot(i, ItemStack.EMPTY);
        Meltdown.run(level, getBlockPos(), List.of(getBlockPos(), getBlockPos().above()), (float) BLAST_POWER.get(), RELEASE.get());
    }

    @Override
    public void onMachineDestroyed() {
        if (temperatureExact >= WARNING_TEMPERATURE.get() && getLevel() instanceof ServerLevel level) melt(level);
        super.onMachineDestroyed();
    }

    private void report() {
        plateFlux = sim.pending();
        Status status = temperatureExact >= WARNING_TEMPERATURE.get() ? Status.HOT : !workingEnabled ? Status.SCRAMMED : flux > 1 ? Status.RUNNING : Status.IDLE;
        int[] shown = new int[READOUTS];
        shown[STATUS] = status.ordinal();
        shown[HEAT] = (int) Math.round(temperatureExact);
        shown[FLUX] = (int) flux;
        shown[ROD] = rodLevel > 0 ? Math.max(1, Math.round(rodLevel * 100)) : 0;
        shown[TARGET] = rodSetting;
        shown[WATER] = water;
        shown[MELTS_AT] = MELTDOWN_TEMPERATURE.asInt();
        int[] items = new int[slotItems.length], worn = new int[slotWear.length], left = new int[CAPSULES];
        for (int i = 0; i < items.length; i++) {
            int capsule = i - ResearchReactorSim.PLATES;
            ItemStack stack = capsule < 0 ? fuel.getStackInSlot(i) : targets.getStackInSlot(capsule);
            ReactorTuning.Fuel row = (capsule < 0 ? TUNING : TARGETS).fuel(stack);
            double share = row == null ? 0 : ReactorFuelState.of(stack).burnup();
            items[i] = stack.isEmpty() ? 0 : BuiltInRegistries.ITEM.getId(stack.getItem());
            worn[i] = (int) (100 * Math.min(1, share));
            if (capsule >= 0) left[capsule] = row == null || flux < 1 ? -1 : (int) Math.ceil(Math.max(0, 1 - share) * row.get(DOSE) / flux);
        }
        if (!Arrays.equals(shown, readout)) {
            readout = shown;
            syncDataHolder.markClientSyncFieldDirty("readout");
        }
        if (!Arrays.equals(items, slotItems)) {
            slotItems = items;
            syncDataHolder.markClientSyncFieldDirty("slotItems");
        }
        if (!Arrays.equals(worn, slotWear)) {
            slotWear = worn;
            syncDataHolder.markClientSyncFieldDirty("slotWear");
        }
        if (!Arrays.equals(left, secondsLeft)) {
            secondsLeft = left;
            syncDataHolder.markClientSyncFieldDirty("secondsLeft");
        }
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(ResearchReactorDesk.WIDTH, ResearchReactorDesk.HEIGHT).margin(4, 2).child(ResearchReactorDesk.build(this, syncManager)));
    }
}
