package com.norwood.wfcore.reactor;

import com.norwood.wfcore.power.engine.EngineControls;
import com.norwood.wfcore.power.heat.StirlingControls;
import com.norwood.wfcore.power.turbine.RotorControls;
import com.gregtechceu.gtceu.common.data.models.GTModels;
import com.gregtechceu.gtceu.data.recipe.CustomTags;

import net.minecraft.data.recipes.RecipeOutput;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.crane.CraneContent;
import com.norwood.wfcore.reactor.screens.ReactorPages;
import com.norwood.wfcore.reactor.pile.PileContent;
import com.norwood.wfcore.reactor.pile.PileControls;
import com.norwood.wfcore.reactor.pwr.PwrContent;
import com.norwood.wfcore.reactor.rbmk.RbmkContent;
import com.norwood.wfcore.reactor.research.ResearchReactorContent;
import com.norwood.wfcore.reactor.research.ResearchReactorControls;
import com.norwood.wfcore.reactor.watz.WatzContent;
import com.norwood.wfcore.reactor.zirnox.ZirnoxContent;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.entry.ItemEntry;
import com.tterrag.registrate.util.nullness.NonNullFunction;
import com.wf.wflib.hazard.api.HazardData;
import com.wf.wflib.carry.api.Carry;
import com.wf.wflib.hazard.api.HazardRules;
import com.wf.wflib.hazard.api.Hazards;

import static com.norwood.wfcore.WFCore.WF_MACHINES;
import java.util.ArrayList;
import java.util.List;

public final class ReactorContent {

    /** Numbers all reactors share. */
    public static final ReactorTuning COMMON = ReactorTuning.create("common");
    static final ReactorTuning.Setting CORIUM_DOSE = COMMON.setting("corium_item_rad_per_second", 150);
    static final ReactorTuning.Setting CORIUM_EMISSION = COMMON.setting("corium_rad_per_second", 40);
    static final ReactorTuning.Setting CORIUM_SATURATION = COMMON.setting("corium_max_rad", 2_000);
    static final ReactorTuning.Setting FAULT_INTERVAL = COMMON.setting("ticks_per_maintenance_fault", 48_000);
    static final ReactorTuning.Setting PROBLEM_COOLING_LOSS = COMMON.setting("cooling_loss_per_problem", 0.1);

    public static BlockEntry<CoriumBlock> CORIUM;

    /** Everything {@link #rod} made. */
    public static final List<ItemEntry<?>> RODS = new ArrayList<>();

    private ReactorContent() {}

    public static void init() {
        ReactorFuelState.init();
        CORIUM = WF_MACHINES.block("corium", CoriumBlock::new)
                .lang("Corium")
                .initialProperties(() -> Blocks.OBSIDIAN)
                .properties(p -> p.strength(30, 60).lightLevel(s -> s.getValue(CoriumBlock.HEAT) * 2))
                .exBlockstate(GTModels.cubeAllModel(WFCore.id("block/reactor/corium")))
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .build()
                .register();
        PileContent.init();
        ZirnoxContent.init();
        RbmkContent.init();
        RodControls.registerCommon();
        ScramControls.registerCommon();
        PileControls.registerCommon();
        ResearchReactorControls.registerCommon();
        EngineControls.registerCommon();
        RotorControls.registerCommon();
        StirlingControls.registerCommon();
        PwrContent.init();
        WatzContent.init();
        ResearchReactorContent.init();
        CraneContent.init();
        ReactorPages.init();
        MaterialRadiation.init();
    }

    public static void addRecipes(RecipeOutput provider) {
        SteamGrade.addRecipes(provider);
        PileContent.addRecipes(provider);
        ZirnoxContent.addRecipes(provider);
        RbmkContent.addRecipes(provider);
        PwrContent.addRecipes(provider);
        WatzContent.addRecipes(provider);
        ResearchReactorContent.addRecipes(provider);
        CraneContent.addRecipes(provider);
    }

    /** Runs at common setup, once items exist. */
    public static void commonSetup() {
        ReactorTuning.apply();
        radioactive(CORIUM.asItem(), CORIUM_DOSE.get());
        MaterialRadiation.commonSetup();
        PileContent.commonSetup();
        ZirnoxContent.commonSetup();
        RbmkContent.commonSetup();
        PwrContent.commonSetup();
        WatzContent.commonSetup();
        ResearchReactorContent.commonSetup();
    }

    /** A plain full-cube casing with {@code textures/block/reactor/<path>.png}. */
    public static BlockEntry<Block> casing(String id, String lang, String path) {
        return casing(id, lang, path, Block::new);
    }

    public static <T extends Block> BlockEntry<T> casing(String id, String lang, String path,
                                                         NonNullFunction<Block.Properties, T> factory) {
        return WF_MACHINES.block(id, factory)
                .lang(lang)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.strength(5, 6).sound(SoundType.METAL)
                        .isValidSpawn((state, getter, pos, entity) -> false))
                .exBlockstate(GTModels.cubeAllModel(WFCore.id("block/reactor/" + path)))
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .build()
                .register();
    }

    /** An item with {@code textures/item/reactor/<id>.png}. */
    public static <T extends Item> ItemEntry<T> item(String id, String lang, NonNullFunction<Item.Properties, T> factory) {
        return WF_MACHINES.item(id, factory)
                .lang(lang)
                .model((ctx, prov) -> prov.generated(ctx, WFCore.id("item/reactor/" + id)))
                .register();
    }

    /** As {@link #rod}, but an ordinary item: goes in the inventory. */
    public static <T extends Item> ItemEntry<T> solid(String mesh, String id, String lang, NonNullFunction<Item.Properties, T> factory) {
        return WF_MACHINES.item(id, factory)
                .lang(lang)
                .model((ctx, prov) -> prov.withExistingParent(ctx.getName(), WFCore.id("item/" + mesh))
                        .texture("rod", WFCore.id("item/reactor/" + mesh + "/" + id))
                        .texture("particle", WFCore.id("item/reactor/" + id)))
                .register();
    }

    /**
     * An item with the model {@code item/<mesh>} in {@code textures/item/reactor/<mesh>/<id>.png}; screens draw
     * {@code textures/item/reactor/<id>.png}.
     */
    public static <T extends Item> ItemEntry<T> rod(String mesh, String id, String lang, NonNullFunction<Item.Properties, T> factory) {
        ItemEntry<T> rod = WF_MACHINES.item(id, factory)
                .lang(lang)
                .model((ctx, prov) -> prov.withExistingParent(ctx.getName(), WFCore.id("item/" + mesh))
                        .texture("rod", WFCore.id("item/reactor/" + mesh + "/" + id))
                        .texture("particle", WFCore.id("item/reactor/" + id)))
                .tag(Carry.CARRY_ONLY, ItemTags.create(WFCore.id(mesh)))
                .register();
        RODS.add(rod);
        return rod;
    }

    /** Irradiates whoever carries {@code item}, RAD/s. */
    public static void radioactive(Item item, double radPerSecond) {
        HazardRules.register(item, new HazardData().addEntry(Hazards.RADIATION, radPerSecond));
    }
}
