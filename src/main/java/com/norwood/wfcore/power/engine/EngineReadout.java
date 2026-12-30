package com.norwood.wfcore.power.engine;

import net.minecraft.network.chat.Component;
import java.util.List;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

import org.jetbrains.annotations.Nullable;

/** What clients see of an engine, packed for sync: the gauges, then a material and a wear per cylinder slot. */
public record EngineReadout(int[] data) {

    private static final int RPM = 0, TEMPERATURE = 1, EXHAUST = 2, EU = 3, KNOCK = 4, FLAGS = 5, FUEL = 6, SLOTS = 7;
    private static final int LUBRICATED = 1, COOLED = 2, CRANKING = 4, STOPPED = 8;

    static int[] empty() {
        return new int[] { 0, 20, 20, 0, 0, LUBRICATED | COOLED, -1 };
    }

    static int[] of(EngineRunner runner, IItemHandlerModifiable cylinders, int blown, int slots, boolean stopped) {
        EngineSim sim = runner.sim;
        int[] data = new int[SLOTS + slots * 2];
        data[RPM] = (int) sim.rpm;
        data[TEMPERATURE] = (int) sim.temperature;
        data[EXHAUST] = (int) sim.exhaust;
        data[EU] = (int) sim.eu;
        data[KNOCK] = (int) Math.ceil(sim.knock * 100);
        data[FLAGS] = (sim.lubricated ? LUBRICATED : 0) | (sim.cooled ? COOLED : 0) |
                (runner.cranking() ? CRANKING : 0) | (stopped ? STOPPED : 0);
        data[FUEL] = EngineContent.TUNING.fluidFuels().indexOf(runner.fuel());
        for (int i = 0; i < slots; i++) {
            var stack = cylinders.getStackInSlot(i);
            var limits = EngineCylinderItem.limits(stack);
            data[SLOTS + i] = limits == null ? 0 : EngineContent.known.indexOf(limits) + 1;
            data[SLOTS + slots + i] = (blown & 1 << i) != 0 ? -2 : limits == null ? -1 :
                    100 * stack.getDamageValue() / Math.max(1, stack.getMaxDamage());
        }
        return data;
    }

    public int rpm() {
        return data[RPM];
    }

    public int temperature() {
        return data[TEMPERATURE];
    }

    public int exhaust() {
        return data[EXHAUST];
    }

    public int eu() {
        return data[EU];
    }

    public int knock() {
        return data[KNOCK];
    }

    public boolean lubricated() {
        return (data[FLAGS] & LUBRICATED) != 0;
    }

    public boolean cooled() {
        return (data[FLAGS] & COOLED) != 0;
    }

    public boolean cranking() {
        return (data[FLAGS] & CRANKING) != 0;
    }

    @Nullable
    public Fluid fuel() {
        return data[FUEL] < 0 ? null : EngineContent.TUNING.fluidFuels().get(data[FUEL]).fluid();
    }

    /** Wear factor of the fuel, 1 = clean. */
    public double dirt() {
        return data[FUEL] < 0 ? 1 : EngineContent.TUNING.fluidFuels().get(data[FUEL]).row().get(EngineContent.FUEL_DIRT);
    }

    public List<Component> fuelTraits() {
        return data[FUEL] < 0 ? List.of() : EngineContent.traits(EngineContent.TUNING.fluidFuels().get(data[FUEL]).row());
    }

    public int slots() {
        return (data.length - SLOTS) / 2;
    }

    /** What the slot holds, null when empty. */
    @Nullable
    public EngineContent.Limits limits(int slot) {
        int index = slot < slots() ? data[SLOTS + slot] : 0;
        return index == 0 ? null : EngineContent.known.get(index - 1);
    }

    /** Switched off and still, open to hands. */
    public boolean stopped() {
        return (data[FLAGS] & STOPPED) != 0;
    }

    /** Material ARGB of the slot's cylinder, 0 when empty. */
    public int color(int slot) {
        EngineContent.Limits limits = limits(slot);
        return limits == null ? 0 : limits.material().getMaterialARGB() | 0xFF000000;
    }

    /** Percent used; -1 when empty, -2 when blown out. */
    public int wear(int slot) {
        return slot < slots() ? data[SLOTS + slots() + slot] : -1;
    }
}
