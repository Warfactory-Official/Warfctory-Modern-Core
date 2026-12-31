package com.norwood.wfcore.gunworks;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.modifier.ModifierFunction;
import com.gregtechceu.gtceu.api.recipe.modifier.RecipeModifier;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTRecipeModifiers;
import com.gregtechceu.gtceu.common.mui.GTGuiTextures;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.sensor.client.MotorLoop;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.slot.ItemSlot;
import brachy.modularui.widgets.slot.ModularSlot;

import org.jetbrains.annotations.Nullable;

/** Cuts gun parts; quality from the grade of the machine, its calibration, its cutter and its upkeep. */
public abstract class MillMachine extends GunworksMachine {

    private static final float WORST = 0.2F, PROBLEM = 0.05F;
    /** Share of the cutter's life after which it is blunt, and what that costs by the end. */
    private static final float SHARP = 0.75F, BLUNT = 0.1F;
    private static final float SPIN_UP = 0.05F, SPENT = 0.9F, COASTS = 0.8F;
    protected static final int CUT_AT = 1;

    @SaveField
    private final NotifiableItemStackHandler cutter;
    @SaveField
    @SyncToClient
    private CompoundTag setups = new CompoundTag();
    @SaveField
    @SyncToClient
    private float quality;
    /** 0 = new, 1 = gone; -1 = no cutter. */
    @SyncToClient
    private float wear = -1;
    private final Grade grade;
    private float speed, turned;
    private float lastJob, lastWear;
    private boolean lastRunning, seen;

    /**
     * @param start  quality of the first part
     * @param bonus  on top of what the cutter reaches
     * @param setups calibrations held at once
     */
    public record Grade(float start, float bonus, int setups) {}

    protected MillMachine(BlockEntityCreationInfo info, Grade grade) {
        super(info);
        this.grade = grade;
        cutter = attachTrait(new NotifiableItemStackHandler(1, IO.NONE, IO.NONE).setFilter(stack -> stack.getItem() instanceof MillCutterItem));
    }

    //////////////////// quality ////////////////////

    /** @param wear 0 .. 1 */
    public static float quality(Grade grade, float level, float limit, int problems, float wear) {
        float dull = BLUNT * Math.max(0, wear - SHARP) / (1 - SHARP);
        return Math.max(WORST, grade.start + (Math.min(1, limit + grade.bonus) - grade.start) * level - PROBLEM * problems - dull);
    }

    private float qualityFor(ItemStack made) {
        ItemStack tool = getCutter();
        return tool.getItem() instanceof MillCutterItem item ?
                quality(grade, Calibration.level(setups, PartQuality.setup(made)), item.limit, problems(), wornShare(tool)) : 0;
    }

    private static float wornShare(ItemStack tool) {
        return tool.isEmpty() ? -1 : (float) tool.getDamageValue() / tool.getMaxDamage();
    }

    public static ModifierFunction modifyRecipe(MetaMachine machine, GTRecipe recipe) {
        if (!(machine instanceof MillMachine mill)) {
            return RecipeModifier.nullWrongType(MillMachine.class, machine);
        }
        if (mill.getCutter().isEmpty()) {
            return ModifierFunction.cancel(Component.translatable("wfcore.mill.no_cutter"));
        }
        return GTRecipeModifiers.OC_NON_PERFECT.getModifier(machine, recipe).andThen(mill::stampParts);
    }

    private GTRecipe stampParts(GTRecipe recipe) {
        return PartQuality.stamped(recipe, this::qualityFor);
    }

    //////////////////// work ////////////////////

    @Override
    public boolean beforeWorking(@Nullable GTRecipe recipe) {
        if (!super.beforeWorking(recipe)) {
            return false;
        }
        if (recipe != null) {
            quality = qualityFor(getMaking());
            syncDataHolder.markClientSyncFieldDirty("quality");
        }
        return true;
    }

    @Override
    public void afterWorking() {
        super.afterWorking();
        if (getLevel() instanceof ServerLevel level) {
            Calibration.learn(setups, PartQuality.setup(getMaking()), grade.setups);
            syncDataHolder.markClientSyncFieldDirty("setups");
            ItemStack tool = getCutter().copy();
            tool.hurtAndBreak(1, level, null, broken -> {});
            cutter.setStackInSlot(0, tool);
            setChanged();
        }
    }

