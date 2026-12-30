package com.norwood.wfcore.reactor.pwr;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.property.GTMachineModelProperties;
import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.reactor.ReactorHatches;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.SteamGrade;
import com.norwood.wfcore.reactor.pwr.client.ExchangerPainter;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.*;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/**
 * Coolant Heat Exchanger: hot coolant and water in, cold coolant out of the floor hatches, steam out of the roof
 * hatches.
 */
public class CoolantExchanger extends MultiblockControllerMachine implements IMuiMachine {

    public enum Status {
        NO_COOLANT,
        NO_WATER,
        STEAM_FULL,
        COOLANT_FULL,
        RUNNING
    }

    /** Indices of {@link #readout}; flows in mB/t, {@code STEAM_EU} in EU/t, {@code COOLANT}: fluid id of the cold one. */
    public static final int STATUS = 0, COOLANT = 1, HOT = 2, WATER = 3, STEAM = 4, STEAM_EU = 5, EFFICIENCY = 6;
    private static final int PERIOD = 10, READOUTS = 7;

    public static MachineEntry<MultiblockMachineDefinition> EXCHANGER;

    private final ReactorHatches all = new ReactorHatches(), floor = new ReactorHatches(), roof = new ReactorHatches();
    @SaveField
    private double steamCarry;
    /** Water drawn ahead of its steam, mB. */
    @SaveField
    private double waterCredit;
    @SyncToClient
    private int[] readout = new int[READOUTS];
    @Nullable
    private TickableSubscription tick;

    private Status status = Status.NO_COOLANT;
    private Fluid coolant = Fluids.EMPTY;
    private long hotMoved, waterMoved, steamMade;
    /** Hatches pass fluid on every few ticks only. */
    private boolean ran;

    public CoolantExchanger(BlockEntityCreationInfo info) {
        super(info);
    }

    static void init() {
        EXCHANGER = WF_MACHINES.multiblock("coolant_heat_exchanger", CoolantExchanger::new)
                .langValue("Coolant Heat Exchanger")
                .hasBER(false)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .appearanceBlock(() -> PwrContent.CASING.get())
                .tooltips(Component.translatable("wfcore.reactor.pwr.exchanger.tooltip0"),
                        Component.translatable("wfcore.reactor.pwr.exchanger.tooltip1"))
                .pattern(definition -> pattern())
                .workableCasingModel(WFCore.id("block/reactor/pwr_casing"), WFCore.id("block/reactor/pwr_exchanger"))
                .register();
    }

