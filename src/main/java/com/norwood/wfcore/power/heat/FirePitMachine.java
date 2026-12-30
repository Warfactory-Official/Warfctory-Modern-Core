package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;

import net.minecraft.core.BlockPos;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.state.BlockState;

/** An open fire between bricks. Fuel goes into the controller; the {@link PitCoverBlock} is its throttle. */
public class FirePitMachine extends FireboxMachine {

    static final int SLOTS = 3;

    @SaveField
    public final NotifiableItemStackHandler fuels;

    public FirePitMachine(BlockEntityCreationInfo info) {
        super(info, HeatBed.BRICK);
        fuels = attachTrait(new NotifiableItemStackHandler(SLOTS, IO.IN, IO.IN).setFilter(FireboxMachine::burns));
    }

    @Override
    protected ItemStack nextFuel() {
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack stack = fuels.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            fuels.setStackInSlot(slot, stack.copyWithCount(stack.getCount() - 1));
            return stack.copyWithCount(1);
        }
        return ItemStack.EMPTY;
    }

    @Override
    protected double supply() {
        double held = 0;
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack stack = fuels.getStackInSlot(slot);
            if (!stack.isEmpty()) held += stack.getCount() / (double) stack.getMaxStackSize();
        }
        return held / SLOTS;
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (isRemote()) return;
        cover();
        glow(lit);
    }

    @Override
    public void setLevelSetting(int value) {
        super.setLevelSetting(value);
        if (isFormed()) cover();
    }

    private void cover() {
        BlockPos pos = getBlockPos().below();
        BlockState state = getLevel().getBlockState(pos);
        if (state.getBlock() instanceof PitCoverBlock && state.getValue(PitCoverBlock.AIR) != getLevelSetting()) {
            PitCoverBlock.slide(getLevel(), pos, state, getLevelSetting());
        }
    }

    @Override
    protected void glow(boolean on) {
        BlockPos pos = base();
        if (!getLevel().isLoaded(pos)) return;
        BlockState state = getLevel().getBlockState(pos);
        if (state.getBlock() instanceof CampfireBlock) getLevel().setBlock(pos, state.setValue(CampfireBlock.LIT, on), Block.UPDATE_ALL);
    }

    @Override
    public void onMachineDestroyed() {
        super.onMachineDestroyed();
        for (int slot = 0; slot < SLOTS; slot++) {
            Containers.dropItemStack(getLevel(), getBlockPos().getX(), getBlockPos().getY(), getBlockPos().getZ(), fuels.getStackInSlot(slot));
        }
    }
}
