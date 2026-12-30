package com.norwood.wfcore.screen;

import com.gregtechceu.gtceu.api.data.chemical.material.stack.MaterialEntry;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.data.recipe.CustomTags;
import com.gregtechceu.gtceu.data.recipe.VanillaRecipeHelper;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import com.norwood.wfcore.WFCore;
import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.entry.RegistryEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

public final class ScreenContent {

    public static BlockEntry<ControlScreenBlock> SCREEN;
    public static BlockEntityEntry<ControlScreenBlockEntity> SCREEN_BE;
    public static ItemEntry<UsbStickItem> STICK;
    public static RegistryEntry<DataComponentType<?>, DataComponentType<ScreenLink>> LINK;

    private ScreenContent() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> ScreenFeed.clear());
        LINK = WF_MACHINES.simple("screen_link", Registries.DATA_COMPONENT_TYPE,
                () -> DataComponentType.<ScreenLink>builder().persistent(ScreenLink.CODEC)
                        .networkSynchronized(ScreenLink.STREAM_CODEC).build());
        STICK = WF_MACHINES.item("usb_stick", UsbStickItem::new)
                .lang("USB Stick")
                .properties(p -> p.stacksTo(1))
                .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/usb_stick")))
                .register();
        SCREEN = WF_MACHINES.block("control_screen", ControlScreenBlock::new)
                .lang("Control Screen")
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.strength(3, 6).sound(SoundType.METAL).noOcclusion().lightLevel(state -> 4)
                        .isValidSpawn((state, level, pos, entity) -> false))
                .blockstate(NonNullBiConsumer.noop())
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
        SCREEN_BE = WF_MACHINES.blockEntity("control_screen", ControlScreenBlockEntity::new).validBlock(SCREEN).register();
    }

    public static void addRecipes(RecipeOutput provider) {
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("control_screen"), SCREEN.asStack(4), "GGG", "SCS", "PPP",
                'G', Items.GLASS_PANE, 'S', GTItems.COVER_SCREEN, 'C', CustomTags.LV_CIRCUITS,
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel));
        VanillaRecipeHelper.addShapedRecipe(provider, WFCore.id("usb_stick"), STICK.asStack(), "P", "C", "W",
                'P', new MaterialEntry(TagPrefix.plate, GTMaterials.Steel), 'C', CustomTags.LV_CIRCUITS,
                'W', new MaterialEntry(TagPrefix.wireGtSingle, GTMaterials.Copper));
    }
}
