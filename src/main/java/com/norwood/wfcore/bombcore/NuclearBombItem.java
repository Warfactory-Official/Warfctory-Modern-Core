package com.norwood.wfcore.bombcore;

import java.util.List;
import java.util.Map;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

/** Finished bomb; the casing's own item stays the block's item. */
public class NuclearBombItem extends BlockItem {

    public NuclearBombItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public void registerBlocks(Map<Block, Item> map, Item item) {}

    @Override
    public void removeFromBlockToItemMap(Map<Block, Item> map, Item item) {}

    @Override
    public String getDescriptionId() {
        return getOrCreateDescriptionId();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        BombCoreItem.decay(stack, context, tooltip);
    }
}
