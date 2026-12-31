package com.norwood.wfcore.gunworks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import net.neoforged.neoforge.common.crafting.SizedIngredient;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeHandlerGroupDistinctness;
import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeHandlerList;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.content.ContentModifier;
import com.gregtechceu.gtceu.api.recipe.modifier.ParallelLogic;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.mui.GTGuiTextures;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.modifier.ModifierFunction;
import com.gregtechceu.gtceu.api.recipe.modifier.RecipeModifier;
import com.gregtechceu.gtceu.common.data.GTRecipeModifiers;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.sensor.client.MotorLoop;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;
import brachy.modularui.value.sync.PanelSyncManager;

import org.jetbrains.annotations.Nullable;

/** Sheet or powder in; the die in its slot is an unconsumed input of every recipe. No calibration, every part equally rough. */
public class StampingPressMachine extends GunworksMachine {

    public static final String[][] SLICES = {
            { " FNNSNN  ", " M       ", "         ", "         ", "         ", "         " },
            { "  NNNNNBB", "   TTT   ", "         ", "         ", "   TTT   ", "   TTT   " },
            { "  NNNNNBB", "   TTT   ", "         ", "         ", "   TTT   ", "   TTT   " },
            { "  NNNNN  ", "   TTT   ", "   TTT   ", "   TTT   ", "   TTT   ", "   TTT   " },
            { "  NNNNN  ", "   TTT   ", "   TTT   ", "   TTT   ", "   TTT   ", "   TTT   " },
    };
    public static final int COLUMN = 4;
    public static final int MONITOR_SIDE = -3, MONITOR_UP = 1, MONITOR_BACK = 0;
    public static final float QUALITY = 0.55F;
    private static final float WORST = 0.2F, PROBLEM = 0.05F;
    /** Ticks a stroke. */
    public static final int STROKE = 28;
    /** Of a stroke: die shut. */
    public static final float HIT = 0.5F;
    public static final int CRATE = 15;
    /** Powder: ticks a pressing; the shoe works while the slide waits, then the clutch takes hold. */
    public static final int PRESSING = 84;
    public static final float CLUTCH = 0.45F, PRESSED = CLUTCH + (1 - CLUTCH) * HIT;
    public static final int HEAP = 8;
    private static final int BATCHES = 5, TOP_BATCHES = 3;
    private static final int ROWS = 7, TOP_ROWS = 5;
    private static final int DIE_UP = 2, DIE_BACK = 1;
    private static final float SPIN_UP = 0.02F;

    private static final int FEWEST = 4, MOST = 16;

    @SaveField
    private final NotifiableItemStackHandler die;
    @SyncToClient
    private ItemStack mounted = ItemStack.EMPTY;
    private float stroke, speed, turned;
    private int strokes;
    /** Client: product of each row past the feed, first place in the die on; empty = blank or nothing. */
    private final ItemStack[] rows = new ItemStack[ROWS];
    /** Client: rows in the crate, lowest first. */
    private final ItemStack[] crate = new ItemStack[CRATE];
    private int landed;
    /** Client: compacts of the last pressings, newest first. */
    private final Batch[] batches = new Batch[BATCHES];
    /** Client: compacts in the crate, lowest first. */
    private final Batch[] heap = new Batch[HEAP];
    private int pressings;
    @Nullable
    private PowderShape shape;
    private boolean seen;

    /** @param place in the crate */
    public record Batch(PowderShape shape, int colour, int place) {}

    public StampingPressMachine(BlockEntityCreationInfo info) {
        super(info);
        die = attachTrait(new NotifiableItemStackHandler(1, IO.IN, IO.NONE).setFilter(stack -> stack.getItem() instanceof StampDieItem));
        Arrays.fill(rows, ItemStack.EMPTY);
        Arrays.fill(crate, ItemStack.EMPTY);
    }

    @Override
    protected String[][] slices() {
        return SLICES;
    }

    @Override
    protected int column() {
        return COLUMN;
    }

    public float getQuality() {
        return Math.max(WORST, QUALITY - PROBLEM * problems());
    }

