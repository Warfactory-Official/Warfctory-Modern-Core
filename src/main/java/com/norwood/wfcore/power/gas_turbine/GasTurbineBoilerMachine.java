package com.norwood.wfcore.power.gas_turbine;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;

import brachy.modularui.api.widget.IWidget;
import brachy.modularui.value.sync.PanelSyncManager;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import com.norwood.wfcore.common.mui.WFMuiWidgets;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.HeatSource;
import com.norwood.wfcore.power.client.ChimneySmoke;
import com.norwood.wfcore.power.heat.Needles;
import com.norwood.wfcore.reactor.ReactorMachine;
import com.norwood.wfcore.reactor.SteamGrade;
import com.norwood.wfcore.sensor.client.MotorLoop;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.BooleanSupplier;

/** Boils high pressure steam with the heat of the {@link HeatSource} below its controller. */
public class GasTurbineBoilerMachine extends ReactorMachine {

    /** 'S' controller, 'C' casing or hatch, 'H' casing under the model. */
    public static final String[][] SLICES = {
            { "CSC", "HHH", "HHH", " H ", "   ", "   " },
            { "CCC", "HHH", "HHH", " H ", "   ", "   " },
            { "CCC", "HHH", "HHH", " H ", "   ", "   " },
            { "CCC", "HHH", "HHH", " H ", " H ", " H " },
    };
    private static final String HIDDEN = "H";

    private static final int REACH = 6;
    private static final int SYNC_TICKS = 10;

    @Nullable
    private BlockEntity source;
    @SyncToClient
    private int output;
    @SyncToClient
    private boolean heated;
    @SyncToClient
    private boolean dry;

    /** Client side: glow of the tubes. */
    public final Needles needles = new Needles();

    private boolean reacting;
    private int sentOutput;
    private boolean sentHeated, sentDry;

    public GasTurbineBoilerMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, HIDDEN);
    }

    /** EU boiled last tick. */
    public int getOutput() {
        return output;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        source = null;
        if (!isRemote()) findSource();
    }

    private void findSource() {
        for (int down = 1; down <= REACH; down++) {
            BlockEntity found = getLevel().getBlockEntity(getBlockPos().below(down));
            if (found instanceof HeatSource) {
                source = found;
                return;
            }
        }
    }

    @Override
    protected boolean isReacting() {
        return reacting;
    }

    @Override
    protected void tickReactor(ServerLevel level) {
        boolean sync = getOffsetTimer() % SYNC_TICKS == 0;
        if (source != null && source.isRemoved()) source = null;
        if (source == null && sync) findSource();

        double boiled = 0;
        heated = false;
        dry = false;
        reacting = false;
        if (source instanceof HeatSource below && isWorkingEnabled()) {
            double wanted = below.heat() * coolingFactor();
            if (wanted > 0) {
                heated = true;
                boiled = boil(SteamGrade.HIGH_PRESSURE, wanted);
                below.drawHeat(boiled);
                reacting = boiled > 0;
                dry = boiled <= 0;
            }
        }
        output = (int) Math.round(boiled);
        if (sync) sendReadout();
    }

    private void sendReadout() {
        if (output != sentOutput) {
            sentOutput = output;
            syncDataHolder.markClientSyncFieldDirty("output");
        }
        if (heated != sentHeated) {
            sentHeated = heated;
            syncDataHolder.markClientSyncFieldDirty("heated");
        }
        if (dry != sentDry) {
            sentDry = dry;
            syncDataHolder.markClientSyncFieldDirty("dry");
        }
    }

    @Override
    protected boolean inDanger() {
        return false;
    }

    @Override
    protected void melt(ServerLevel level) {}

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        needles.move(output > 0 ? 1 : heated ? 0.6F : 0);
        MotorLoop.keep(this, WFSounds.BOILER_RUN.get(), 1, 2, 1, () -> output > 0 ? 1 : 0);
        if (!isFormed() || output <= 0) return;
        ChimneySmoke.keep(this, 0, cell(1, 5, 3).getBottomCenter().add(0, 1, 0), 0.25, 0.5F, ChimneySmoke.FUMES);
    }

    @Override
    protected void addLines(List<IWidget> lines, PanelSyncManager sync, BooleanSupplier formed) {
        lines.add(WFMuiWidgets.formedLine(formed, () -> {
            if (dry) return text("dry").withStyle(ChatFormatting.RED);
            if (!heated) return text("cold").withStyle(ChatFormatting.GRAY);
            return text("boiling").withStyle(ChatFormatting.GREEN);
        }));
        lines.add(WFMuiWidgets.formedLine(formed, () -> text("steam", output,
                Math.round(output / SteamGrade.HIGH_PRESSURE.euPerMb))));
    }

    private static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("wfcore.power.gas_turbine.boiler_" + key, args);
    }
}
