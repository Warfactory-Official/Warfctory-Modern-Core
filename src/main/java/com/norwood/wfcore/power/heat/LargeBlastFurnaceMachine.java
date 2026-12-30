package com.norwood.wfcore.power.heat;

import net.minecraft.util.Mth;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.pattern.PatternState;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.machine.multiblock.WorkableMultiblockMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.modifier.ModifierFunction;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.power.client.ChimneySmoke;
import com.norwood.wfcore.reactor.ReactorHatches;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;

/** A brick stack on a heating bed, with up to two more beside it. Every stack that is hot adds its speed. */
public class LargeBlastFurnaceMachine extends WorkableMultiblockMachine implements DeskOwner, IMuiMachine, HeatedRecipeLogic.Host {

    public static final int SLOTS = 2;
    /** Sides of the full furnace, for {@link #pattern}. */
    public static final int FULL_SIZE = BlastFurnaceShape.BOTH;
    /** Indices of {@link #readout}; PROGRESS and OUTLET in thousandths, LEFT in seconds, SPEED in percent, HEARTH and CELSIUS the first of three, LOST in thousandths. */
    public static final int STATE = 0, PROGRESS = 1, LEFT = 2, SPEED = 3, OUTLET = 4, HEARTH = 5, CELSIUS = 8, FROM = 11, TO = 12, LOST = 13;
    /** Values of STATE. */
    public static final int SMELTING = 0, OFF = 1, NO_BED = 2, COLD = 3, EMPTY = 4, FULL = 5, WARMING = 6;
    /** Values of a hearth. */
    public static final int ABSENT = 0, BEDLESS = 1, DEAD = 2, READY = 3, BURNING = 4;
    /** Indices of {@link #needles}, GLOW the first of three. */
    public static final int RATE = 0, DONE = 1, STORED = 2, OUT = 3, SWITCH = 4, GLOW = 5, HEAT_DIAL = 8;
    private static final int PERIOD = 10;
    private static final IBlockPattern[] PATTERNS = new IBlockPattern[BlastFurnaceShape.BOTH + 1];

    @SaveField
    final NotifiableItemStackHandler charge, made, slag;
    @SaveField
    @SyncToClient
    private int sides;
    @SyncToClient
    private int[] readout = { EMPTY, 0, 0, 0, 0, ABSENT, ABSENT, ABSENT, 0, 0, 0, 0, 0, 0 };
    @SaveField
    private int[] warmth = new int[BlastFurnaceShape.STACKS];
    @SyncToClient
    private int stored;
    /** Client side. */
    public final Needles needles = new Needles();

    private final ReactorHatches hatches = new ReactorHatches();
    final RoomSmoke smoke = new RoomSmoke();
    /** Smoke in the room in thousandths, and the stack it comes from or -1. */
    @SyncToClient
    private int[] smoked = { 0, -1 };
    final Hearth[] hearths = { new Hearth(), new Hearth(), new Hearth() };
    @Nullable
    private TickableSubscription tick;
    private int age;

    public LargeBlastFurnaceMachine(BlockEntityCreationInfo info) {
        super(info, new HeatedRecipeLogic());
        charge = attachTrait(new NotifiableItemStackHandler(SLOTS, IO.IN, IO.IN));
        made = attachTrait(new NotifiableItemStackHandler(SLOTS, IO.OUT, IO.OUT));
        slag = attachTrait(new NotifiableItemStackHandler(1, IO.NONE, IO.OUT));
    }

