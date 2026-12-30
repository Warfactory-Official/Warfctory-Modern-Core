package com.norwood.wfcore.power.engine;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.IControllable;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.TieredEnergyMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import brachy.modularui.factory.PosGuiData;
import brachy.modularui.screen.UISettings;
import brachy.modularui.value.sync.FluidSlotSyncHandler;
import brachy.modularui.value.sync.PanelSyncManager;
import brachy.modularui.widget.ParentWidget;
import brachy.modularui.widgets.slot.FluidSlot;
import brachy.modularui.widgets.slot.ModularSlot;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

import com.norwood.wfcore.client.render.mask.RenderMaskManager;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.climate.Climate;
import com.norwood.wfcore.power.desk.MotorDesk;
import com.norwood.wfcore.power.engine.client.EngineExhaust;
import com.norwood.wfcore.sensor.client.MotorLoop;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.List;

/** A small air-cooled V in one block: one set fits all its cylinders, its own tanks feed it. Energy leaves through the front. */
public class PortableEngineMachine extends TieredEnergyMachine
        implements IMuiMachine, IControllable, EngineRunner.Supply, EnginePanel.Engine {

    private static final int TANK = 8_000;

    @SaveField
    private final NotifiableItemStackHandler cylinder;
    @SaveField
    private final NotifiableFluidTank fuelTank, lubeTank;
    private final EngineRunner runner = new EngineRunner(1);

    @SaveField
    @SyncToClient
    private boolean workingEnabled = true;
    @SaveField
    @SyncToClient
    private int timing = 16;
    @SaveField
    @SyncToClient
    private int charge = 25;
    @SaveField
    private double savedRpm, savedTemperature = 20;
    @SyncToClient
    private int[] gauges = EngineReadout.empty();
    @SyncToClient
    private int site;

    @Nullable
    private TickableSubscription tick;
    private long age;
    private double euCarry;
    private float crank, crankSpeed;
    private boolean masked;

    public PortableEngineMachine(BlockEntityCreationInfo info, int tier) {
        super(info, tier, true);
        cylinder = attachTrait(new NotifiableItemStackHandler(1, IO.NONE, IO.NONE)
                .setFilter(s -> EngineCylinderItem.limits(s) != null));
        fuelTank = attachTrait(new NotifiableFluidTank(1, TANK, IO.IN))
                .setFilter(s -> EngineContent.TUNING.fluidFuels().stream().anyMatch(row -> s.is(row.fluid())));
        lubeTank = attachTrait(new NotifiableFluidTank(1, TANK, IO.IN))
                .setFilter(s -> s.is(GTMaterials.Lubricant.getFluid()));
        runner.airCooled();
        energyContainer.setSideOutputCondition(side -> side == getFrontFacing());
    }

    public NotifiableItemStackHandler cylinderSlot() {
        return cylinder;
    }

    /** Pistons, two a row. */
    public int cylinders() {
        return getTier() == GTValues.LV ? 2 : 4;
    }

    public List<NotifiableFluidTank> tanks() {
        return List.of(fuelTank, lubeTank);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (!isRemote()) {
            runner.sim.rpm = savedRpm;
            runner.sim.temperature = savedTemperature;
            double ambient = Climate.ambient(getLevel(), getBlockPos());
            runner.site(ambient);
            site = (int) Math.round(ambient);
            syncDataHolder.markClientSyncFieldDirty("site");
            tick = subscribeServerTick(tick, this::run);
        }
    }

    @Override
    public void onUnload() {
        super.onUnload();
        if (tick != null) {
            tick.unsubscribe();
            tick = null;
        }
        if (masked) {
            masked = false;
            RenderMaskManager.requestUnmask(getBlockPos());
        }
    }

    private void run() {
        if (!(getLevel() instanceof ServerLevel level)) return;
        age++;
        int lost = runner.tick(cylinder.storage, this, workingEnabled, timing, charge / 100.0,
                EngineContent.PORTABLE_EFFICIENCY.get(), 0, age);
        if (lost != 0) EngineRunner.blowOut(level, getBlockPos().above());
        savedRpm = runner.sim.rpm;
        savedTemperature = runner.sim.temperature;
        if (runner.sim.temperature >= EngineContent.SEIZE_TEMPERATURE.get()) {
            seize(level);
            return;
        }
        euCarry += runner.sim.eu;
        long whole = Math.min((long) euCarry, GTValues.V[getTier()]);
        euCarry -= (long) euCarry;
        energyContainer.changeEnergy(Math.min(whole,
                energyContainer.getEnergyCapacity() - energyContainer.getEnergyStored()));
        if (age % 5 == 0) runner.effects(level, getBlockPos());
        if (age % 10 == 0) {
            int[] next = EngineReadout.of(runner, cylinder.storage, 0, 1, false);
            if (!Arrays.equals(next, gauges)) {
                gauges = next;
                syncDataHolder.markClientSyncFieldDirty("gauges");
            }
        }
    }

    private void seize(ServerLevel level) {
        BlockPos pos = getBlockPos();
        level.removeBlock(pos, false);
        level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                (float) EngineContent.SEIZE_BLAST.get(), true, Level.ExplosionInteraction.NONE);
        level.playSound(null, pos, WFSounds.ENGINE_SEIZE.get(), SoundSource.BLOCKS, 2, 1);
    }

    @Nullable
    private NotifiableFluidTank tankFor(Fluid fluid) {
        for (NotifiableFluidTank tank : tanks()) {
            if (tank.getStorages()[0].getFluid().is(fluid)) return tank;
        }
        return null;
    }

    @Override
    public int available(Fluid fluid) {
        NotifiableFluidTank tank = tankFor(fluid);
        return tank == null ? 0 : tank.getStorages()[0].getFluidAmount();
    }

    @Override
    public int drain(Fluid fluid, int amount) {
        NotifiableFluidTank tank = tankFor(fluid);
        if (tank == null) return 0;
        FluidStack taken = tank.getStorages()[0].drain(amount, FluidAction.EXECUTE);
        tank.onContentsChanged();
        return taken.getAmount();
    }

    @Override
    public boolean isWorkingEnabled() {
        return workingEnabled;
    }

    @Override
    public void setWorkingEnabled(boolean enabled) {
        workingEnabled = enabled;
        syncDataHolder.markClientSyncFieldDirty("workingEnabled");
    }

    @Override
    public EngineReadout readout() {
        return new EngineReadout(gauges);
    }

    @Override
    public int site() {
        return site;
    }

    @Override
    public int timing() {
        return timing;
    }

    @Override
    public int charge() {
        return charge;
    }

    @Override
    public void setTiming(int degrees) {
        timing = Mth.clamp(degrees, 0, 45);
        syncDataHolder.markClientSyncFieldDirty("timing");
    }

    @Override
    public void setCharge(int hundredths) {
        charge = Mth.clamp(hundredths, 5, 400);
        syncDataHolder.markClientSyncFieldDirty("charge");
    }

    @Override
    public boolean simple() {
        return true;
    }

    @Override
    public void repair() {}

    @Override
    public void unload() {}

    @Override
    @OnlyIn(Dist.CLIENT)
    public void clientTick() {
        super.clientTick();
        if (!masked) {
            masked = true;
            RenderMaskManager.requestMask(getBlockPos(), () -> List.of(getBlockPos()));
        }
        MotorLoop.keep(this, WFSounds.ENGINE_SMALL_RUN.get(), 0, 0, 1, () -> readout().rpm() <= 0 ? 0 : Math.min(1, 0.35 + readout().rpm() / 900.0));
        EngineExhaust.keep(this, readout(), Vec3.atBottomCenterOf(getBlockPos()).add(-0.3 * getFrontFacing().getStepX(), 1, -0.3 * getFrontFacing().getStepZ()), new Vec3(0, 1, 0), 0.05F, 0.35F);
        crankSpeed = readout().rpm() * 0.09F;
        crank += crankSpeed;
        if (crank >= 720) crank -= 720;
    }

    public float crank(float partialTick) {
        return crank + crankSpeed * partialTick;
    }

    @Override
    public void buildMainUI(ParentWidget<?> mainWidget, PosGuiData guiData, PanelSyncManager sync,
                            UISettings settings) {
        MotorDesk desk = EnginePanel.desk(this, getDefinition().asStack().getHoverName(), sync)
                .slot(new ModularSlot(cylinder.storage, 0).singletonSlotGroup(0), MotorDesk.label("slot.cylinder"), 23, 18)
                .caption(MotorDesk.label("cylinder_short"), 16, 7, 32);
        String[] names = { "fuel", "oil" };
        for (int i = 0; i < names.length; i++) {
            FluidSlot slot = new FluidSlot().syncHandler(new FluidSlotSyncHandler(tanks().get(i).getStorages()[0]).canFillSlot(true).canDrainSlot(true));
            desk.child(new ParentWidget<>().size(18, 18).child(slot.size(18, 18)), 38, 50 + 24 * i).caption(MotorDesk.label("tank." + names[i]), 4, 55 + 24 * i, 32);
        }
        mainWidget.child(desk.build().margin(4, 2));
    }
}
