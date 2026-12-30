package com.norwood.wfcore.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import com.gregtechceu.gtceu.api.machine.multiblock.IBatteryData;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.PowerSubstationMachine;

import com.norwood.wfcore.power.climate.Climate;
import com.norwood.wfcore.power.storage.BatteryWear;
import com.norwood.wfcore.power.storage.StorageTuning;
import com.norwood.wfcore.power.storage.SubstationBank;
import com.norwood.wfcore.power.storage.SubstationWearData;
import com.norwood.wfcore.power.storage.Wear;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.math.BigInteger;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Mixin(value = PowerSubstationMachine.PowerStationEnergyBank.class, remap = false)
public abstract class StorageBankMixin implements SubstationBank {

    @Shadow
    private long[] storage;
    @Shadow
    private long[] maximums;
    @Shadow
    private BigInteger capacity;

    @Unique
    private List<IBatteryData> wfcore$batteries;
    @Unique
    private SubstationWearData wfcore$data;
    @Unique
    private Map<String, BatteryWear> wfcore$site;
    @Unique
    private Map<String, Double> wfcore$applied;
    @Unique
    private double wfcore$temperature;
    @Unique
    private long wfcore$discharged;
    @Unique
    private double wfcore$leakDue;

    @Shadow
    public abstract long drain(long amount);

    @Shadow
    public abstract long fill(long amount);

    @Shadow
    public abstract BigInteger getStored();

    @Override
    public void wfcore$site(ServerLevel level, BlockPos pos) {
        wfcore$data = SubstationWearData.get(level);
        wfcore$site = wfcore$data.site(pos);
        wfcore$temperature = Climate.ambient(level, pos);
    }

    @Inject(method = "setupBatteries", at = @At("TAIL"))
    private void wfcore$remember(List<IBatteryData> batteries, CallbackInfo ci) {
        wfcore$batteries = List.copyOf(batteries);
        wfcore$derate();
    }

    @Inject(method = "drain", at = @At("RETURN"))
    private void wfcore$count(long amount, CallbackInfoReturnable<Long> cir) {
        wfcore$discharged += cir.getReturnValueJ();
    }

    @Override
    public long wfcore$charge(long offered) {
        double loss = StorageTuning.SUBSTATION_LOSS.get();
        long wanted = (long) (offered * (1 - loss));
        long stored = fill(wanted);
        return stored == wanted ? offered : Math.min(offered, Wear.taken(stored, loss));
    }

    @Override
    public void wfcore$leak(long ticks, double multiplier) {
        wfcore$leakDue += Wear.leak(getStored().doubleValue(), StorageTuning.SUBSTATION_LEAK.get(), ticks) * multiplier;
        long whole = (long) wfcore$leakDue;
        if (whole == 0) return;
        wfcore$leakDue -= whole;
        long counted = wfcore$discharged;
        drain(whole);
        wfcore$discharged = counted;
    }

    @Unique
    private BatteryWear wfcore$of(String type) {
        return wfcore$site == null ? BatteryWear.NONE : wfcore$site.getOrDefault(type, BatteryWear.NONE);
    }

    /** Sets every block's maximum from its type's wear and the site's cold. */
    @Unique
    private void wfcore$derate() {
        if (wfcore$site == null || wfcore$batteries == null) return;
        double cold = StorageTuning.coldCapacity(wfcore$temperature);
        BigInteger sum = BigInteger.ZERO;
        wfcore$applied = new LinkedHashMap<>();
        for (int i = 0; i < wfcore$batteries.size(); i++) {
            IBatteryData battery = wfcore$batteries.get(i);
            BatteryWear wear = wfcore$of(battery.getBatteryName());
            wfcore$applied.put(battery.getBatteryName(), wear.wear());
            maximums[i] = (long) (StorageTuning.usable(battery.getCapacity(), wear) * cold);
            storage[i] = Math.min(storage[i], maximums[i]);
            sum = sum.add(BigInteger.valueOf(maximums[i]));
        }
        capacity = sum;
    }

    @Override
    public void wfcore$settle() {
        long discharged = wfcore$discharged;
        wfcore$discharged = 0;
        if (discharged == 0 || wfcore$site == null || wfcore$applied == null) return;
        double held = 0, room = 0, nominal = 0;
        for (int i = 0; i < maximums.length; i++) {
            held += storage[i];
            room += maximums[i];
            nominal += wfcore$batteries.get(i).getCapacity();
        }
        if (room == 0) return;
        double weighted = discharged * StorageTuning.stress((held + discharged / 2.0) / room) *
                StorageTuning.heatWear(wfcore$temperature);
        double added = Wear.added(weighted, StorageTuning.SUBSTATION_WEAR.get(), nominal, StorageTuning.LIFE.get());
        boolean derate = false;
        for (var applied : wfcore$applied.entrySet()) {
            BatteryWear wear = wfcore$of(applied.getKey()).plus(added);
            wfcore$site.put(applied.getKey(), wear);
            derate |= wear.wear() - applied.getValue() >= 0.001 || wear.dead() && applied.getValue() < 1;
        }
        wfcore$data.setDirty();
        if (derate) wfcore$derate();
    }

    @Override
    public Map<String, BatteryWear> wfcore$wear() {
        Map<String, BatteryWear> out = new LinkedHashMap<>();
        if (wfcore$batteries == null) return out;
        for (IBatteryData battery : wfcore$batteries) {
            out.put(battery.getBatteryName(), wfcore$of(battery.getBatteryName()));
        }
        return out;
    }

    @Override
    public int wfcore$blocks() {
        return wfcore$batteries == null ? 0 : wfcore$batteries.size();
    }

    @Override
    public void wfcore$refurbish() {
        wfcore$wear().forEach((type, wear) -> {
            if (wear.wear() > 0) wfcore$site.put(type, wear.refurbished());
        });
        wfcore$data.setDirty();
        wfcore$derate();
    }

    @Override
    public double wfcore$chargeFactor() {
        return wfcore$site == null ? 1 : StorageTuning.coldCharge(wfcore$temperature);
    }
}