    public static IBlockPattern pattern(MultiblockMachineDefinition definition, int sides) {
        var pattern = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP, RelativeDirection.RIGHT);
        for (String[] slice : BlastFurnaceShape.slices(sides)) pattern.slice(slice);
        return pattern
                .where('S', controller(blocks(definition.getBlock())))
                .where('A', air())
                .where('B', blocks(GTBlocks.CASING_PRIMITIVE_BRICKS.get()))
                .where('C', blocks(GTBlocks.CASING_PRIMITIVE_BRICKS.get())
                        .or(abilities(PartAbility.IMPORT_ITEMS).setMaxGlobalLimited(4))
                        .or(abilities(PartAbility.STEAM_IMPORT_ITEMS).setMaxGlobalLimited(4))
                        .or(abilities(PartAbility.EXPORT_ITEMS).setMaxGlobalLimited(2))
                        .or(abilities(PartAbility.STEAM_EXPORT_ITEMS).setMaxGlobalLimited(2))
                        .or(abilities(PartAbility.EXPORT_FLUIDS).setMaxGlobalLimited(2)))
                .where(' ', any())
                .build();
    }

    /** Liquid steel instead of ingots where a fluid hatch takes it. */
    public static ModifierFunction modifyRecipe(MetaMachine machine, GTRecipe recipe) {
        if (!(machine instanceof LargeBlastFurnaceMachine furnace) || !furnace.hatches.hasFluidOutput()) return ModifierFunction.IDENTITY;
        return LargeBlastFurnaceMachine::poured;
    }

    private static GTRecipe poured(GTRecipe recipe) {
        List<Content> solid = new ArrayList<>(), liquid = new ArrayList<>();
        for (Content content : recipe.getOutputContents(ItemRecipeCapability.CAP)) {
            SizedIngredient item = (SizedIngredient) content.content();
            MaterialEntry entry = ChemicalHelper.getMaterialEntry(item.getItems()[0].getItem());
            int each = HeatedRecipeLogic.metalIn(entry.tagPrefix());
            if (each == 0) solid.add(content);
            else liquid.add(new Content(SizedFluidIngredient.of(entry.material().getFluid(each * item.count())), content.chance(), content.maxChance()));
        }
        GTRecipe poured = recipe.copy();
        poured.outputs.put(ItemRecipeCapability.CAP, solid);
        poured.outputs.put(FluidRecipeCapability.CAP, liquid);
        return poured;
    }

    @Override
    public DeskControl control() {
        return DeskControl.WHEEL;
    }

    /** Ground centre of a stack. */
    public BlockPos base(int stack) {
        return getBlockPos().relative(getFrontFacing().getOpposite()).relative(getFrontFacing().getClockWise(), (stack - BlastFurnaceShape.MIDDLE) * BlastFurnaceShape.APART);
    }

    public boolean has(int stack) {
        return BlastFurnaceShape.has(sides, stack);
    }

    public int readout(int index) {
        return readout[index];
    }

    public int storedPercent() {
        return stored / 10;
    }

    @Override
    public IBlockPattern getSubstructurePattern(String name) {
        if (PATTERNS[sides] == null) PATTERNS[sides] = pattern(getDefinition(), sides);
        return PATTERNS[sides];
    }

    @Override
    public PatternState checkStructurePattern(String name) {
        int standing = standing();
        if (standing != sides) {
            if (isFormed()) invalidateStructure(name);
            PatternState state = getPatternState(name);
            state.getCache().clear();
            state.setState(PatternState.CheckState.UNINITIALIZED);
            sides = standing;
            syncDataHolder.markClientSyncFieldDirty("sides");
        }
        return super.checkStructurePattern(name);
    }

    /** Side stacks that are complete; the known ones where the world is not loaded. */
    private int standing() {
        int found = 0;
        for (int stack = 0; stack < BlastFurnaceShape.STACKS; stack += 2) {
            if (!getLevel().isLoaded(base(stack))) return sides;
            if (complete(stack)) found |= BlastFurnaceShape.bit(stack);
        }
        return found;
    }

    private boolean complete(int stack) {
        int first = BlastFurnaceShape.first(stack);
        BlockPos corner = getBlockPos().relative(getFrontFacing().getClockWise(), first - BlastFurnaceShape.APART - 1);
        for (int up = 0; up < BlastFurnaceShape.height(stack); up++) {
            for (int side = 0; side < BlastFurnaceShape.APART; side++) {
                for (int back = 0; back < 3; back++) {
                    char cell = BlastFurnaceShape.at(first + side, up, back);
                    if (cell == ' ') continue;
                    BlockPos pos = corner.relative(getFrontFacing().getClockWise(), side).above(up).relative(getFrontFacing().getOpposite(), back);
                    var state = getLevel().getBlockState(pos);
                    boolean fits = cell == 'A' ? state.isAir() :
                            state.is(GTBlocks.CASING_PRIMITIVE_BRICKS.get()) || cell == 'C' && getLevel().getBlockEntity(pos) instanceof MultiblockPartMachine;
                    if (!fits) return false;
                }
            }
        }
        return true;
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
        for (Hearth hearth : hearths) hearth.bed = null;
        if (tick != null) {
            tick.unsubscribe();
            tick = null;
        }
    }

    @Override
    public Hearth[] hearths() {
        return hearths;
    }

    @Override
    public double heatPerStep() {
        return HeatContent.BLAST_HEAT.get();
    }

    @Override
    public double topSpeed(HeaterMachine bed) {
        return HeatContent.BLAST_SPEED.get(bed.kind).get();
    }

    /** What finds no room is thrown away. */
    @Override
    public void slag(ItemStack stack) {
        slag.storage.insertItem(0, hatches.give(stack), false);
    }

    private void watch() {
        if (!isFormed() || !(getLevel() instanceof ServerLevel level)) return;
        for (int stack = 0; stack < hearths.length; stack++) {
            if (age == 0 && warmth[stack] > 0) hearths[stack].warm(warmth[stack]);
            hearths[stack].tick(level.getGameTime());
        }
        if (age++ % PERIOD != 0) return;
        if (standing() != sides) {
            checkStructurePattern(DEFAULT_STRUCTURE);
            checkAndFormStructure();
            return;
        }
        int[] next = new int[readout.length];
        double speed = 0;
        boolean bed = false, lit = false;
        for (int stack = 0; stack < hearths.length; stack++) {
            Hearth hearth = hearths[stack];
            hearth.bed = has(stack) ? HeaterMachine.under(level, base(stack)) : null;
            bed |= hearth.bed != null;
            lit |= hearth.bed != null && hearth.bed.isLit();
            double steps = hearth.takeCount();
            speed += steps / PERIOD;
            warmth[stack] = hearth.saved();
            next[CELSIUS + stack] = (int) Math.round(hearth.celsius());
            next[HEARTH + stack] = !has(stack) ? ABSENT : hearth.bed == null ? BEDLESS : steps > 0 ? BURNING : hearth.bed.isLit() ? READY : DEAD;
        }
        boolean busy = recipeLogic.getLastRecipe() != null && !recipeLogic.isIdle();
        int length = Math.max(1, recipeLogic.getMaxProgress()), done = busy ? recipeLogic.getProgress() : 0;
        next[SPEED] = (int) Math.round(100 * speed);
        next[PROGRESS] = 1000 * done / length;
        next[LEFT] = busy && speed > 0 ? (int) Math.ceil((length - done) / speed / 20) : 0;
        ItemStack steel = made.getStackInSlot(0);
        next[OUTLET] = (int) Math.round(1000 * (hatches.hasFluidOutput() ? hatches.outlet(GTMaterials.Steel.getFluid()) : steel.getCount() / 64.0));
        next[STATE] = !isWorkingEnabled() ? OFF : !bed ? NO_BED : busy ? speed > 0 ? SMELTING : lit ? WARMING : COLD : full() ? FULL : EMPTY;
        HeatRange range = HeatRange.of(recipeLogic.getLastRecipe());
        next[FROM] = range.from();
        next[TO] = range.to();
        next[LOST] = busy ? (int) Math.round(1000 * ((HeatedRecipeLogic) recipeLogic).lost()) : 0;
        if (!Arrays.equals(next, readout)) {
            readout = next;
            syncDataHolder.markClientSyncFieldDirty("readout");
        }
        smoke(level);
        HeaterMachine middle = hearths[BlastFurnaceShape.MIDDLE].bed;
        int now = middle == null ? 0 : middle.readout(HeaterMachine.STORED);
        if (now != stored) {
            stored = now;
            syncDataHolder.markClientSyncFieldDirty("stored");
        }
    }

    private BlockPos mouth(int stack) {
        return base(stack).above(BlastFurnaceShape.height(stack));
    }

    private void smoke(ServerLevel level) {
        List<BlockPos> mouths = new ArrayList<>();
        for (int stack = 0; stack < hearths.length; stack++) if (readout[HEARTH + stack] == BURNING) mouths.add(mouth(stack));
        smoke.tick(level, mouths, PERIOD);
        int from = -1;
        for (int stack = 0; stack < hearths.length; stack++) if (smoke.level() > 0 && mouth(stack).equals(smoke.mouth())) from = stack;
        int[] next = { (int) Math.round(1000 * smoke.level()), from };
        if (Arrays.equals(next, smoked)) return;
        smoked = next;
        syncDataHolder.markClientSyncFieldDirty("smoked");
    }

    private boolean full() {
        if (hatches.hasFluidOutput() && hatches.space(GTMaterials.Steel.getFluid(), 144) < 144) return true;
        if (hatches.hasItemOutput()) return false;
        for (int slot = 0; slot < SLOTS; slot++) {
            if (made.getStackInSlot(slot).isEmpty()) return false;
        }
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack stack = made.getStackInSlot(slot);
            if (stack.getCount() == stack.getMaxStackSize()) return true;
        }
        return false;
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        needles.move(readout[SPEED] / 900F, readout[PROGRESS] / 1000F, stored / 1000F, readout[OUTLET] / 1000F, isWorkingEnabled() ? 1 : 0,
                glow(0), glow(1), glow(2), readout[CELSIUS + BlastFurnaceShape.MIDDLE] / BoilerDesk.DIAL);
        if (!isFormed()) return;
        smoke.show(getLevel(), smoked[1] < 0 ? null : mouth(smoked[1]), smoked[0] / 1000.0);
        ChimneySmoke.fill(this, smoke);
        for (int stack = 0; stack < BlastFurnaceShape.STACKS; stack++) {
            if (readout[HEARTH + stack] != BURNING) continue;
            ChimneySmoke.keep(this, stack, base(stack).getBottomCenter().add(0, BlastFurnaceShape.height(stack) + 0.3, 0), 0.4, glow(stack), ChimneySmoke.COAL);
        }
    }

    private float glow(int stack) {
        return has(stack) ? Mth.clamp((readout[CELSIUS + stack] - 500) / 900F, 0, 1) : 0;
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        Containers.dropItemStack(getLevel(), getBlockPos().getX(), getBlockPos().getY(), getBlockPos().getZ(), slag.getStackInSlot(0));
        for (int slot = 0; slot < SLOTS; slot++) {
            for (var items : List.of(charge, made)) {
                Containers.dropItemStack(getLevel(), getBlockPos().getX(), getBlockPos().getY(), getBlockPos().getZ(), items.getStackInSlot(slot));
            }
        }
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(BoilerDesk.WIDTH, BoilerDesk.HEIGHT).margin(4, 2)
                .child(BlastDesk.build(this, syncManager))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(6, 6).setEnabledIf(box -> !isFormed())));
    }
}