    @Override
    protected void track() {
        super.track();
        float worn = wornShare(getCutter());
        if (worn != wear) {
            wear = worn;
            syncDataHolder.markClientSyncFieldDirty("wear");
        }
    }

    public ItemStack getCutter() {
        return cutter.getStackInSlot(0);
    }

    public void setCutter(ItemStack stack) {
        cutter.setStackInSlot(0, stack);
    }

    /** 0 .. 1, of the part in work. */
    public float getQuality() {
        return quality;
    }

    public float getLevelOf(ItemStack made) {
        return Calibration.level(setups, PartQuality.setup(made));
    }

    public float getWear() {
        return wear;
    }

    //////////////////// client ////////////////////

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        turned += speed;
        float before = speed;
        speed = seen ? Mth.clamp(speed + (isRunning() ? SPIN_UP : -SPIN_UP), 0, 1) : isRunning() ? 1 : 0;
        if (seen && before == 0 && speed > 0) {
            play(WFSounds.MILL_START.get(), CUT_AT, 0, 1);
        } else if (before >= COASTS && speed < COASTS) {
            play(WFSounds.MILL_STOP.get(), CUT_AT, 0, 1);
        }
        seen = true;
        MotorLoop.keep(this, WFSounds.MILL_RUN.get(), CUT_AT, 0, 1, () -> speed);
        MotorLoop.keep(this, WFSounds.MILL_CUT.get(), CUT_AT, 0, 1, () -> isRunning() && isCutting(getJob(0)) ? 1 : 0);
    }

    public abstract boolean isCutting(float job);

    /** Blank clamped, door shut. */
    protected abstract SoundEvent getStartSound();

    @Override
    @OnlyIn(Dist.CLIENT)
    protected void hear() {
        if (isRunning() && (!lastRunning || getJob(0) < lastJob)) {
            play(getStartSound(), CUT_AT, 0, 1);
        }
        if (wear < 0 && lastWear > SPENT) {
            play(WFSounds.MILL_CUTTER_BREAKS.get(), CUT_AT, 0, 1);
        }
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    protected void remember() {
        lastRunning = isRunning();
        lastJob = getJob(0);
        lastWear = wear;
    }

    /** Spindle, in ticks at full speed. */
    public float getTurned(float partialTick) {
        return turned + speed * partialTick;
    }

    //////////////////// screen ////////////////////

    /** Name of a calibration: the gun, else the item. */
    public static Component nameOf(String setup) {
        ResourceLocation id = ResourceLocation.parse(setup);
        return id.getPath().startsWith("part/") ?
                Component.literal(id.getPath().substring(id.getPath().lastIndexOf('/') + 1).replace('_', ' ').toUpperCase(Locale.ROOT)) :
                BuiltInRegistries.ITEM.get(id).getDescription();
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        super.buildMainUI(mainWidget, guiData, syncManager, settings);
        mainWidget.child(new ItemSlot().slot(new ModularSlot(cutter.storage, 0).singletonSlotGroup(0)).background(GTGuiTextures.SLOT)
                .right(10).bottom(8));
    }

    @Override
    public List<IWidget> getWidgetsForDisplay(PanelSyncManager syncManager) {
        List<IWidget> widgets = new ArrayList<>(super.getWidgetsForDisplay(syncManager));
        widgets.add(line(() -> isFormed() && wear < 0, () -> Component.translatable("wfcore.mill.no_cutter").withStyle(ChatFormatting.RED)));
        widgets.add(line(() -> isFormed() && wear >= 0,
                () -> Component.translatable("wfcore.mill.cutter", percent(1 - wear)).withStyle(wear > SHARP ? ChatFormatting.GOLD : ChatFormatting.GRAY)));
        widgets.add(line(() -> isFormed() && isRunning(),
                () -> Component.translatable("wfcore.mill.quality", percent(quality)).withStyle(ChatFormatting.GREEN)));
        widgets.add(line(this::isFormed, () -> Component.translatable("wfcore.mill.setups", Calibration.known(setups).size(), grade.setups)
                .withStyle(ChatFormatting.AQUA)));
        for (int i = 0; i < grade.setups; i++) {
            int index = i;
            widgets.add(line(() -> isFormed() && index < Calibration.known(setups).size(), () -> {
                String setup = Calibration.known(setups).get(index);
                return Component.translatable("wfcore.mill.setup", nameOf(setup), percent(Calibration.level(setups, setup))).withStyle(ChatFormatting.GRAY);
            }));
        }
        return widgets;
    }
}
