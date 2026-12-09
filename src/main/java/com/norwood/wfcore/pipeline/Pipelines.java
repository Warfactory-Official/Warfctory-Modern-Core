package com.norwood.wfcore.pipeline;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

import com.norwood.wfcore.WFCore;
import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class Pipelines {

    public static BlockEntry<PipeAnchorBlock> ANCHOR;
    public static BlockEntityEntry<PipeAnchorBlockEntity> ANCHOR_BE;

    private Pipelines() {}

    public static void init() {
        ANCHOR = WF_MACHINES.block("pipe_anchor", PipeAnchorBlock::new)
                .properties(p -> p.mapColor(MapColor.METAL)
                        .sound(SoundType.METAL)
                        .strength(5.0f, 10.0f)
                        .noOcclusion()
                        .pushReaction(PushReaction.BLOCK)
                        .isValidSpawn((s, l, pos, e) -> false))
                .blockstate(NonNullBiConsumer.noop())
                .loot(NonNullBiConsumer.noop())
                .tag(BlockTags.MINEABLE_WITH_PICKAXE)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
        ANCHOR_BE = WF_MACHINES.blockEntity("pipe_anchor", PipeAnchorBlockEntity::new)
                .validBlocks(ANCHOR)
                .register();
        PipeProbe.registerCommon();
    }

    @SubscribeEvent
    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, ANCHOR_BE.get(), PipeAnchorBlockEntity::capability);
    }

    @EventBusSubscriber(modid = WFCore.MOD_ID)
    public static final class GameEvents {

        /** Spans cannot intersect blocks: refuse placements into a loaded span. */
        @SubscribeEvent
        public static void onPlace(BlockEvent.EntityPlaceEvent event) {
            if (!(event.getLevel() instanceof ServerLevel level)) return;
            PipeSpanIndex index = PipeSpanIndex.of(level);
            if (index.isEmpty()) return;
            BlockPos pos = event.getPos();
            BlockState state = event.getPlacedBlock();
            for (PipeSpanIndex.Entry e : index.near(new AABB(pos))) {
                if (e.touches(pos)) continue;
                if (PipeLinking.blocks(level, pos, state, e.from(), e.to(), e.radius())) {
                    event.setCanceled(true);
                    return;
                }
            }
        }

        @SubscribeEvent
        public static void onLevelUnload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof Level level) PipeSpanIndex.forget(level);
        }
    }
}
