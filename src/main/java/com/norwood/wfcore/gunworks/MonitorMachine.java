package com.norwood.wfcore.gunworks;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.utils.ExtendedUseOnContext;
import com.gregtechceu.gtceu.api.machine.feature.IMuiMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.common.machine.owner.MachineOwner;

/** Opens the screen of the multiblock it belongs to. */
public class MonitorMachine extends MultiblockPartMachine {

    public MonitorMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    @Override
    public boolean canShared(MultiblockControllerMachine controller, String substructureName) {
        return false;
    }

    @Override
    public InteractionResult onUse(ExtendedUseOnContext context) {
        for (MultiblockControllerMachine controller : getControllers()) {
            if (controller instanceof IMuiMachine machine && MachineOwner.canOpenOwnerMachine(context.getPlayer(), controller)) {
                return machine.tryToOpenUI(context.getPlayer(), context.getHand(), new BlockHitResult(context.getClickLocation(), context.getClickedFace(), context.getClickedPos(), context.isInside()));
            }
        }
        return super.onUse(context);
    }
}
