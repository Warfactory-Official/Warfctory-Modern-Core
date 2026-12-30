package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.Containers;
import net.minecraft.util.Mth;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableMultiblockMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluid;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.power.client.ChimneySmoke;
import com.norwood.wfcore.reactor.ReactorHatches;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Open crucible on a heating bed. The bed's heat sets how fast it melts. */
public class PrimitiveAlloyerMachine extends WorkableMultiblockMachine implements DeskOwner, IMuiMachine, HeatedRecipeLogic.Host {

    /**
     * {@code [back][up]}: 'C' brick or hatch, 'S' controller, 'D' brick the pot replaces, 'K' its floor, 'A' air.
     */
    public static final String[][] SLICES = { { "DSD", "DDD", " D " }, { "CKC", "DAD", "DAD" }, { "DCD", "DDD", " D " } };

    /** Indices of {@link #readout}; HEAT in EU/t, PROGRESS, OUTLET and LOST in thousandths, LEFT in seconds. */
    public static final int HEAT = 0, PROGRESS = 1, OUTLET = 2, STATE = 3, LEFT = 4, CELSIUS = 5, FROM = 6, TO = 7, LOST = 8;
    /** Values of STATE. */
    public static final int MELTING = 0, OFF = 1, NO_BED = 2, COLD = 3, EMPTY = 4, FULL = 5, WARMING = 6;
    /** Indices of {@link #needles}. */
    public static final int SPEED = 0, MELT = 1, STORED = 2, OUT = 3, SWITCH = 4, GLOW = 5, HEAT_DIAL = 6;
    private static final int PERIOD = 10;

    @SyncToClient
    private int[] readout = { 0, 0, 0, EMPTY, 0, 0, 0, 0, 0 };
    @SaveField
    final NotifiableItemStackHandler slag;
    @SaveField
    private int warmth;
    /** What it melts or melted last; its amount is one batch. */
    @SaveField
    @SyncToClient
    private String metal = "";
    @SaveField
    private int batch;
    @SyncToClient
    private int stored;
    /** Client side. */
    public final Needles needles = new Needles();

    private final ReactorHatches hatches = new ReactorHatches();
    @Nullable
    private TickableSubscription tick;
    final Hearth hearth = new Hearth();
    final RoomSmoke smoke = new RoomSmoke();
    /** Smoke in the room, thousandths. */
    @SyncToClient
    private int smoked;
    private final Hearth[] hearths = { hearth };
    private int age;
    private boolean masked;

    public PrimitiveAlloyerMachine(BlockEntityCreationInfo info) {
        super(info, new HeatedRecipeLogic());
        slag = attachTrait(new NotifiableItemStackHandler(1, IO.NONE, IO.OUT));
    }

    @Override
    public DeskControl control() {
        return DeskControl.WHEEL;
    }

    /** Ground centre of the pot. */
    public BlockPos base() {
        return getBlockPos().relative(getFrontFacing().getOpposite());
    }

    public int readout(int index) {
        return readout[index];
    }

    public int storedPercent() {
        return stored / 10;
    }

    /** At full pit heat 100. */
    public int speedPercent() {
        return (int) Math.round(100 * readout[HEAT] / HeatContent.ALLOYER_HEAT.get());
    }

    @Nullable
    public Fluid metal() {
        return metal.isEmpty() ? null : BuiltInRegistries.FLUID.get(ResourceLocation.parse(metal));
    }

    @Override
    public void starts(GTRecipe recipe) {
        for (var content : recipe.getOutputContents(FluidRecipeCapability.CAP)) {
            var fluids = ((SizedFluidIngredient) content.content()).getFluids();
            if (fluids.length > 0) melts(fluids[0]);
        }
    }

    private void melts(FluidStack stack) {
        batch = stack.getAmount();
        String id = BuiltInRegistries.FLUID.getKey(stack.getFluid()).toString();
        if (id.equals(metal)) return;
        metal = id;
        syncDataHolder.markClientSyncFieldDirty("metal");
    }

    @Override
    public Hearth[] hearths() {
        return hearths;
    }

    @Override
    public double heatPerStep() {
        return HeatContent.ALLOYER_HEAT.get();
    }

    @Override
    public double topSpeed(HeaterMachine bed) {
        return HeatContent.ALLOYER_SPEED.get(bed.kind).get();
    }

    /** What finds no room is thrown away. */
    @Override
    public void slag(ItemStack stack) {
        slag.storage.insertItem(0, hatches.give(stack), false);
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        Containers.dropItemStack(getLevel(), getBlockPos().getX(), getBlockPos().getY(), getBlockPos().getZ(), slag.getStackInSlot(0));
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (isRemote()) return;
        hatches.collect(getParts());
        tick = subscribeServerTick(tick, this::watch);
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        hatches.clear();
        hearth.bed = null;
        if (tick != null) {
            tick.unsubscribe();
            tick = null;
        }
    }

