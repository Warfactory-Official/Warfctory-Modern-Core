package com.norwood.wfcore.glyphid;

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

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.power.heat.DeskControl;
import com.norwood.wfcore.power.heat.DeskOwner;
import com.norwood.wfcore.power.heat.Needles;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.wf.wflib.colony.api.Colonies;
import com.wf.wflib.colony.api.Colony;
import com.wf.wflib.colony.api.ColonyContent;
import com.wf.wflib.colony.api.GlyphidCastes;
import com.wf.wflib.colony.api.GlyphidEggs;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Holds a glyphid queen. What she eats decides the caste she lays; too much strain and she breaks out and founds a nest. */
public class FarmMachine extends ReactorMachine implements DeskOwner {

    /** Indices of {@link #readout}. Percents but STATE, SEDATED (0 or 1) and LAID (eggs so far, wraps). */
    public static final int STATE = 0, STRAIN = 1, FOOD = 2, GROWTH = 3, EGG = 4, GAS = 5, SEDATED = 6, HUNGER = 7, LAID = 8;
    /** Values of STATE. */
    public static final int LAYING = 0, NO_QUEEN = 1, RESTING = 2, GROWING = 3, UNFED = 4, NO_POWER = 5, FULL = 6, WEAK = 7;
    /** Indices of {@link #needles}. */
    public static final int STRAIN_DIAL = 0, FOOD_DIAL = 1, GAS_GLASS = 2, SWITCH = 3, SIZE = 4;
    public static final int PACES = 4;
    private static final int PERIOD = 20, WHOLE = 1_000_000, NONE = -1, LAID_WRAP = 1 << 20, ALARM_TICKS = 80, VOICE_TICKS = 100;
    private static final double WARNING = 0.8;
    private static final ResourceLocation QUEEN = Broods.caste("brenda"), GUARD = Broods.caste("brawler");

    @SaveField
    final NotifiableItemStackHandler cradle;
    /** Of the queen, in millionths; {@link #NONE} without one. */
    @SaveField
    private int growth = NONE;
    @SaveField
    private int egg, strain, hunger, laid;
    @SaveField
    private double food;
    /** Caste of the last thing she ate. */
    @SaveField
    @SyncToClient
    private String meal = "";
    @SaveField
    @SyncToClient
    private int pace = 1;
    @SyncToClient
    private int[] readout = { NO_QUEEN, 0, 0, 0, 0, 0, 0, 0, 0 };
    /** The harness, in this step. */
    private boolean unpaid;
    /** EU/t of laying until the next step, and ticks of it paid. */
    private long draw;
    private int paid;

    /** Client side. */
    public final Needles needles = new Needles();
    private int seen = NONE, belt = 0;

    public FarmMachine(BlockEntityCreationInfo info) {
        super(info, FarmShape.SLICES, "");
        cradle = attachTrait(new NotifiableItemStackHandler(1, IO.NONE, IO.NONE).setFilter(GlyphidEggs::royal));
    }

    public int readout(int index) {
        return readout[index];
    }

    public boolean hasQueen() {
        return readout[STATE] != NO_QUEEN;
    }

    public int pace() {
        return pace;
    }

    void setPace(int next) {
        pace = Mth.clamp(next, 1, PACES);
        syncDataHolder.markClientSyncFieldDirty("pace");
        setChanged();
    }

    /** Caste of the egg she makes, null before her first meal. */
    @Nullable
    public ResourceLocation caste() {
        return meal.isEmpty() ? null : ResourceLocation.parse(meal);
    }

    /** Ground cell under the queen. */
    public BlockPos foot() {
        return cell(FarmShape.MIDDLE, 0, FarmShape.QUEEN);
    }

    /** Client side: way of the last egg along the belt, 1 = gone. */
    public float belt(float partialTick) {
        return Math.min(1, (belt + partialTick) / GlyphidContent.BELT_TICKS);
    }

    @Override
    public DeskControl control() {
        return DeskControl.LEVER;
    }

