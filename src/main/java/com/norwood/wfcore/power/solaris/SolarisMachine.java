package com.norwood.wfcore.power.solaris;

import com.gregtechceu.gtceu.common.block.CoilBlock;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.multiblock.CoilWorkableElectricMultiblockMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.modifier.ModifierFunction;
import com.gregtechceu.gtceu.api.recipe.modifier.ParallelLogic;
import com.gregtechceu.gtceu.api.recipe.modifier.RecipeModifier;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTRecipeModifiers;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.power.heat.DeskControl;
import com.norwood.wfcore.power.heat.DeskOwner;
import com.norwood.wfcore.power.heat.Needles;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;

/** Blast furnace on electricity; sunlight from linked mirrors lets it run several recipes at once for the price of one. */
public class SolarisMachine extends CoilWorkableElectricMultiblockMachine implements DeskOwner {

    /** Indices of {@link #readout}. SUNS, LIMIT and RUNS in tenths, LOST and PROGRESS in thousandths, LEFT in seconds, STRENGTH in percent. */
    public static final int STATE = 0, SUNS = 1, LIMIT = 2, RUNS = 3, BATCH = 4, LOST = 5, PROGRESS = 6, LEFT = 7, LINKED = 8, LIT = 9, STRENGTH = 10;
    /** Values of STATE. */
    public static final int EMPTY = 0, SMELTING = 1, OFF = 2, NO_POWER = 3, SCORCHING = 4;
    /** Indices of {@link #needles}. */
    public static final int LIGHT_DIAL = 0, RUNS_DIAL = 1, DONE = 2, SWITCH = 3, GLOW = 4;
    /** Light at the end of the dial, in shares of what the coils take. */
    public static final float DIAL = 1.5F;
    /** Mirrors one tower takes. */
    static final int MOST_MIRRORS = 64;
    private static final int PERIOD = 10, CHECKS = 8, REACH = 63;
    private static final double SURFACE = 1.04;

    public enum Link {
        LINKED, TOO_FAR, FULL, NOT_FORMED
    }

    /** {@link #pack} of every linked mirror. */
    @SaveField
    private int[] mirrors = {};
    private final BitSet shining = new BitSet();
    @SaveField
    @SyncToClient
    private int layers = SolarisShape.LEAST;
    /** The mirrors whose light arrives. */
    @SyncToClient
    private int[] beams = {};
    @SyncToClient
    private int[] readout = new int[11];
    /** Client side. */
    public final Needles needles = new Needles();

    private double suns;
    private int checked;
    private boolean masked;
    @Nullable
    private TickableSubscription tick;

    public SolarisMachine(BlockEntityCreationInfo info) {
        super(info, new SolarisLogic());
    }

    public int readout(int index) {
        return readout[index];
    }

    public int layers() {
        return layers;
    }

    public int beamCount() {
        return beams.length;
    }

    /** Ground cell of a mirror whose light arrives. */
    public BlockPos beam(int index) {
        return unpack(beams[index]);
    }

    @Override
    public DeskControl control() {
        return DeskControl.LEVER;
    }

    /** Middle of the base. */
    public BlockPos foot() {
        return getBlockPos().below().relative(getFrontFacing().getOpposite(), SolarisShape.MIDDLE);
    }

    /** Lowest cell of the model on top. */
    public BlockPos crown() {
        return foot().above(SolarisShape.BASE.length + layers + 1);
    }

    /** Where light from {@code mirror} hits the receiver. */
    public Vec3 target(Vec3 mirror) {
        Vec3 middle = crown().getBottomCenter().add(0, 1.5, 0);
        Vec3 out = new Vec3(mirror.x - middle.x, 0, mirror.z - middle.z).normalize();
        return middle.add(out.scale(SURFACE));
    }

    private int pack(BlockPos mirror) {
        BlockPos d = mirror.subtract(getBlockPos());
        return (d.getX() + REACH) | (d.getY() + REACH) << 8 | (d.getZ() + REACH) << 16;
    }

    private BlockPos unpack(int packed) {
        return getBlockPos().offset((packed & 255) - REACH, (packed >> 8 & 255) - REACH, (packed >> 16 & 255) - REACH);
    }

    /** No further from the tower than the receiver stands above it. */
    boolean reaches(BlockPos mirror) {
        Vec3 way = target(mirror.getCenter()).subtract(mirror.getCenter());
        return way.y > 0 && way.horizontalDistance() <= way.y;
    }

    Link link(BlockPos mirror) {
        if (!isFormed()) return Link.NOT_FORMED;
        if (!reaches(mirror)) return Link.TOO_FAR;
        int packed = pack(mirror);
        if (Arrays.stream(mirrors).anyMatch(m -> m == packed)) return Link.LINKED;
        if (mirrors.length >= MOST_MIRRORS) return Link.FULL;
        mirrors = Arrays.copyOf(mirrors, mirrors.length + 1);
        mirrors[mirrors.length - 1] = packed;
        look(mirrors.length - 1);
        setChanged();
        return Link.LINKED;
    }

    int linked() {
        return mirrors.length;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (isRemote() || !isFormed()) return;
        int high = 0;
        BlockPos coil = foot().above(SolarisShape.BASE.length).relative(getFrontFacing());
        while (getLevel().getBlockState(coil.above(high)).getBlock() instanceof CoilBlock) high++;
        if (high != layers) {
            layers = high;
            syncDataHolder.markClientSyncFieldDirty("layers");
        }
        for (int i = 0; i < mirrors.length; i++) look(i);
        tick = subscribeServerTick(tick, this::watch);
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        if (tick == null) return;
        tick.unsubscribe();
        tick = null;
        suns = 0;
    }