    private static IBlockPattern pattern() {
        return MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP, RelativeDirection.RIGHT)
                .slice("CCC", "WSW", "CCC")
                .slice("CCC", "WXW", "CCC")
                .slice("CCC", "WWW", "CCC")
                .where('S', controller(blocks(EXCHANGER.getBlock())))
                .where('C', blocks(PwrContent.CASING.get())
                        .or(abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(2, 2).setMaxGlobalLimited(4, 2))
                        .or(abilities(PartAbility.EXPORT_FLUIDS).setMinGlobalLimited(2, 2).setMaxGlobalLimited(8, 2)))
                .where('W', blocks(PwrContent.CASING.get(), GTBlocks.CASING_LAMINATED_GLASS.get()))
                .where('X', blocks(PwrContent.HEAT_EXCHANGER.get()))
                .build();
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        List<MultiblockPartMachine> parts = getParts();
        int level = getBlockPos().getY();
        all.collect(parts);
        floor.collect(parts.stream().filter(part -> part.getBlockPos().getY() < level).toList());
        roof.collect(parts.stream().filter(part -> part.getBlockPos().getY() > level).toList());
        if (!isRemote()) tick = subscribeServerTick(tick, this::exchange);
    }

    @Override
    public void invalidateStructure(String substructureName) {
        super.invalidateStructure(substructureName);
        all.clear();
        floor.clear();
        roof.clear();
        if (tick != null) {
            tick.unsubscribe();
            tick = null;
            show(RecipeLogic.Status.IDLE);
        }
    }

    private void exchange() {
        if (!isFormed()) return;
        status = Status.NO_COOLANT;
        for (ReactorTuning.FluidFuel found : PwrCoolant.TUNING.fluidFuels()) {
            Fluid hot = PwrCoolant.hot(found.row());
            int held = all.available(hot);
            if (held == 0) continue;
            coolant = found.fluid();
            status = move(found.row(), hot, held);
            break;
        }
        ran |= status == Status.RUNNING;
        if (getOffsetTimer() % PERIOD == 0) sendReadout();
    }

    private Status move(ReactorTuning.Fuel row, Fluid hot, int held) {
        double each = row.get(PwrCoolant.HEAT_PER_MB), kept = each * PwrCoolant.EFFICIENCY.get();
        int wanted = (int) Math.min(held, Math.ceil(PwrCoolant.EXCHANGER_MOST.get() / each));
        int moved = floor.space(coolant, wanted);
        if (moved == 0) return Status.COOLANT_FULL;

        Fluid distilled = GTMaterials.DistilledWater.getFluid();
        Fluid water = all.available(distilled) > 0 ? distilled : Fluids.WATER;
        moved = (int) Math.min(moved, (all.available(water) + waterCredit) * SteamGrade.EU_PER_WATER_MB / kept);
        if (moved == 0) return Status.NO_WATER;

        SteamGrade grade = SteamGrade.SUPERHEATED;
        int room = roof.space(grade.fluid(), (int) Math.ceil(moved * kept / grade.euPerMb));
        moved = (int) Math.min(moved, room * grade.euPerMb / kept);
        if (moved == 0) return Status.STEAM_FULL;

        all.drain(hot, moved);
        floor.fill(coolant, moved);
        double steam = moved * kept / grade.euPerMb + steamCarry;
        steamCarry = steam - (int) steam;
        double needed = moved * kept / SteamGrade.EU_PER_WATER_MB - waterCredit;
        int drawn = needed > 0 ? all.drain(water, (int) Math.ceil(needed)) : 0;
        waterCredit = Math.max(0, drawn - needed);
        hotMoved += moved;
        waterMoved += drawn;
        steamMade += roof.fill(grade.fluid(), (int) steam);
        return Status.RUNNING;
    }

    private void sendReadout() {
        if (ran) status = Status.RUNNING;
        ran = false;
        int[] next = { status.ordinal(), coolant == Fluids.EMPTY ? 0 : BuiltInRegistries.FLUID.getId(coolant), (int) (hotMoved / PERIOD),
                (int) (waterMoved / PERIOD), (int) (steamMade / PERIOD), (int) (steamMade * SteamGrade.SUPERHEATED.euPerMb / PERIOD),
                (int) Math.round(1000 * PwrCoolant.EFFICIENCY.get()) };
        hotMoved = waterMoved = steamMade = 0;
        show(status == Status.RUNNING ? RecipeLogic.Status.WORKING : RecipeLogic.Status.IDLE);
        if (Arrays.equals(next, readout)) return;
        readout = next;
        syncDataHolder.markClientSyncFieldDirty("readout");
    }

    private void show(RecipeLogic.Status shown) {
        if (getRenderState().getValue(GTMachineModelProperties.RECIPE_LOGIC_STATUS) != shown) {
            setRenderState(getRenderState().setValue(GTMachineModelProperties.RECIPE_LOGIC_STATUS, shown));
        }
    }

    public int readout(int index) {
        return readout[index];
    }

    public Status status() {
        return Status.values()[readout[STATUS]];
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager syncManager,
                            UISettings settings) {
        mainWidget.child(new ParentWidget<>().size(ExchangerPainter.WIDTH, ExchangerPainter.HEIGHT).margin(4, 2)
                .background((ctx, x, y, w, h, theme) -> ExchangerPainter.paint(ctx.getGraphics(), x, y, this))
                .child(WFMuiWidgets.displayBox(getWidgetsForDisplay(syncManager)).pos(2, 4).setEnabledIf(box -> !isFormed())));
    }
}