    /** For tests. */
    void grow(double strainNow) {
        growth = WHOLE;
        strain = (int) (strainNow * WHOLE);
    }

    void ripen() {
        egg = WHOLE;
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        if (growth >= 0) {
            long harness = GlyphidContent.HARNESS.asInt();
            if (!hatches.consume(harness)) unpaid = true;
            if (draw == 0 || hatches.consume(draw, harness * PERIOD)) paid++;
        }
        if (strain >= WARNING * WHOLE && growth >= 0) {
            alarm(level, getBlockPos());
            voices.play(level, foot().above(2), ColonyContent.GLYPHID_HURT.get(), VOICE_TICKS, 2);
        }
        if (getOffsetTimer() % PERIOD != 0) return;
        int[] next = new int[readout.length];
        draw = 0;
        next[STATE] = growth < 0 && !settle(level) ? NO_QUEEN : keep(level, next);
        unpaid = false;
        paid = 0;
        next[STRAIN] = percent(strain);
        next[HUNGER] = percent(hunger);
        next[GROWTH] = growth < 0 ? 0 : percent(growth);
        next[EGG] = percent(egg);
        next[FOOD] = (int) Math.min(100, Math.round(100 * food / GlyphidContent.FOOD_PER_EGG.get()));
        next[GAS] = (int) Math.round(100 * hatches.filled(GTMaterials.NitrousOxide.getFluid()));
        next[LAID] = laid;
        setChanged();
        if (!Arrays.equals(next, readout)) {
            readout = next;
            syncDataHolder.markClientSyncFieldDirty("readout");
        }
        if (strain >= WHOLE) lose(level);
    }

    private static int percent(int millionths) {
        return Math.round(millionths / 10_000F);
    }

    /** Puts a royal egg into the empty harness. */
    private boolean settle(ServerLevel level) {
        if (!isWorkingEnabled()) return false;
        ItemStack royal = cradle.storage.extractItem(0, 1, false);
        if (royal.isEmpty()) royal = hatches.take(GlyphidEggs::royal);
        if (royal.isEmpty()) return false;
        growth = egg = strain = hunger = 0;
        voices.play(level, foot().above(2), ColonyContent.GLYPHID_SPLAT.get(), VOICE_TICKS, 1);
        return true;
    }

    private int keep(ServerLevel level, int[] next) {
        boolean grown = growth >= WHOLE, works = isWorkingEnabled();
        int hurry = works && grown ? pace : 1;
        Broods.Brood brood = works && grown && !meal.isEmpty() ? Broods.brood(ResourceLocation.parse(meal)) : null;
        draw = brood == null ? 0 : brood.euPerTick() * hurry;
        double seconds = PERIOD / 20.0;
        eat();
        food = Math.max(0, food - GlyphidContent.UPKEEP.get() * seconds / 60);
        double starving = seconds / (60 * GlyphidContent.STARVE_MINUTES.get());
        hunger = (int) (WHOLE * Mth.clamp(hunger / (double) WHOLE + (food > 0 ? -10 : 1) * starving, 0, 1));
        var gas = GTMaterials.NitrousOxide.getFluid();
        int breath = (int) Math.round(PERIOD * GlyphidContent.GAS.get());
        boolean sedated = !unpaid && hatches.available(gas) >= breath;
        if (sedated) hatches.drain(gas, breath);
        next[SEDATED] = sedated ? 1 : 0;
        double now = strain / (double) WHOLE;
        now = unpaid ? now + seconds / GlyphidContent.UNPOWERED_SECONDS.get() :
                HiveSim.towards(now, HiveSim.temper(hurry, hunger / (double) WHOLE, hatches.problems(), sedated ? GlyphidContent.SEDATION.get() : 0), seconds / (60 * GlyphidContent.TEMPER_MINUTES.get()));
        strain = (int) (WHOLE * Math.min(1, now));
        if (unpaid) return NO_POWER;
        if (!works) return RESTING;
        if (food <= 0) return UNFED;
        if (!grown) {
            growth = (int) Math.min(WHOLE, growth + WHOLE * seconds / (60 * GlyphidContent.GROW_MINUTES.get()));
            return GROWING;
        }
        if (egg < WHOLE) egg = (int) Math.min(WHOLE, egg + WHOLE * hurry * seconds * Math.min(1, paid / (double) PERIOD) / GlyphidContent.LAY_SECONDS.get());
        if (egg < WHOLE) return paid < PERIOD ? WEAK : LAYING;
        if (food < GlyphidContent.FOOD_PER_EGG.get()) return UNFED;
        ItemStack made = GlyphidEggs.warm(ResourceLocation.parse(meal), false, level.getGameTime());
        if (!hatches.fits(made)) return FULL;
        hatches.give(made);
        food -= GlyphidContent.FOOD_PER_EGG.get();
        egg = 0;
        laid = (laid + 1) % LAID_WRAP;
        voices.play(level, foot().above(2), ColonyContent.GLYPHID_SPLAT.get(), VOICE_TICKS, 1);
        return LAYING;
    }