    private BlockPos mouth() {
        return base().above(3);
    }

    private void watch() {
        if (!isFormed() || !(getLevel() instanceof ServerLevel level)) return;
        if (age == 0 && warmth > 0) hearth.warm(warmth);
        hearth.tick(level.getGameTime());
        if (age++ % PERIOD != 0) return;
        HeaterMachine bed = hearth.bed = HeaterMachine.under(level, base());
        warmth = hearth.saved();
        Fluid fluid = metal();
        boolean busy = recipeLogic.getLastRecipe() != null && !recipeLogic.isIdle();
        HeatRange range = HeatRange.of(recipeLogic.getLastRecipe());
        int heat = (int) Math.round(hearth.takeCount() * HeatContent.ALLOYER_HEAT.get() / PERIOD), length = Math.max(1, recipeLogic.getMaxProgress()), done = busy ? recipeLogic.getProgress() : 0;
        int state = !isWorkingEnabled() ? OFF : bed == null ? NO_BED : busy ? heat > 0 ? MELTING : bed.isLit() ? WARMING : COLD :
                fluid != null && hatches.space(fluid, batch) < batch ? FULL : EMPTY;
        int left = busy && heat > 0 ? (int) Math.ceil((length - done) * HeatContent.ALLOYER_HEAT.get() / heat / 20) : 0;
        int[] next = { heat, 1000 * done / length, fluid == null ? 0 : (int) Math.round(1000 * hatches.outlet(fluid)), state, left,
                (int) Math.round(hearth.celsius()), range.from(), range.to(), busy ? (int) Math.round(1000 * ((HeatedRecipeLogic) recipeLogic).lost()) : 0 };
        if (!Arrays.equals(next, readout)) {
            readout = next;
            syncDataHolder.markClientSyncFieldDirty("readout");
        }
        smoke.tick(level, state == MELTING ? List.of(mouth()) : List.of(), PERIOD);
        int share = (int) Math.round(1000 * smoke.level());
        if (share != smoked) {
            smoked = share;
            syncDataHolder.markClientSyncFieldDirty("smoked");
        }
        int now = bed == null ? 0 : bed.readout(HeaterMachine.STORED);
        if (now != stored) {
            stored = now;
            syncDataHolder.markClientSyncFieldDirty("stored");
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        float speed = speedPercent() / 400F;
        needles.move(speed, readout[PROGRESS] / 1000F, stored / 1000F, readout[OUTLET] / 1000F, isWorkingEnabled() ? 1 : 0, Mth.clamp((readout[CELSIUS] - 500) / 900F, 0, 1), readout[CELSIUS] / BoilerDesk.DIAL);
        boolean melting = isFormed() && readout[STATE] == MELTING;
        if (melting) ChimneySmoke.keep(this, 0, base().getBottomCenter().add(0, 2.8, 0), 0.7, 0.3F * needles.at(GLOW, 1), ChimneySmoke.COAL);
        smoke.show(getLevel(), smoked > 0 ? mouth() : null, smoked / 1000.0);
        ChimneySmoke.fill(this, smoke);
        if (melting && getLevel().random.nextInt(36) == 0) {
            BlockPos at = base();
            double x = at.getX() + 0.1 + 0.8 * getLevel().random.nextDouble(), z = at.getZ() + 0.1 + 0.8 * getLevel().random.nextDouble();
            getLevel().addParticle(ParticleTypes.LAVA, x, at.getY() + 2.9, z, 0, 0.03, 0);
        }
        if (masked != isFormed()) {
            masked = isFormed();
            if (masked) RenderMaskManager.requestMask(getBlockPos(), this::hidden);
            else RenderMaskManager.requestUnmask(getBlockPos());
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (masked) {
            masked = false;
            RenderMaskManager.requestUnmask(getBlockPos());
        }
    }

    private List<BlockPos> hidden() {
        List<BlockPos> cells = new ArrayList<>();
        BlockPos middle = base();
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                boolean corner = x != 0 && z != 0, centre = x == 0 && z == 0;
                for (int up = 0; up < 3; up++) {
                    if (corner ? up < 2 : !centre && up > 0) cells.add(middle.offset(x, up, z));
                }
            }
        }
        return cells;
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(BoilerDesk.WIDTH, BoilerDesk.HEIGHT).margin(4, 2)
                .child(AlloyerDesk.build(this, syncManager))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(6, 6).setEnabledIf(box -> !isFormed())));
    }
}
