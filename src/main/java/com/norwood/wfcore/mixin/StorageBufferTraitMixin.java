package com.norwood.wfcore.mixin;

import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.energy.IEnergyStorage;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IElectricItem;
import com.gregtechceu.gtceu.api.capability.compat.FeCompat;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine;
import com.gregtechceu.gtceu.config.ConfigHolder;
import com.gregtechceu.gtceu.utils.GTUtil;

import com.norwood.wfcore.power.storage.BatteryPool;
import com.norwood.wfcore.power.storage.BufferAccess;
import com.norwood.wfcore.power.storage.Cells;
import com.norwood.wfcore.power.storage.PooledBatteryInventory;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Overwrite;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

import java.util.ArrayList;
import java.util.List;

/**
 * GT's buffer logic with the batteries held as one pool. Overwrites, not cancelling injects: wflib's EMP lock injects
 * into {@code acceptEnergyFromNetwork} and must keep running.
 */
@Mixin(targets = "com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine$EnergyBatteryTrait", remap = false)
public abstract class StorageBufferTraitMixin extends NotifiableEnergyContainer {

    @Shadow
    @Final
    private int tier;
    @Shadow
    @Final
    private long inputAmpsPerItem;

    private StorageBufferTraitMixin() {
        super(0, 0, 0, 0, 0);
    }

    @Unique
    private BatteryBufferMachine wfcore$buffer() {
        return (BatteryBufferMachine) getMachine();
    }

    @Unique
    private PooledBatteryInventory wfcore$slots() {
        return (PooledBatteryInventory) wfcore$buffer().getBatteryInventory();
    }

    @Unique
    private boolean wfcore$server() {
        Level level = getMachine().getLevel();
        return level != null && !level.isClientSide;
    }

    /** Electric and FE items outside the pool that can give, or take, charge. */
    @Unique
    private static List<Object> wfcore$others(BatteryPool pool, boolean giving) {
        List<Object> out = new ArrayList<>();
        for (ItemStack stack : pool.others()) {
            IElectricItem electric = GTCapabilityHelper.getElectricItem(stack);
            if (electric != null) {
                if (giving ? electric.canProvideChargeExternally() && electric.getCharge() > 0
                        : electric.chargeable() && electric.getCharge() < electric.getMaxCharge() && !Cells.dead(stack)) {
                    out.add(electric);
                }
            } else if (!giving && ConfigHolder.INSTANCE.compat.energy.nativeEUToFE) {
                IEnergyStorage fe = GTCapabilityHelper.getForgeEnergyItem(stack);
                if (fe != null && fe.getEnergyStored() < fe.getMaxEnergyStored()) out.add(fe);
            }
        }
        return out;
    }

    @Unique
    private void wfcore$changed(BatteryPool pool) {
        getMachine().getLevel().blockEntityChanged(getMachine().getBlockPos());
        if (pool.worn()) wfcore$slots().flush();
        checkOutputSubscription();
    }

    /** Up to {@code energy} EU out of {@code others} and {@code pooled} pool members; returns what came out. */
    @Unique
    private long wfcore$drain(BatteryPool pool, List<Object> others, int pooled, long energy) {
        int count = others.size() + pooled;
        long removed = 0;
        for (Object other : others) {
            removed += ((IElectricItem) other).discharge(energy / count, tier, false, true, false);
        }
        if (pooled > 0) {
            removed += pool.discharge(others.isEmpty() ? energy : energy / count * pooled);
        }
        energyOutputPerSec += removed;
        return removed;
    }

    /**
     * @author wfcore
     * @reason pooled batteries
     */
    @Overwrite
    public void serverTick() {
        Direction outFacing = getMachine().getFrontFacing();
        var target = GTCapabilityHelper.getEnergyContainer(getLevel(), getBlockPos().relative(outFacing),
                outFacing.getOpposite());
        if (target == null) return;
        long voltage = getOutputVoltage();
        BatteryPool pool = wfcore$slots().pool();
        List<Object> others = wfcore$others(pool, true);
        int pooled = pool.stored() > 0 ? pool.size() : 0;
        int batteries = others.size() + pooled;
        if (batteries == 0) return;
        long internalAmps = Math.abs(Math.min(0, energyStored / voltage));
        long genAmps = Math.max(0, batteries - internalAmps);
        long outAmps = 0L;
        if (genAmps > 0) {
            outAmps = target.acceptEnergyFromNetwork(outFacing.getOpposite(), voltage, genAmps);
            if (outAmps == 0 && internalAmps == 0) return;
        }
        long energy = (outAmps + internalAmps) * voltage;
        energy -= wfcore$drain(pool, others, pooled, energy);
        setEnergyStored(energyStored + internalAmps * voltage - energy);
        wfcore$changed(pool);
    }