    /** Fills up for one egg: more of the same if there is any, else whatever comes. */
    private void eat() {
        while (food < GlyphidContent.FOOD_PER_EGG.get()) {
            ItemStack bite = hatches.take(stack -> {
                Broods.Feed feed = Broods.feed(stack);
                return feed != null && feed.caste().toString().equals(meal);
            });
            if (bite.isEmpty()) bite = hatches.take(stack -> Broods.feed(stack) != null);
            if (bite.isEmpty()) return;
            Broods.Feed feed = Broods.feed(bite);
            food += feed.food();
            if (feed.caste().toString().equals(meal)) continue;
            meal = feed.caste().toString();
            syncDataHolder.markClientSyncFieldDirty("meal");
        }
    }

    @Override
    protected boolean isReacting() {
        return growth >= 0 && readout[STATE] != NO_POWER && isWorkingEnabled();
    }

    @Override
    protected boolean inDanger() {
        return growth >= 0 && strain >= WARNING * WHOLE;
    }

    @Override
    protected void melt(ServerLevel level) {
        BlockPos ground = foot().above();
        WFCore.LOGGER.info("Glyphid queen breaks out at {} in {}", ground, level.dimension().location());
        growth = NONE;
        Colony colony = Colonies.found(level, ground, null, GlyphidContent.BREACH_TIER.asInt());
        List<ResourceLocation> out = new ArrayList<>();
        out.add(QUEEN);
        for (int i = 0; i < GlyphidContent.BREACH_GUARDS.asInt(); i++) out.add(GUARD);
        out.removeIf(caste -> GlyphidCastes.get(caste) == null);
        Colonies.spawn(level, colony, ground, out, true);
        level.playSound(null, ground, ColonyContent.GLYPHID_DEATH.get(), net.minecraft.sounds.SoundSource.HOSTILE, 4, 0.5F);
    }

    /** A grown queen does not stay with a machine that is gone. */
    @Override
    public void onMachineDestroyed() {
        if (growth >= WHOLE && getLevel() instanceof ServerLevel level) lose(level);
        super.onMachineDestroyed();
        Block.popResource(getLevel(), getBlockPos(), cradle.storage.getStackInSlot(0));
    }

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (seen != readout[LAID]) {
            belt = seen == NONE ? GlyphidContent.BELT_TICKS : 0;
            seen = readout[LAID];
        } else if (belt < GlyphidContent.BELT_TICKS) {
            belt++;
        }
        needles.move(readout[STRAIN] / 100F, readout[FOOD] / 100F, readout[GAS] / 100F, isWorkingEnabled() ? 1 : 0, readout[GROWTH] / 100F);
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {}

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        mainWidget.child(FarmDesk.build(this, syncManager)
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(6, 6).setEnabledIf(box -> !isFormed())));
    }
}
