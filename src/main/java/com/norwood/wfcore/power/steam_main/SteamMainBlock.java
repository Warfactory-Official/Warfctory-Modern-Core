package com.norwood.wfcore.power.steam_main;

import com.gregtechceu.gtceu.api.block.PipeBlock;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.item.tool.GTToolType;
import com.gregtechceu.gtceu.api.pipenet.IPipeNode;
import com.gregtechceu.gtceu.api.registry.registrate.provider.GTBlockstateProvider;
import com.gregtechceu.gtceu.client.model.pipe.PipeModel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.sound.WFSounds;
import org.jetbrains.annotations.Nullable;

public class SteamMainBlock extends PipeBlock<SteamMainType, SteamMainProperties, LevelSteamNet> {

    public SteamMainBlock(Properties properties) {
        super(properties, SteamMainType.NORMAL);
    }

    void attachCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.FluidHandler.BLOCK, (level, pos, state, blockEntity, side) -> {
            if (!(blockEntity instanceof SteamMainBlockEntity pipe)) return null;
            if (side != null && !level.isClientSide() && !pipe.isConnected(side)) return null;
            return new SteamMainHandler(pipe, side == null ? null : pos.relative(side));
        }, this);
    }

    /** A broken main under pressure only puffs. */
    @Override
    public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (level instanceof ServerLevel server && !state.is(next.getBlock())) {
            SteamNet net = LevelSteamNet.getOrCreate(server).getNetFromPos(pos);
            if (net != null && net.pressurised(server)) {
                server.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 40,
                        0.3, 0.3, 0.3, 0.08);
                server.playSound(null, pos, WFSounds.STEAM_RELEASE.get(), SoundSource.BLOCKS, 1, 1);
            }
        }
        super.onRemove(state, level, pos, next, moving);
    }

    @Override
    public LevelSteamNet getWorldPipeNet(ServerLevel level) {
        return LevelSteamNet.getOrCreate(level);
    }

    @Override
    public BlockEntityType<? extends PipeBlockEntity<SteamMainType, SteamMainProperties>> getBlockEntityType() {
        return SteamMainContent.PIPE_BE.get();
    }

    @Override
    public SteamMainProperties createRawData(BlockState state, @Nullable ItemStack stack) {
        return SteamMainProperties.INSTANCE;
    }

    @Override
    public SteamMainProperties createProperties(IPipeNode<SteamMainType, SteamMainProperties> node) {
        return SteamMainProperties.INSTANCE;
    }

    @Override
    public SteamMainProperties getFallbackType() {
        return SteamMainProperties.INSTANCE;
    }

    @Override
    public PipeModel createPipeModel(GTBlockstateProvider provider) {
        return new PipeModel(this, provider, SteamMainType.NORMAL.getThickness(),
                WFCore.id("block/pipe/steam_main_side"), WFCore.id("block/pipe/steam_main_end"));
    }

    @Override
    public boolean canPipesConnect(IPipeNode<SteamMainType, SteamMainProperties> self, Direction side,
                                   IPipeNode<SteamMainType, SteamMainProperties> other) {
        return self instanceof SteamMainBlockEntity && other instanceof SteamMainBlockEntity;
    }

    @Override
    public boolean canPipeConnectToBlock(IPipeNode<SteamMainType, SteamMainProperties> self, Direction side,
                                         Level level, BlockPos pos) {
        return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, side.getOpposite()) != null;
    }

    @Override
    public GTToolType getPipeTuneTool() {
        return GTToolType.WRENCH;
    }
}