    public static ModifierFunction modifyRecipe(MetaMachine machine, GTRecipe recipe) {
        if (!(machine instanceof StampingPressMachine press)) {
            return RecipeModifier.nullWrongType(StampingPressMachine.class, machine);
        }
        if (press.getDie().isEmpty()) {
            return ModifierFunction.cancel(Component.translatable("wfcore.stamping.no_die"));
        }
        // a die in a bus would satisfy the recipe too
        if (!takes(recipe, press.getDie())) {
            return ModifierFunction.cancel(Component.translatable("wfcore.stamping.other_die"));
        }
        int times = PowderShape.isCompact(madeBy(recipe)) ? ParallelLogic.getParallelAmount(machine, consumed(recipe), press.getPressings(recipe)) : 1;
        if (times == 0) {
            return ModifierFunction.NULL;
        }
        ModifierFunction together = ModifierFunction.builder().modifyAllContents(ContentModifier.multiplier(times)).eutMultiplier(times).parallels(times).build();
        GTRecipe all = together.apply(recipe);
        return together.andThen(GTRecipeModifiers.OC_NON_PERFECT.getModifier(machine, all))
                .andThen(made -> PartQuality.stamped(made, part -> press.getQuality()));
    }

    /** GregTech counts parallels without the bypass group => misses the die. */
    private static GTRecipe consumed(GTRecipe recipe) {
        GTRecipe consumed = recipe.copy();
        consumed.inputs.computeIfPresent(ItemRecipeCapability.CAP, (cap, contents) -> contents.stream().filter(content -> content.chance() > 0).toList());
        return consumed;
    }

    private static boolean takes(GTRecipe recipe, ItemStack die) {
        for (Content content : recipe.getInputContents(ItemRecipeCapability.CAP)) {
            if (((SizedIngredient) content.content()).ingredient().test(die)) {
                return true;
            }
        }
        return false;
    }

    /** Of powder, at once: by tier, no more than the power carries. */
    public int getPressings(GTRecipe recipe) {
        long carried = getMaxVoltage() / Math.max(1, RecipeHelper.getRealEUt(recipe).getTotalEU());
        return (int) Math.clamp(carried, 1, Math.min(MOST, FEWEST << Math.max(0, getTier() - GTValues.MV)));
    }

    public ItemStack getDie() {
        return die.getStackInSlot(0);
    }

    public void setDie(ItemStack stack) {
        die.setStackInSlot(0, stack);
    }

    /** The die, both sides. */
    public ItemStack getMounted() {
        return mounted;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        // buses set to distinct see the die too
        for (RecipeHandlerList list : getCapabilitiesProxy().getOrDefault(IO.IN, List.of())) {
            if (list.getCapability(ItemRecipeCapability.CAP).contains(die)) {
                list.setGroup(RecipeHandlerGroupDistinctness.BYPASS_DISTINCT);
            }
        }
    }

    @Override
    protected void track() {
        super.track();
        if (!ItemStack.matches(mounted, getDie())) {
            mounted = getDie().copy();
            syncDataHolder.markClientSyncFieldDirty("mounted");
        }
    }

