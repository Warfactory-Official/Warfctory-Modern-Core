package com.norwood.wfcore.wood;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.registries.datamaps.builtin.Compostable;
import net.neoforged.neoforge.registries.datamaps.builtin.NeoForgeDataMaps;

import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import com.norwood.wfcore.WFCore;

import java.util.Optional;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Primitive blocks of the rubber species GregTech does not ship. */
public final class RubberSpecies {

    public static RubberSpecies PANAMA_RUBBER;
    public static RubberSpecies RUBBER_FIG;

    public final String name;
    /** Item tag holding {@link #log} and {@link #strippedLog}. */
    public final TagKey<Item> logTag;
    public final BlockEntry<FlammablePillarBlock> log;
    public final BlockEntry<FlammablePillarBlock> strippedLog;
    public final BlockEntry<Block> planks;
    public final BlockEntry<LeavesBlock> leaves;
    public final BlockEntry<SaplingBlock> sapling;

    public static void init() {
        PANAMA_RUBBER = new RubberSpecies("panama_rubber", "Panama Rubber");
        RUBBER_FIG = new RubberSpecies("rubber_fig", "Rubber Fig");
    }

    private RubberSpecies(String name, String lang) {
        this.name = name;
        this.logTag = ItemTags.create(WFCore.id(name + "_logs"));
        this.strippedLog = WF_MACHINES
                .block("stripped_" + name + "_log", p -> new FlammablePillarBlock(p, null))
                .initialProperties(() -> Blocks.STRIPPED_OAK_LOG)
                .lang("Stripped " + lang + " Log")
                .blockstate(NonNullBiConsumer.noop())
                .tag(BlockTags.LOGS_THAT_BURN, BlockTags.MINEABLE_WITH_AXE)
                .item()
                .model(NonNullBiConsumer.noop())
                .tag(ItemTags.LOGS_THAT_BURN, CustomTags.RUBBER_LOGS, logTag)
                .build()
                .register();
        this.log = WF_MACHINES
                .block(name + "_log", p -> new FlammablePillarBlock(p, strippedLog::get))
                .initialProperties(() -> Blocks.OAK_LOG)
                .lang(lang + " Log")
                .blockstate(NonNullBiConsumer.noop())
                .tag(BlockTags.LOGS_THAT_BURN, BlockTags.OVERWORLD_NATURAL_LOGS, BlockTags.MINEABLE_WITH_AXE)
                .item()
                .model(NonNullBiConsumer.noop())
                .tag(ItemTags.LOGS_THAT_BURN, CustomTags.RUBBER_LOGS, logTag)
                .build()
                .register();
        this.planks = WF_MACHINES
                .block(name + "_planks", p -> (Block) new Block(p) {

                    @Override
                    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
                        return 20;
                    }

                    @Override
                    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
                        return 5;
                    }
                })
                .initialProperties(() -> Blocks.OAK_PLANKS)
                .lang(lang + " Planks")
                .blockstate(NonNullBiConsumer.noop())
                .tag(BlockTags.PLANKS, BlockTags.MINEABLE_WITH_AXE)
                .item()
                .model(NonNullBiConsumer.noop())
                .tag(ItemTags.PLANKS)
                .build()
                .register();
        this.sapling = WF_MACHINES
                .block(name + "_sapling", p -> new SaplingBlock(grower(name), p))
                .initialProperties(() -> Blocks.OAK_SAPLING)
                .lang(lang + " Sapling")
                .blockstate(NonNullBiConsumer.noop())
                .addLayer(() -> RenderType::cutout)
                .tag(BlockTags.SAPLINGS)
                .item()
                .model(NonNullBiConsumer.noop())
                .dataMap(NeoForgeDataMaps.COMPOSTABLES, new Compostable(0.3f))
                .tag(ItemTags.SAPLINGS)
                .build()
                .register();
        this.leaves = WF_MACHINES
                .block(name + "_leaves", p -> (LeavesBlock) new LeavesBlock(p) {

                    @Override
                    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
                        return 60;
                    }

                    @Override
                    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction face) {
                        return 30;
                    }
                })
                .initialProperties(() -> Blocks.OAK_LEAVES)
                .lang(lang + " Leaves")
                .blockstate(NonNullBiConsumer.noop())
                .loot((table, block) -> table.add(block,
                        table.createLeavesDrops(block, sapling.get(), GTBlocks.RUBBER_LEAVES_DROPPING_CHANCE)))
                .tag(BlockTags.LEAVES, BlockTags.MINEABLE_WITH_HOE)
                .color(() -> GTBlocks::leavesBlockColor)
                .item()
                .model(NonNullBiConsumer.noop())
                .color(() -> GTBlocks::leavesItemColor)
                .dataMap(NeoForgeDataMaps.COMPOSTABLES, new Compostable(0.3f))
                .tag(ItemTags.LEAVES)
                .build()
                .register();
    }

    private static TreeGrower grower(String name) {
        return new TreeGrower(WFCore.id(name).toString(), Optional.empty(),
                Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, WFCore.id(name))), Optional.empty());
    }
}
