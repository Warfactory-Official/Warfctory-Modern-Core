package com.norwood.wfcore.power.steam_main;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.data.recipe.CustomTags;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.pipenet.ac.ACPipeBlock;
import com.norwood.wfcore.reactor.ReactorTuning;
import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

@EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class SteamMainContent {

    public static final ReactorTuning TUNING = ReactorTuning.create("steam_main");
    public static final ReactorTuning.Setting THROUGHPUT = TUNING.setting("throughput_mb_per_tick", 64_000);

    public static BlockEntry<SteamMainBlock> PIPE;
    public static BlockEntityEntry<SteamMainBlockEntity> PIPE_BE;

    private SteamMainContent() {}

    public static void init() {
        PIPE = WF_MACHINES.block("steam_main", SteamMainBlock::new)
                .lang("Steam Main")
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.dynamicShape().noOcclusion().forceSolidOn())
                .gtBlockstate(com.gregtechceu.gtceu.common.data.models.GTModels::createPipeBlockModel)
                .defaultLoot()
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .addLayer(() -> RenderType::cutoutMipped)
                .color(() -> ACPipeBlock::tintedColor)
                .item(SteamMainBlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
        PIPE_BE = WF_MACHINES.blockEntity("steam_main", SteamMainBlockEntity::new)
                .validBlocks(PIPE)
                .register();
    }

    public static void addRecipes(RecipeOutput provider) {
        GTRecipeTypes.ASSEMBLER_RECIPES.recipeBuilder(WFCore.id("steam_main"))
                .inputItems(TagPrefix.plate, GTMaterials.Steel, 2)
                .inputItems(TagPrefix.pipeNormalFluid, GTMaterials.Steel)
                .circuitMeta(9)
                .outputItems(PIPE.asStack(4))
                .duration(100)
                .EUt(GTValues.VA[GTValues.MV])
                .save(provider);
    }

    @SubscribeEvent
    static void capabilities(RegisterCapabilitiesEvent event) {
        PIPE.get().attachCapabilities(event);
    }
}
