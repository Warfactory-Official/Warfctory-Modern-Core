package com.norwood.wfcore.integration.combinedassault.rail;

import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableFluidTank;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.transfer.fluid.CustomFluidTank;
import com.wf.combinedassault.rail.station.Hosing;

/** Tank with a hose for the car beside it. Its one hatch gives the direction: input fills the car, output empties it. */
public class RailFluidMachine extends RailStationMachine implements Hosing.Machine {

    static final String[][] SLICES = {
            {"      SSSS", "      FBBB", "      FBBB", "      FBBB", "      FBBB", "      F   ", "      F   ", "      SS  "},
            {"      SSSS", "       BBB", "       BBB", "       BBB", "       BBB", "          ", "          ", "      SS  "},
            {"      SSSS", "       BBB", "       BBB", "       BBB", "       BBB", "          ", "      G   ", "      SS  "},
            {"      SSSS", "       GSC", "       P  ", "       P  ", "       P  ", "       P  ", "      PP  ", "      SS  "},
            {"      SSSS", "      FGSS", "      F   ", "      F   ", "      F   ", "      F   ", "      F   ", "      SS  "}
    };
    /** mB per tick at LV, doubled per tier. */
    private static final int LV_RATE = 100;
    private static final int CAPACITY = 64_000;

    @SaveField
    private final CustomFluidTank tank = new CustomFluidTank(CAPACITY);
    private final Hosing hosing = new Hosing();
    private NotifiableFluidTank hatch;

    public RailFluidMachine(BlockEntityCreationInfo info) {
        super(info, SLICES, "GPB", IO.NONE);
        tank.setOnContentsChanged(this::setChanged);
    }

    @Override
    public Hosing hosing() {
        return hosing;
    }

    CustomFluidTank tank() {
        return tank;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        for (MultiblockPartMachine part : getParts()) {
            for (var handlers : part.getRecipeHandlers()) {
                handlers.getCapability(FluidRecipeCapability.CAP).stream().filter(NotifiableFluidTank.class::isInstance)
                        .map(NotifiableFluidTank.class::cast).forEach(found -> hatch = found);
            }
        }
    }

    @Override
    protected void work(int tier) {
        boolean fills = hatch.getHandlerIO() == IO.IN;
        int rate = LV_RATE << (tier - GTValues.LV);
        CustomFluidTank outside = hatch.getStorages()[0];
        if (fills) {
            move(outside, tank, 2 * rate);
        } else {
            move(tank, outside, 2 * rate);
        }
        powered = stored(tier, 1);
        int pumped = hosing.tick(getLevel(), middle(), lift(), tank, fills, powered ? rate : 0);
        if (pumped > 0) {
            spend(tier, 1);
        }
        if (pumped > 0 || !hosing.pumping()) {
            moved = pumped * 20;
        }
    }

    private static void move(IFluidHandler from, IFluidHandler to, int most) {
        FluidStack offered = from.drain(most, IFluidHandler.FluidAction.SIMULATE);
        int taken = offered.isEmpty() ? 0 : to.fill(offered, IFluidHandler.FluidAction.EXECUTE);
        if (taken > 0) {
            from.drain(offered.copyWithAmount(taken), IFluidHandler.FluidAction.EXECUTE);
        }
    }

    @Override
    protected boolean carHere() {
        return Hosing.car(getLevel(), middle(), lift()) != null;
    }

    /** Also on unload: the tank keeps its fluid. */
    @Override
    protected void stop() {
        hatch = null;
        hosing.drop();
    }

    @Override
    protected boolean takeChanged() {
        return hosing.takeChanged();
    }

    @Override
    protected CompoundTag show() {
        return hosing.save(getLevel().registryAccess());
    }

    @Override
    protected void show(CompoundTag tag) {
        hosing.load(tag, getLevel().registryAccess());
    }

    @Override
    protected void tickModel() {
        hosing.tickClient();
    }
}
