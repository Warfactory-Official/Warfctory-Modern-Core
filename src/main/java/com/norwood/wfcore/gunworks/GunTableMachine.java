package com.norwood.wfcore.gunworks;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.modifier.ModifierFunction;
import com.gregtechceu.gtceu.api.recipe.modifier.RecipeModifier;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTRecipeModifiers;
import com.norwood.wfcore.common.sound.WFSounds;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.value.sync.PanelSyncManager;

import org.jetbrains.annotations.Nullable;

/** Parts in, guns out; a gun is as good as the parts it was built from. */
public class GunTableMachine extends GunworksMachine {

    public static final String[][] SLICES = {
            { "NNNSNNN", "M      ", "       " },
            { "NNNNNNN", "       ", "       " },
            { "NNNNNNN", " WWWWWW", " WWWWWW" },
    };
    public static final int COLUMN = 3;
    public static final int MONITOR_SIDE = -3, MONITOR_UP = 1, MONITOR_BACK = 0;
    public static final int STATIONS = 3, RACK = 10;
    /** Of a step: arms reach out, guns together, arms back. */
    public static final float REACH = 0.03F, CLOSED = 0.75F, LETS_GO = 0.77F;

    /** Guns made, oldest first. */
    @SaveField
    @SyncToClient
    private final List<ItemStack> recent = new ArrayList<>();
    @SaveField
    @SyncToClient
    private float quality;

    private final WorkLine line = new WorkLine(STATIONS);
    /** Client: {@link #recent}, a gun later than it leaves the line. */
    @Nullable
    private List<ItemStack> wall;

    public GunTableMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    protected String[][] slices() {
        return SLICES;
    }

    @Override
    protected int column() {
        return COLUMN;
    }

    public static ModifierFunction modifyRecipe(MetaMachine machine, GTRecipe recipe) {
        return machine instanceof GunTableMachine table ? GTRecipeModifiers.OC_NON_PERFECT.getModifier(machine, recipe)
                .andThen(made -> PartQuality.built(made, table.partsFor(made))) : RecipeModifier.nullWrongType(GunTableMachine.class, machine);
    }

    /** The gun parts the recipe takes, in the order the buses give them. */
    private List<ItemStack> partsFor(GTRecipe recipe) {
        List<ItemStack> held = new ArrayList<>();
        for (MultiblockPartMachine part : getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                if (handlers.isValid(IO.IN)) {
                    handlers.getCapability(ItemRecipeCapability.CAP).stream().filter(NotifiableItemStackHandler.class::isInstance).forEach(bus -> {
                        IItemHandlerModifiable storage = ((NotifiableItemStackHandler) bus).storage;
                        for (int slot = 0; slot < storage.getSlots(); slot++) {
                            if (PartQuality.isPart(storage.getStackInSlot(slot))) {
                                held.add(storage.getStackInSlot(slot));
                            }
                        }
                    });
                }
            }
        }
        List<ItemStack> parts = new ArrayList<>();
        for (Content content : recipe.getInputContents(ItemRecipeCapability.CAP)) {
            SizedIngredient wanted = (SizedIngredient) content.content();
            held.stream().filter(wanted.ingredient()).findFirst().ifPresent(part -> parts.add(part.copyWithCount(1)));
        }
        return parts;
    }

    @Override
    public boolean beforeWorking(@Nullable GTRecipe recipe) {
        if (!super.beforeWorking(recipe)) {
            return false;
        }
        if (recipe != null) {
            quality = PartQuality.ofBuilt(getMaking());
            syncDataHolder.markClientSyncFieldDirty("quality");
        }
        return true;
    }

    @Override
    public void afterWorking() {
        super.afterWorking();
        recent.add(getMaking().copy());
        if (recent.size() > RACK) {
            recent.removeFirst();
        }
        syncDataHolder.markClientSyncFieldDirty("recent");
        setChanged();
    }

    /** Mean of the parts, 0 .. 1. */
    public float getQuality() {
        return quality;
    }

    //////////////////// client ////////////////////

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (wall == null) {
            wall = new ArrayList<>(recent);
        }
        ItemStack done = line.tick(this);
        for (int station = 0; station < STATIONS; station++) {
            if (line.passed(station, REACH) || line.passed(station, LETS_GO)) {
                play(WFSounds.GUN_TABLE_ARM.get(), 1, 0, 1);
                break;
            }
            if (line.passed(station, CLOSED)) {
                play(WFSounds.GUN_TABLE_FIT.get(), 1, 0, 1);
                break;
            }
        }
        if (!done.isEmpty()) {
            wall.add(done);
            if (wall.size() > RACK) {
                wall.removeFirst();
            }
        }
    }

    public WorkLine getLine() {
        return line;
    }

    public List<ItemStack> getWall() {
        return wall == null ? List.of() : wall;
    }

    @Override
    public List<IWidget> getWidgetsForDisplay(PanelSyncManager syncManager) {
        List<IWidget> widgets = new ArrayList<>(super.getWidgetsForDisplay(syncManager));
        widgets.add(line(() -> isFormed() && isRunning(), () -> Component.translatable("wfcore.gun_table.quality", percent(quality)).withStyle(ChatFormatting.GREEN)));
        return widgets;
    }
}
