package com.norwood.wfcore.power.steam_main;

import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.item.tool.GTToolType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;

public class SteamMainBlockEntity extends PipeBlockEntity<SteamMainType, SteamMainProperties> {

    public SteamMainBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override
    public boolean canHaveBlockedFaces() {
        return false;
    }

    @Override
    public boolean canAttachTo(Direction side) {
        if (level == null) return false;
        BlockPos next = getBlockPos().relative(side);
        return !(level.getBlockEntity(next) instanceof SteamMainBlockEntity) &&
                level.getCapability(Capabilities.FluidHandler.BLOCK, next, side.getOpposite()) != null;
    }

    @Override
    public GTToolType getPipeTuneTool() {
        return GTToolType.WRENCH;
    }
}
