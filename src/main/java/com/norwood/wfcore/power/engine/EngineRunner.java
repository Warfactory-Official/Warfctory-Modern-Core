package com.norwood.wfcore.power.engine;

import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

import com.norwood.wfcore.common.sound.Voices;
import com.norwood.wfcore.common.sound.WFSounds;
import com.norwood.wfcore.power.climate.ClimateMath;
import com.norwood.wfcore.power.climate.ClimateSettings;
import com.norwood.wfcore.reactor.ReactorTuning;
import org.jetbrains.annotations.Nullable;

/** Feeds an {@link EngineSim} from cylinder slots and fluid tanks, and wears the cylinders out. */
public final class EngineRunner {

    /** Where the engine draws its fluids from. */
    public interface Supply {

        int available(Fluid fluid);

        int drain(Fluid fluid, int amount);
    }

    public final EngineSim sim;
    private final EngineSim.Rules rules = new EngineSim.Rules();
    private final double[] wearCarry;
    private double fuelStock, lubeStock, coolantStock;
    @Nullable
    private ReactorTuning.FluidFuel fuel;
    private double quirk, knockShift, siteOutput = 1, site = 20, blockPressure = Double.MAX_VALUE;
    private int cranked;
    private boolean airCooled;
    private boolean cranking;
    private int starved;
    private final Voices voices = new Voices();
    private boolean running;
    private int idleCalls;
    /** Negative until the first call: an engine loaded in full swing does not start again. */
    private double heardRpm = -1;

    public EngineRunner(int size) {
        sim = new EngineSim(size);
        wearCarry = new double[size];
    }

    /** Null once none has reached the cylinders for a second. */
    @Nullable
    public ReactorTuning.FluidFuel fuel() {
        return starved > 20 ? null : fuel;
    }

    public EngineSim.Rules rules() {
        return rules;
    }

    /** Air temperature of the site, °C. */
    public void site(double celsius) {
        site = celsius;
    }

    /** Displacement of a cylinder and the stroke pressure the block itself withstands. */
    public void size(double bore, double pressure) {
        sim.bore = bore;
        blockPressure = pressure;
    }

    /** Never asks for coolant, whatever its cylinders. */
    public void airCooled() {
        airCooled = true;
    }

    /** Degrees the best timing of this engine lies beside the fuel's, never pushed past where knock begins; that stays put. */
    public void quirk(double degrees) {
        quirk = degrees;
    }

    /** Degrees knock starts later, output factor and °C of the air around the block, beyond what {@link #site} does. */
    public void climate(double knockShift, double output, double air) {
        this.knockShift = knockShift;
        siteOutput = output;
        sim.air = air;
    }

    public boolean cranking() {
        return cranking;
    }

    /**
     * @return a bit per slot whose cylinder blew out in this tick.
     */
    public int tick(IItemHandlerModifiable cylinders, Supply supply, boolean running, double timing, double charge,
                    double efficiency, int blown, long age) {
        if (age % 20 == 0 || age == 1) EngineContent.fill(rules);
        sim.timing = timing;
        sim.charge = charge;
        sim.efficiency = efficiency * siteOutput * ClimateMath.engineOutput(site, ClimateSettings.COLD_BELOW.get(),
                EngineContent.COLD_LOSS.get());
        sim.blown = blown;
        boolean needsLube = false, needsCoolant = false;
        for (int i = 0; i < sim.size; i++) {
            var limits = (blown & 1 << i) != 0 ? null : EngineCylinderItem.limits(cylinders.getStackInSlot(i));
            sim.fitted[i] = limits != null;
            if (limits != null) {
                sim.heatLimit[i] = limits.heat();
                sim.pressureLimit[i] = Math.min(limits.pressure(), blockPressure);
                sim.revs[i] = limits.revs();
                sim.thrift[i] = limits.thrift();
                sim.knockShare[i] = limits.knockShare();
                sim.cleanliness[i] = limits.cleanliness();
                needsLube |= !limits.selfLubricating();
                needsCoolant |= !airCooled && !limits.airCooled();
            }
        }
        boolean on = running && sim.cylinders() > 0;
        if (on && (fuel == null || fuelStock < 1 && supply.available(fuel.fluid()) == 0) && age % 10 == 1) {
            findFuel(supply);
        }
        sim.fuelEuPerMb = fuel == null ? 0 : fuel.row().get(EngineContent.FUEL_EU);
        double margin = (fuel == null ? 0 : fuel.row().get(EngineContent.FUEL_KNOCK_MARGIN)) + knockShift;
        double off = Math.min(quirk, Math.max(0, rules.knockTolerance + margin));
        sim.fuelTiming = fuel == null ? 0 : fuel.row().get(EngineContent.FUEL_TIMING) + off;
        sim.fuelDirt = fuel == null ? 1 : fuel.row().get(EngineContent.FUEL_DIRT);
        sim.fuelKnockMargin = margin - off;

        if (!on || sim.rpm > 0) cranked = 0;
        cranking = on && fuel != null && sim.rpm <= 0 && sim.temperature < EngineContent.WARM_BLOCK.get() &&
                cranked < ClimateMath.coldStartTicks(site, ClimateSettings.COLD_BELOW.get(), EngineContent.COLD_START.get()) *
                        fuel.row().get(EngineContent.FUEL_COLD_START);
        if (cranking) cranked++;

        boolean firing = false;
        if (on && fuel != null && !cranking) {
            double need = sim.fuelNeed(rules);
            if (fuelStock < need) fuelStock += supply.drain(fuel.fluid(), (int) Math.ceil(need - fuelStock));
            if (fuelStock >= need) {
                fuelStock -= need;
                firing = true;
            }
        }
        starved = firing || !on || cranking ? 0 : starved + 1;
        if (on) {
            double lube = needsLube ? sim.lubeNeed(rules) : 0;
            if (needsLube && lubeStock <= lube) lubeStock += supply.drain(GTMaterials.Lubricant.getFluid(), (int) Math.ceil(lube) + 1);
            sim.lubricated = lubeStock >= lube;
            lubeStock = Math.max(0, lubeStock - lube);
            double water = needsCoolant ? sim.coolantNeed(rules) : 0;
            if (needsCoolant && coolantStock <= water) {
                Fluid coolant = supply.available(GTMaterials.DistilledWater.getFluid()) > 0 ?
                        GTMaterials.DistilledWater.getFluid() : Fluids.WATER;
                coolantStock += supply.drain(coolant, (int) Math.ceil(water) + 1);
            }
            sim.cooled = coolantStock >= water;
            coolantStock = Math.max(0, coolantStock - water);
        }
        if (!on) sim.lubricated = sim.cooled = true;
        sim.step(rules, firing);
        return wear(cylinders);
    }

