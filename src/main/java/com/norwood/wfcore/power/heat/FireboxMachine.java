package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;

import static com.norwood.wfcore.power.heat.HeatContent.*;

public class FireboxMachine extends HeaterMachine {

    public FireboxMachine(BlockEntityCreationInfo info, HeatBed kind) {
        super(info, kind);
    }

    @Override
    public int maxLevel() {
        return PitCoverBlock.STEPS;
    }

    @Override
    protected double heatPerLevel() {
        return (kind == HeatBed.BRICK ? BRICK_RATE : FIREBOX_RATE).get();
    }

    /** Takes one piece of fuel. */
    protected ItemStack nextFuel() {
        return hatches.take(FireboxMachine::burns);
    }

    static boolean burns(ItemStack stack) {
        return !stack.hasCraftingRemainingItem() && stack.getBurnTime(RecipeType.SMELTING) > 0;
    }

    @Override
    protected double supply() {
        return hatches.filled(FireboxMachine::burns);
    }

    @Override
    protected double produce(double wanted) {
        if (fuel <= 0 && age % 5 == 0) {
            ItemStack stack = nextFuel();
            if (!stack.isEmpty()) fuel = stack.getBurnTime(RecipeType.SMELTING) * HEAT_PER_BURN_TICK.get();
        }
        double made = Math.min(wanted, fuel);
        fuel -= made;
        return made;
    }
}
