package com.norwood.wfcore.wood;

import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.providers.number.UniformGenerator;

import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import java.util.List;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Charcoal pile results; {@link WoodTier#MEDIUM} stays GregTech's brittle charcoal. */
public final class CharcoalBlocks {

    public static BlockEntry<Block> LIGHT_BRITTLE_CHARCOAL;
    public static BlockEntry<Block> DENSE_BRITTLE_CHARCOAL;

    private CharcoalBlocks() {}

    public static void init() {
        LIGHT_BRITTLE_CHARCOAL = register("light_brittle_charcoal", "Light Brittle Charcoal", 1, 2);
        DENSE_BRITTLE_CHARCOAL = register("dense_brittle_charcoal", "Dense Brittle Charcoal", 2, 3);
    }

    /** @param medium GregTech's result */
    public static BlockState of(WoodTier tier, BlockState medium) {
        return switch (tier) {
            case LIGHT -> LIGHT_BRITTLE_CHARCOAL.getDefaultState();
            case MEDIUM -> medium;
            case DENSE -> DENSE_BRITTLE_CHARCOAL.getDefaultState();
        };
    }

    private static BlockEntry<Block> register(String name, String lang, int min, int max) {
        return WF_MACHINES.block(name, Block::new)
                .properties(p -> p.strength(0.5f).explosionResistance(8.0f).sound(SoundType.STONE))
                .loot((table, block) -> table.add(block,
                        table.createSingleItemTable(Items.CHARCOAL, UniformGenerator.between(min, max))))
                .lang(lang)
                .blockstate(NonNullBiConsumer.noop())
                .tag(BlockTags.MINEABLE_WITH_SHOVEL)
                .item((block, properties) -> new BlockItem(block, properties) {

                    @Override
                    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip,
                                                TooltipFlag flag) {
                        super.appendHoverText(stack, context, tooltip, flag);
                        tooltip.add(Component.translatable("tile.gtceu.brittle_charcoal.tooltip.0"));
                        tooltip.add(Component.translatable("tile.gtceu.brittle_charcoal.tooltip.1"));
                    }
                })
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
    }
}