    private void findFuel(Supply supply) {
        for (var row : EngineContent.TUNING.fluidFuels()) {
            if (supply.available(row.fluid()) > 0) {
                if (row != fuel) fuelStock = 0;
                fuel = row;
                return;
            }
        }
    }

    private int wear(IItemHandlerModifiable cylinders) {
        int out = 0;
        for (int i = 0; i < sim.size; i++) {
            if (!sim.fitted[i]) continue;
            wearCarry[i] += sim.wear[i];
            ItemStack stack = cylinders.getStackInSlot(i);
            var limits = EngineCylinderItem.limits(stack);
            if (sim.knock > limits.shatterKnock()) {
                cylinders.setStackInSlot(i, ItemStack.EMPTY);
                wearCarry[i] = 0;
                out |= 1 << i;
                continue;
            }
            if (wearCarry[i] < 20) continue;
            int max = stack.getMaxDamage();
            double units = wearCarry[i] * max / Math.max(1, limits.life());
            int whole = (int) units;
            if (whole == 0) continue;
            wearCarry[i] *= (units - whole) / units;
            if (stack.getDamageValue() + whole >= max) {
                cylinders.setStackInSlot(i, ItemStack.EMPTY);
                wearCarry[i] = 0;
                out |= 1 << i;
            } else {
                ItemStack worn = stack.copy();
                worn.setDamageValue(stack.getDamageValue() + whole);
                cylinders.setStackInSlot(i, worn);
            }
        }
        return out;
    }

    /** A cylinder leaving the block: bang, smoke and scrap, no block damage. */
    public static void blowOut(ServerLevel level, BlockPos at) {
        double x = at.getX() + 0.5, y = at.getY() + 0.5, z = at.getZ() + 0.5;
        level.explode(null, x, y, z, (float) EngineContent.BLOWOUT_BLAST.get(), Level.ExplosionInteraction.NONE);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 30, 0.3, 0.3, 0.3, 0.05);
        level.playSound(null, at, WFSounds.ENGINE_BLOWOUT.get(), SoundSource.BLOCKS, 3, 1);
        ItemEntity scrap = new ItemEntity(level, x, y + 0.5, z, new ItemStack(Items.IRON_NUGGET, 3));
        scrap.setDeltaMovement(level.random.nextGaussian() * 0.2, 0.5, level.random.nextGaussian() * 0.2);
        level.addFreshEntity(scrap);
    }

    /** Start, stop, knock and overheating; call every 5 ticks. */
    public void effects(ServerLevel level, BlockPos at) {
        if (cranking) voices.play(level, at, WFSounds.ENGINE_CRANK.get(), 78, 1);
        idleCalls = sim.eu > 0 ? 0 : idleCalls + 1;
        if (!running && sim.eu > 0) {
            running = true;
            if (heardRpm == 0) voices.play(level, at, WFSounds.ENGINE_START.get(), 74, 1.5F);
        } else if (running && idleCalls == 2) {
            running = false;
            voices.play(level, at, WFSounds.ENGINE_STOP.get(), 57, 1.5F);
        }
        heardRpm = sim.rpm;
        if (sim.rpm <= 0) return;
        double x = at.getX() + 0.5, y = at.getY() + 1.2, z = at.getZ() + 0.5;
        if (sim.knock > 0) {
            voices.play(level, at, WFSounds.ENGINE_KNOCK.get(), 30, (float) Math.min(1.5, 0.3 + sim.knock));
        }
        if (sim.temperature >= EngineContent.WARNING_TEMPERATURE.get()) {
            level.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 10, 0.8, 0.3, 0.8, 0.02);
            voices.play(level, at, WFSounds.PLANT_ALARM.get(), 80, 2);
        }
    }
}