    /**
     * @author wfcore
     * @reason pooled batteries
     */
    @Overwrite
    public long acceptEnergyFromNetwork(Direction side, long voltage, long amperage) {
        long latestTimeStamp = getMachine().getOffsetTimer();
        if (lastTimeStamp < latestTimeStamp) {
            amps = 0;
            lastTimeStamp = latestTimeStamp;
        }
        if (amperage <= 0 || voltage <= 0) {
            ((BufferAccess) wfcore$buffer()).wfcore$state(BatteryBufferMachine.State.IDLE);
            return 0;
        }
        BatteryPool pool = wfcore$slots().pool();
        List<Object> others = wfcore$others(pool, false);
        int pooled = pool.stored() < pool.capacity() ? pool.size() : 0;
        int batteries = others.size() + pooled;
        if (batteries == 0) return 0;
        long leftAmps = Math.max(1, (long) (batteries * inputAmpsPerItem * pool.chargeFactor())) - amps;
        long usedAmps = Math.min(leftAmps, amperage);
        if (leftAmps <= 0) return 0;
        if (side == null || inputsEnergy(side)) {
            if (voltage > getInputVoltage()) {
                GTUtil.doExplosion(getLevel(), getBlockPos(), GTUtil.getExplosionPower(voltage));
                return usedAmps;
            }
            long internalAmps = Math.min(leftAmps, Math.max(0, energyStored / voltage));
            usedAmps = Math.min(usedAmps, leftAmps - internalAmps);
            amps += usedAmps;
            long energy = (usedAmps + internalAmps) * voltage;
            long distributed = energy / batteries;
            boolean changed = false;
            for (Object item : others) {
                long charged = 0;
                if (item instanceof IElectricItem electric) {
                    charged = electric.charge(Math.min(distributed, GTValues.V[electric.getTier()] * inputAmpsPerItem),
                            tier, true, false);
                } else if (item instanceof IEnergyStorage fe) {
                    charged = FeCompat.insertEu(fe, Math.min(distributed, GTValues.V[tier] * inputAmpsPerItem), false);
                }
                changed |= charged > 0;
                energy -= charged;
                energyInputPerSec += charged;
            }
            if (pooled > 0) {
                long charged = pool.charge(others.isEmpty() ? energy : distributed * pooled);
                changed |= charged > 0;
                energy -= charged;
                energyInputPerSec += charged;
            }
            setEnergyStored(energyStored - internalAmps * voltage + energy);
            if (changed) {
                ((BufferAccess) wfcore$buffer()).wfcore$state(BatteryBufferMachine.State.RUNNING);
                wfcore$changed(pool);
            }
            return usedAmps;
        }
        return 0;
    }

    /**
     * @author wfcore
     * @reason pooled batteries
     */
    @Overwrite
    public long removeEnergy(long energy) {
        if (!wfcore$server()) return 0;
        BatteryPool pool = wfcore$slots().pool();
        List<Object> others = wfcore$others(pool, true);
        int pooled = pool.stored() > 0 ? pool.size() : 0;
        if (others.size() + pooled == 0) return 0;
        long removed = wfcore$drain(pool, others, pooled, energy);
        if (removed > 0) wfcore$changed(pool);
        return removed;
    }

    /**
     * @author wfcore
     * @reason pooled batteries
     */
    @Overwrite
    public long getEnergyCapacity() {
        long capacity = 0L;
        List<ItemStack> stacks;
        if (wfcore$server()) {
            BatteryPool pool = wfcore$slots().pool();
            capacity = pool.capacity();
            stacks = pool.others();
        } else {
            stacks = wfcore$slots().raw();
        }
        for (ItemStack stack : stacks) {
            IElectricItem electric = GTCapabilityHelper.getElectricItem(stack);
            if (electric != null) {
                if (!Cells.dead(stack)) capacity += electric.getMaxCharge();
            } else if (ConfigHolder.INSTANCE.compat.energy.nativeEUToFE) {
                IEnergyStorage fe = GTCapabilityHelper.getForgeEnergyItem(stack);
                if (fe != null) capacity += FeCompat.toEu(fe.getMaxEnergyStored(), FeCompat.ratio(false));
            }
        }
        if (capacity == 0) ((BufferAccess) wfcore$buffer()).wfcore$state(BatteryBufferMachine.State.IDLE);
        return capacity;
    }

    /**
     * @author wfcore
     * @reason pooled batteries
     */
    @Overwrite
    public long getEnergyStored() {
        long stored = 0L;
        List<ItemStack> stacks;
        if (wfcore$server()) {
            BatteryPool pool = wfcore$slots().pool();
            stored = pool.stored();
            stacks = pool.others();
        } else {
            stacks = wfcore$slots().raw();
        }
        for (ItemStack stack : stacks) {
            IElectricItem electric = GTCapabilityHelper.getElectricItem(stack);
            if (electric != null) {
                stored += electric.getCharge();
            } else if (ConfigHolder.INSTANCE.compat.energy.nativeEUToFE) {
                IEnergyStorage fe = GTCapabilityHelper.getForgeEnergyItem(stack);
                if (fe != null) stored += FeCompat.toEu(fe.getEnergyStored(), FeCompat.ratio(false));
            }
        }
        long capacity = getEnergyCapacity();
        if (capacity != 0 && capacity == stored) {
            ((BufferAccess) wfcore$buffer()).wfcore$state(BatteryBufferMachine.State.FINISHED);
        }
        return stored;
    }
}
