package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.sync_system.annotations.SaveField;
import com.gregtechceu.gtceu.api.sync_system.annotations.SyncToClient;
import com.norwood.wfcore.common.data.WFBlocks;

public class RocketHallMachine extends MultiblockControllerMachine {

    @SaveField
    @SyncToClient
    private int bays = RocketHall.SOYUZ_BAYS;

    public RocketHallMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public void formStructure(String substructureName) {
        super.formStructure(substructureName);
        if (isRemote() || !isFormed()) {
            return;
        }
        int found = RocketHall.SOYUZ_BAYS;
        // Last cell checked of a bay: a bay matched in part leaves its others in the cache.
        while (found < RocketHall.MOST_BAYS && getDefaultPatternState().getCache().containsKey(cell((found + 1) * RocketHall.BAY, RocketHall.HEIGHT - 1, RocketHall.WIDTH - 1).asLong())) {
            found++;
        }
        bays = found;
        syncDataHolder.markClientSyncFieldDirty("bays");
    }

    public int bays() {
        return bays;
    }

    /** Away from the controller's face. */
    public Direction along() {
        return getFrontFacing().getOpposite();
    }

    /** As in {@link RocketHall#slices}. */
    public BlockPos cell(int slice, int row, int column) {
        return getBlockPos().relative(along(), slice).above(row - 1).relative(along().getClockWise(), RocketHall.WIDTH - 1 - column);
    }

    AABB bounds() {
        return new AABB(cell(0, 0, 0)).minmax(new AABB(cell(bays * RocketHall.BAY, RocketHall.HEIGHT - 1, RocketHall.WIDTH - 1)));
    }
}
