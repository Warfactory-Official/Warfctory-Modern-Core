package com.norwood.wfcore.rack;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;

/** A blast that takes any of these takes the rack. */
public final class RackBlocks {

    private RackBlocks() {}

    public static class Controller extends MetaMachineBlock {

        public Controller(Properties properties, MachineDefinition definition) {
            super(properties, definition);
        }

        @Override
        public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
            blast(level, pos);
            super.onBlockExploded(state, level, pos, explosion);
        }
    }

    public static class Casing extends Block {

        public Casing(Properties properties) {
            super(properties);
        }

        @Override
        public void onBlockExploded(BlockState state, Level level, BlockPos pos, Explosion explosion) {
            blast(level, pos);
            super.onBlockExploded(state, level, pos, explosion);
        }
    }

    private static void blast(Level level, BlockPos pos) {
        if (level.isClientSide) {
            return;
        }
        for (BlockPos at : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 2, 1))) {
            if (level.getBlockEntity(at) instanceof ServerRackMachine rack && rack.holds(pos)) {
                rack.burst();
            }
        }
    }
}