    //////////////////// client ////////////////////

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        PowderShape now = mounted.isEmpty() ? null : PowderShape.of(StampDieItem.shape(mounted));
        if (now != shape) {
            if (now == null || shape == null) {
                Arrays.fill(rows, ItemStack.EMPTY);
                Arrays.fill(crate, ItemStack.EMPTY);
                Arrays.fill(batches, null);
                Arrays.fill(heap, null);
                landed = 0;
                pressings = 0;
                stroke = 0;
            }
            shape = now;
        }
        if (!seen) {
            seen = true;
            if (shape != null) {
                for (int i = 0; i < HEAP + BATCHES; i++) {
                    press();
                }
            } else if (!getMaking().isEmpty()) {
                Arrays.fill(rows, 1, ROWS, getMaking());
                Arrays.fill(crate, getMaking());
                landed = CRATE;
            }
        }
        speed = Math.clamp(speed + (isRunning() ? SPIN_UP : -SPIN_UP), 0, 1);
        turned += speed * spin();
        if (isRunning() || stroke > 0) {
            boolean shut = isShut();
            stroke += 1F / ticks();
            if (!shut && isShut()) {
                play(WFSounds.PRESS_STAMP.get(), DIE_UP, DIE_BACK, 1);
                if (shape != null) {
                    press();
                } else {
                    rows[0] = getMaking();
                }
            }
            if (stroke >= 1) {
                strokes++;
                if (shape == null) {
                    if (!rows[ROWS - 1].isEmpty()) {
                        crate[getLanding()] = rows[ROWS - 1];
                        landed++;
                    }
                    System.arraycopy(rows, 0, rows, 1, ROWS - 1);
                    rows[0] = ItemStack.EMPTY;
                }
                stroke = isRunning() ? stroke - 1 : 0;
            }
        }
        MotorLoop.keep(this, WFSounds.PRESS_FLYWHEEL.get(), DIE_UP, DIE_BACK, 1, () -> speed);
    }

    private void press() {
        PowderShape made = PowderShape.ofCompact(getMaking());
        if (made == null) {
            return;
        }
        Batch oldest = batches[BATCHES - 1];
        if (oldest != null) {
            heap[oldest.place] = oldest;
        }
        System.arraycopy(batches, 0, batches, 1, BATCHES - 1);
        batches[0] = new Batch(made, getColour(), pressings < HEAP ? pressings : HEAP - TOP_BATCHES + (pressings - HEAP) % TOP_BATCHES);
        pressings++;
    }

    /** Of the powder in work. */
    public int getColour() {
        return 0xFF000000 | ChemicalHelper.getMaterialEntry(getMaking().getItem()).material().getMaterialRGB();
    }

    private int ticks() {
        return shape == null ? STROKE : PRESSING;
    }

    /** Flywheel, to one turn a crank turn. */
    private float spin() {
        return shape == null ? 1 : STROKE / (PRESSING * (1 - CLUTCH));
    }

    /** The slide has been down this stroke. */
    public boolean isShut() {
        return stroke >= (shape == null ? HIT : PRESSED);
    }

    /** Powder the die is cut for; null = sheet. */
    @Nullable
    public PowderShape getShape() {
        return shape;
    }

    public Batch[] getBatches() {
        return batches;
    }

    public Batch[] getHeap() {
        return heap;
    }

    /** 0 .. 1; whole strokes always finish. */
    public float getStroke(float partialTick) {
        return stroke == 0 ? 0 : Math.min(1, stroke + partialTick / ticks());
    }

    public int getStrokes() {
        return strokes;
    }

    public ItemStack[] getRows() {
        return rows;
    }

    public ItemStack[] getCrate() {
        return crate;
    }

    /** Place in the crate of the next row; a full crate takes it on top. */
    public int getLanding() {
        return landed < CRATE ? landed : CRATE - TOP_ROWS + (landed - CRATE) % TOP_ROWS;
    }

    /** Flywheel, in ticks at full speed. */
    public float getTurned(float partialTick) {
        return turned + speed * spin() * partialTick;
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        super.buildMainUI(mainWidget, guiData, syncManager, settings);
        mainWidget.child(new ItemSlot().slot(new ModularSlot(die.storage, 0).singletonSlotGroup(0)).background(GTGuiTextures.SLOT)
                .right(10).bottom(8));
    }

    @Override
    public List<IWidget> getWidgetsForDisplay(PanelSyncManager syncManager) {
        List<IWidget> widgets = new ArrayList<>(super.getWidgetsForDisplay(syncManager));
        widgets.add(line(() -> isFormed() && mounted.isEmpty(), () -> Component.translatable("wfcore.stamping.no_die").withStyle(ChatFormatting.RED)));
        widgets.add(line(() -> isFormed() && !mounted.isEmpty(), () -> Component.translatable("wfcore.stamping.die", mounted.getHoverName()).withStyle(ChatFormatting.AQUA)));
        widgets.add(line(this::isFormed, () -> Component.translatable("wfcore.stamping.quality", percent(QUALITY)).withStyle(ChatFormatting.GRAY)));
        return widgets;
    }
}
