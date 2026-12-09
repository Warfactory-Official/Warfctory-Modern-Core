package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.capability.GTCapability;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.api.capability.IACEnergyContainer;
import com.norwood.wfcore.common.capability.WFCapabilities;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;
import org.jetbrains.annotations.Nullable;

import java.util.EnumMap;
import java.util.Map;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class PowerLines {

    public static final Map<PylonKind, BlockEntry<? extends PowerlineBlock>> PYLONS = new EnumMap<>(PylonKind.class);
    public static BlockEntry<PylonPartBlock> PART;
    public static BlockEntityEntry<PylonBlockEntity> PYLON_BE;

    private PowerLines() {}

    public static void init() {
        for (PylonKind kind : PylonKind.VALUES) {
            boolean wood = kind.id.contains("wood");
            BlockEntry<? extends PowerlineBlock> entry = WF_MACHINES
                    .block(kind.id, p -> kind.connector() ? new ConnectorBlock(p, kind) : new PylonBlock(p, kind))
                    .properties(p -> p.mapColor(wood ? MapColor.WOOD : MapColor.METAL)
                            .sound(wood ? SoundType.WOOD : SoundType.METAL)
                            .strength(wood ? 2.0f : 5.0f, 6.0f)
                            .noOcclusion()
                            .pushReaction(PushReaction.BLOCK)
                            .isValidSpawn((s, l, pos, e) -> false))
                    .blockstate(NonNullBiConsumer.noop())
                    .loot(NonNullBiConsumer.noop())
                    .tag(wood ? BlockTags.MINEABLE_WITH_AXE : BlockTags.MINEABLE_WITH_PICKAXE)
                    .item(BlockItem::new)
                    .model(NonNullBiConsumer.noop())
                    .build()
                    .register();
            PYLONS.put(kind, entry);
        }
        PART = WF_MACHINES.block("pylon_part", PylonPartBlock::new)
                .properties(p -> p.mapColor(MapColor.METAL)
                        .strength(5.0f, 6.0f)
                        .noOcclusion()
                        .dynamicShape()
                        .noLootTable()
                        .pushReaction(PushReaction.BLOCK)
                        .isValidSpawn((s, l, pos, e) -> false))
                .blockstate(NonNullBiConsumer.noop())
                .register();
        PYLON_BE = WF_MACHINES.blockEntity("pylon", PylonBlockEntity::new)
                .validBlocks(PYLONS.values().toArray(BlockEntry[]::new))
                .register();
        PylonProbe.registerCommon();
    }

    public static boolean isPowerline(BlockState state) {
        return state.getBlock() instanceof PowerlineBlock || state.getBlock() instanceof PylonPartBlock;
    }

    @Nullable
    static IEnergyContainer inlet(Level level, BlockPos pos, BlockState state, @Nullable Direction side) {
        BlockPos core = state.getBlock() instanceof PylonPartBlock ? PylonPartBlock.core(state, pos) : pos;
        PylonBlockEntity be = PylonBlockEntity.loaded(level, core);
        return be == null ? null : be.inlet(pos, side);
    }

    @Nullable
    static IACEnergyContainer acInlet(Level level, BlockPos pos, BlockState state, @Nullable Direction side) {
        BlockPos core = state.getBlock() instanceof PylonPartBlock ? PylonPartBlock.core(state, pos) : pos;
        PylonBlockEntity be = PylonBlockEntity.loaded(level, core);
        return be == null ? null : be.acInlet(pos, side);
    }

    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        Block[] blocks = new Block[PYLONS.size() + 1];
        int i = 0;
        for (BlockEntry<? extends PowerlineBlock> entry : PYLONS.values()) blocks[i++] = entry.get();
        blocks[i] = PART.get();
        event.registerBlock(GTCapability.CAPABILITY_ENERGY_CONTAINER,
                (level, pos, state, be, side) -> inlet(level, pos, state, side), blocks);
        event.registerBlock(WFCapabilities.CAPABILITY_AC_ENERGY,
                (level, pos, state, be, side) -> acInlet(level, pos, state, side), blocks);
    }

    @EventBusSubscriber(modid = WFCore.MOD_ID)
    public static final class GameEvents {

        @SubscribeEvent
        public static void onLevelLoad(LevelEvent.Load event) {
            if (event.getLevel() instanceof ServerLevel level) PowerLineGraph.prime(level);
        }

        @SubscribeEvent
        public static void onLevelUnload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof ServerLevel level) {
                PowerLineNet.forget(level);
                PowerLineGraph.forget(level);
            }
            if (event.getLevel() instanceof Level level) WireSpanIndex.forget(level);
        }
    }
}
