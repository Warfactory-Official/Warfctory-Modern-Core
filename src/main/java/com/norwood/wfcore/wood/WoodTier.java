package com.norwood.wfcore.wood;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

import java.util.function.Predicate;

/** Wood density class from the {@code wflib} tags; untagged wood is medium. */
public enum WoodTier {

    LIGHT(14),
    MEDIUM(17),
    DENSE(20);

    private static final ResourceLocation LIGHT_LOGS = ResourceLocation.fromNamespaceAndPath("wflib", "light_logs");
    private static final ResourceLocation DENSE_LOGS = ResourceLocation.fromNamespaceAndPath("wflib", "dense_logs");

    public static final TagKey<Block> LIGHT_BLOCKS = TagKey.create(Registries.BLOCK, LIGHT_LOGS);
    public static final TagKey<Block> DENSE_BLOCKS = TagKey.create(Registries.BLOCK, DENSE_LOGS);
    public static final TagKey<Item> LIGHT_ITEMS = TagKey.create(Registries.ITEM, LIGHT_LOGS);
    public static final TagKey<Item> DENSE_ITEMS = TagKey.create(Registries.ITEM, DENSE_LOGS);

    /** Pyrolyse oven charcoal per 16 logs. */
    public final int charcoal;

    WoodTier(int charcoal) {
        this.charcoal = charcoal;
    }

    /** @param tagged block tag membership of the log, usually {@code state::is} */
    public static WoodTier of(Predicate<TagKey<Block>> tagged) {
        if (tagged.test(LIGHT_BLOCKS)) return LIGHT;
        return tagged.test(DENSE_BLOCKS) ? DENSE : MEDIUM;
    }
}
