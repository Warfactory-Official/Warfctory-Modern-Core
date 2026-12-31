package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.property.GTMachineModelProperties;
import com.gregtechceu.gtceu.api.machine.trait.recipe.RecipeLogic;

/** Front texture of a machine without a {@link RecipeLogic}. */
public final class ControllerFront {

    private ControllerFront() {}

    /** {@code held}: wants to run and cannot; wins over {@code runs}. */
    public static void show(MetaMachine machine, boolean runs, boolean held) {
        RecipeLogic.Status status = held ? RecipeLogic.Status.SUSPEND : runs ? RecipeLogic.Status.WORKING : RecipeLogic.Status.IDLE;
        var state = machine.getRenderState();
        if (state.getValue(GTMachineModelProperties.RECIPE_LOGIC_STATUS) != status) {
            machine.setRenderState(state.setValue(GTMachineModelProperties.RECIPE_LOGIC_STATUS, status));
        }
    }
}