    /** Whether light of mirror {@code i} arrives; false for one that is gone. */
    private boolean look(int i) {
        BlockPos at = unpack(mirrors[i]);
        Level level = getLevel();
        if (!level.isLoaded(at)) return true;
        if (!(level.getBlockEntity(at) instanceof MirrorBlockEntity mirror) || !getBlockPos().equals(mirror.target())) return false;
        Vec3 eye = MirrorBlock.eye(at), goal = target(eye);
        shining.set(i, reaches(at) && level.canSeeSky(at) && arrives(level.clip(new ClipContext(eye, goal, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()))));
        return true;
    }

    private boolean arrives(BlockHitResult hit) {
        BlockPos off = hit.getBlockPos().subtract(foot());
        return hit.getType() == HitResult.Type.MISS || Math.abs(off.getX()) <= 1 && Math.abs(off.getZ()) <= 1;
    }

    private void forget(int i) {
        int last = mirrors.length - 1;
        mirrors[i] = mirrors[last];
        shining.set(i, shining.get(last));
        shining.clear(last);
        mirrors = Arrays.copyOf(mirrors, last);
        setChanged();
    }

    private void watch() {
        if (getOffsetTimer() % PERIOD != 0) return;
        for (int n = 0; n < CHECKS && mirrors.length > 0; n++) {
            checked = (checked + 1) % mirrors.length;
            if (!look(checked)) forget(checked);
        }
        double strength = Sun.strength(getLevel(), crown());
        suns = shining.cardinality() * strength;
        int[] lit = strength > 0 ? shining.stream().map(i -> mirrors[i]).sorted().toArray() : new int[0];
        if (!Arrays.equals(lit, beams)) {
            beams = lit;
            syncDataHolder.markClientSyncFieldDirty("beams");
        }
        sendReadout(strength);
    }

    private void sendReadout(double strength) {
        SolarisLogic logic = (SolarisLogic) recipeLogic;
        GTRecipe recipe = logic.getLastRecipe();
        boolean busy = recipe != null && !logic.isIdle();
        int length = Math.max(1, logic.getMaxProgress()), done = busy ? logic.getProgress() : 0;
        int[] next = new int[readout.length];
        next[STATE] = !isWorkingEnabled() ? OFF : !busy ? EMPTY : logic.isWaiting() ? NO_POWER : loss() > 0 ? SCORCHING : SMELTING;
        next[SUNS] = (int) Math.round(10 * suns);
        next[LIMIT] = (int) Math.round(10 * limit());
        next[RUNS] = (int) Math.round(10 * runs());
        next[BATCH] = busy ? recipe.parallels : 0;
        next[LOST] = busy ? (int) Math.round(1000 * logic.lost()) : 0;
        next[PROGRESS] = 1000 * done / length;
        next[LEFT] = busy ? (int) Math.ceil((length - done) / Math.min(1, runs() / Math.max(1, recipe.parallels)) / 20) : 0;
        next[LINKED] = mirrors.length;
        next[LIT] = shining.cardinality();
        next[STRENGTH] = (int) Math.round(100 * strength);
        if (Arrays.equals(next, readout)) return;
        readout = next;
        syncDataHolder.markClientSyncFieldDirty("readout");
    }

    /** Recipes at once the light allows, before rounding. */
    double runs() {
        return Sun.runs(suns, SolarisContent.MIRRORS_PER_RUN.get(), SolarisContent.MOST_RUNS.get());
    }

    double limit() {
        return Sun.limit(layers, getCoilType().getCoilTemperature(), SolarisContent.KELVIN_PER_MIRROR.get());
    }

    double loss() {
        return Sun.loss(suns, limit(), SolarisContent.MOST_LOSS.get());
    }

    public static ModifierFunction modifyRecipe(MetaMachine machine, GTRecipe recipe) {
        if (!(machine instanceof SolarisMachine furnace)) return RecipeModifier.nullWrongType(SolarisMachine.class, machine);
        ModifierFunction coils = GTRecipeModifiers.ebfOverclock(machine, recipe);
        GTRecipe one = coils.apply(recipe);
        if (one == null) return coils;
        int runs = ParallelLogic.getParallelAmountWithoutEU(furnace, one, (int) furnace.runs());
        return runs <= 1 ? coils : coils.andThen(ModifierFunction.builder().parallels(runs).modifyAllContents(ContentModifier.multiplier(runs)).build());
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        float limit = Math.max(1, readout[LIMIT]);
        needles.move(readout[SUNS] / limit / DIAL, readout[RUNS] / 90F, readout[PROGRESS] / 1000F, isWorkingEnabled() ? 1 : 0, Math.min(1, readout[SUNS] / limit));
        if (masked == isFormed()) return;
        masked = isFormed();
        if (masked) RenderMaskManager.requestMask(getBlockPos(), this::crownBlocks);
        else RenderMaskManager.requestUnmask(getBlockPos());
    }

    private List<BlockPos> crownBlocks() {
        List<BlockPos> blocks = new ArrayList<>();
        BlockPos low = crown();
        BlockPos.betweenClosed(low.offset(-1, 0, -1), low.offset(1, SolarisShape.CROWN - 1, 1)).forEach(pos -> blocks.add(pos.immutable()));
        return blocks;
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (!masked) return;
        masked = false;
        RenderMaskManager.requestUnmask(getBlockPos());
    }

    /** The tower and all its mirrors. */
    public AABB bounds() {
        AABB box = AABB.encapsulatingFullBlocks(foot().offset(-3, 0, -3), crown().offset(3, 5, 3));
        for (int i = 0; i < beams.length; i++) box = box.minmax(new AABB(beam(i)));
        return box;
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(SolarisDesk.build(this, syncManager)
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(6, 6).setEnabledIf(box -> !isFormed())));
    }
}
