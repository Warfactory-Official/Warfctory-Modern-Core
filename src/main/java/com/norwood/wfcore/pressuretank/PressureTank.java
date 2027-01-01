package com.norwood.wfcore.pressuretank;

import com.gregtechceu.gtceu.api.item.ComponentItem;
import com.gregtechceu.gtceu.api.item.component.ThermalFluidStats;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.common.item.behavior.ItemFluidContainer;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.fluids.SimpleFluidContent;

import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Refillable gas / cryogenic fluid container. */
public final class PressureTank {

    public static final int CAPACITY = 16 * FluidType.BUCKET_VOLUME;
    private static final int MAX_KELVIN = 1200;

    public static ItemEntry<ComponentItem> ITEM;

    private PressureTank() {}

    public static void init() {
        ITEM = WF_MACHINES.item("pressure_tank", ComponentItem::new)
                .lang("%s Pressure Tank")
                .properties(p -> p.stacksTo(1))
                .model(NonNullBiConsumer.noop())
                .onRegister(GTItems.attach(GTItems.cellName(),
                        ThermalFluidStats.create(CAPACITY, MAX_KELVIN, true, false, true, false, true),
                        new ItemFluidContainer()))
                .register();
    }

    public static SimpleFluidContent contents(ItemStack tank) {
        return tank.getOrDefault(GTDataComponents.FLUID_CONTENT, SimpleFluidContent.EMPTY);
    }
}
