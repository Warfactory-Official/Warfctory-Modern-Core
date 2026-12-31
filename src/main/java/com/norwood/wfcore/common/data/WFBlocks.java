package com.norwood.wfcore.common.data;

import net.minecraft.world.level.block.state.BlockBehaviour;
import com.tterrag.registrate.util.nullness.NonNullFunction;
import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.common.data.models.GTModels;
import com.gregtechceu.gtceu.data.recipe.CustomTags;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.material.MapColor;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.rack.RackBlocks;
import com.norwood.wfcore.common.block.BoltableCasingBlock;
import com.norwood.wfcore.common.block.DepositBlock;
import com.norwood.wfcore.common.block.GasVentBlock;
import com.norwood.wfcore.common.block.FoundryCastingBlock;
import com.norwood.wfcore.common.block.MiningChargeBlock;
import com.norwood.wfcore.common.machine.DepositBlockEntity;
import com.norwood.wfcore.common.machine.FoundryCastingBlockEntity;
import com.norwood.wfcore.common.machine.MiningChargeBlockEntity;
import com.gregtechceu.gtceu.api.block.PipeBlock;
import com.gregtechceu.gtceu.api.item.PipeBlockItem;
import com.gregtechceu.gtceu.common.blockentity.OpticalPipeBlockEntity;
import com.gregtechceu.gtceu.common.pipelike.optical.OpticalPipeType;

import com.norwood.wfcore.common.pipenet.ac.ACPipeBlock;
import com.norwood.wfcore.common.pipenet.ac.ACPipeBlockEntity;
import com.norwood.wfcore.common.pipenet.ac.ACPipeBlockItem;
import com.norwood.wfcore.common.pipenet.ac.ACPipeType;
import com.norwood.wfcore.common.pipenet.optical.CopperNetworkCableBlock;
import com.tterrag.registrate.providers.ProviderType;
import com.tterrag.registrate.util.entry.BlockEntityEntry;
import com.tterrag.registrate.util.entry.BlockEntry;
import com.tterrag.registrate.util.nullness.NonNullBiConsumer;

import static com.norwood.wfcore.WFCore.WF_MACHINES;

/**
 * WFCore casing blocks. Mirrors GTCEu's "one block per casing" convention (see GTBlocks).
 */
public class WFBlocks {

    public static BlockEntry<Block> SERVER_RACK_CASING;
    public static BlockEntry<Block> ALUMINIUM_SHEET_CASING;
    public static BlockEntry<BoltableCasingBlock> BOLTABLE_CASING;
    public static BlockEntry<BoltableCasingBlock> BOLTABLE_CASING_BOLTED;
    public static BlockEntry<Block> GALVANIZED_STEEL_CASING;
    public static BlockEntry<Block> REINFORCED_STAINLESS_CASING;
    /** Custom titanium turbine casing (CTM); stands in for {@code gtceu:titanium_turbine_casing} in WF factories. */
    public static BlockEntry<Block> MACHINE_CASING_TURBINE_TITANIUM;
    /** Connected-texture solar collector casing; forms the sunlit top cap of the Solar Blast Furnace. */
    public static BlockEntry<Block> SOLAR_PANEL_CASING;
    public static BlockEntry<Block> CONDENSED_CABLES;
    public static BlockEntry<Block> CONCRETE_BASE;
    public static BlockEntry<Block> ENAMEL_BASE;
    public static BlockEntry<Block> ENAMEL_PANEL;
    public static BlockEntry<Block> ENAMEL_LOUVRE;
    public static BlockEntry<Block> DRILL_HEAD;
    public static BlockEntry<DepositBlock> DEPOSIT;
    public static BlockEntry<GasVentBlock> GAS_VENT;
    public static BlockEntityEntry<DepositBlockEntity> DEPOSIT_BE;
    public static BlockEntry<MiningChargeBlock> MINING_CHARGE;
    public static BlockEntry<MiningChargeBlock> DEEP_MINING_CHARGE;
    public static BlockEntityEntry<MiningChargeBlockEntity> MINING_CHARGE_BE;
    public static BlockEntry<FoundryCastingBlock> FOUNDRY_BASIN;
    public static BlockEntry<FoundryCastingBlock> FOUNDRY_MOLD_CASTER;
    public static BlockEntityEntry<FoundryCastingBlockEntity> FOUNDRY_CASTING_BE;

    @SuppressWarnings({ "unchecked", "rawtypes" })
    public static final BlockEntry<ACPipeBlock>[] AC_PIPES = new BlockEntry[ACPipeType.VALUES.length];
    public static BlockEntityEntry<ACPipeBlockEntity> AC_PIPE_BE;

    /** MV copper computation/data cable — a cheap optical-fibre alternative sharing GregTech's optical net. */
    public static BlockEntry<CopperNetworkCableBlock> COPPER_NETWORK_CABLE;
    public static BlockEntityEntry<OpticalPipeBlockEntity> COPPER_NETWORK_CABLE_BE;

    // Fortification resistances calibrated vs superb-warfare grenade/RPG/mortar/missile: reinforced concrete+ survives
    // one infantry-portable explosive per block; sandbags, HESCO, ballistic glass = soft cover.
    public static BlockEntry<Block> SANDBAGS;
    public static BlockEntry<Block> HESCO_BASTION;
    public static BlockEntry<Block> BALLISTIC_GLASS;
    public static BlockEntry<Block> STANDARD_CONCRETE;
    public static BlockEntry<Block> REINFORCED_CONCRETE;
    public static BlockEntry<Block> HARDENED_STEEL;
    public static BlockEntry<Block> TUNGSTEN_PLATING;

    public static void init() {
        ALUMINIUM_SHEET_CASING = createCasingBlock("aluminium_sheet_casing",
                WFCore.id("block/casings/aluminium_sheet_casing"));
        GALVANIZED_STEEL_CASING = createCasingBlock("galvanized_steel_casing",
                WFCore.id("block/casings/galvanized_steel_casing"));
        REINFORCED_STAINLESS_CASING = createCasingBlock("reinforced_stainless_casing",
                WFCore.id("block/casings/reinforced_stainless_casing"));
        MACHINE_CASING_TURBINE_TITANIUM = createCasingBlock("machine_casing_turbine_titanium",
                WFCore.id("block/casings/machine_casing_turbine_titanium"));
        SOLAR_PANEL_CASING = createCasingBlock("solar_panel_casing",
                WFCore.id("block/casings/solar_panel_casing"));
        CONDENSED_CABLES = createCasingBlock("condensed_cables",
                WFCore.id("block/casings/condensed_cables"));
        ENAMEL_BASE = createEnamelBlock("enamel_base_casing", "base");
        ENAMEL_PANEL = createEnamelBlock("enamel_casing", "panel");
        ENAMEL_LOUVRE = createEnamelBlock("enamel_louvre_casing", "louvre");
        CONCRETE_BASE = createCasingBlock("concrete_base",
                WFCore.id("block/casings/concrete_base"));

        SERVER_RACK_CASING = createSidedArmorBlock("server_rack_casing", RackBlocks.Casing::new, Blocks.IRON_BLOCK, SoundType.METAL, 5.0F, 6.0F,
                WFCore.id("block/casings/server_rack/side"), WFCore.id("block/casings/server_rack/end"),
                WFCore.id("block/casings/server_rack/end"), CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH);

        // Drill head: the 'F' of the drilling-rig structure. Placeholder steel-casing art for now.
        DRILL_HEAD = createCasingBlock("drill_head",
                GTCEu.id("block/casings/solid/machine_casing_solid_steel"));

        // Bedrock-floor deposit block: unbreakable, drops nothing, drawn by its block-entity renderer.
        DEPOSIT = WF_MACHINES.block("deposit", DepositBlock::new)
                .initialProperties(() -> Blocks.BEDROCK)
                .properties(p -> p.strength(-1.0F, 3_600_000.0F)
                        .noLootTable()
                        .isValidSpawn((state, level, pos, ent) -> false))
                .exBlockstate(GTModels.cubeAllModel(ResourceLocation.fromNamespaceAndPath("minecraft", "block/bedrock")))
                .register();
        DEPOSIT_BE = WF_MACHINES.blockEntity("deposit", DepositBlockEntity::new)
                .validBlock(DEPOSIT)
                .register();

        GAS_VENT = WF_MACHINES.block("gas_vent", GasVentBlock::new)
                .initialProperties(() -> Blocks.BLACKSTONE)
                .properties(p -> p.noLootTable().lightLevel(s -> s.getValue(GasVentBlock.LIT) ? 12 : 0))
                .lang("Gas Vent")
                .blockstate(NonNullBiConsumer.noop())
                .tag(BlockTags.MINEABLE_WITH_PICKAXE)
                .register();

        // Demolition charge: cube blast (radius 3) that mines only natural blocks, fortune II on ores. Inert
        // to fire/flint and steel; only a detonator sets it off. Tier 1 breaks surface stone/dirt/ores.
        // Blockstate/models/item-model are hand-authored (top/side/bottom + armed variants), so datagen is
        // suppressed with noop and the JSON under resources/assets/wfcore drives rendering.
        MINING_CHARGE = WF_MACHINES.block("mining_charge", p -> new MiningChargeBlock(p, 3, 2, 1))
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.strength(0.8F).sound(SoundType.METAL)
                        .isValidSpawn((state, level, pos, ent) -> false))
                .lang("Mining Charge")
                .blockstate(NonNullBiConsumer.noop())
                .tag(BlockTags.MINEABLE_WITH_PICKAXE)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();

        // Tier 2 charge: also chews through the deepslate/tuff matrix (see deep_blast_breakable tag).
        DEEP_MINING_CHARGE = WF_MACHINES.block("deep_mining_charge", p -> new MiningChargeBlock(p, 3, 2, 2))
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.strength(0.8F).sound(SoundType.METAL)
                        .isValidSpawn((state, level, pos, ent) -> false))
                .lang("Deep Mining Charge")
                .blockstate(NonNullBiConsumer.noop())
                .tag(BlockTags.MINEABLE_WITH_PICKAXE)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();

        // Shared block entity for both charge tiers; stores the placer's UUID.
        MINING_CHARGE_BE = WF_MACHINES.blockEntity("mining_charge", MiningChargeBlockEntity::new)
                .validBlocks(MINING_CHARGE, DEEP_MINING_CHARGE)
                .register();

        // HBM-ported foundry casting: slot a mold in, pipe molten metal (GT material fluids) in, take the
        // casting out. Basin = large size-1 molds (OBJ model), mold caster = small size-0 molds (elements
        // model); blockstate/model JSON is hand-authored under resources/assets/wfcore, so datagen is nooped.
        FOUNDRY_BASIN = WF_MACHINES
                .block("foundry_basin", p -> new FoundryCastingBlock(p, FoundryMolds.SIZE_BASIN,
                        Block.box(0, 0, 0, 16, 14, 16)))
                .initialProperties(() -> Blocks.BRICKS)
                .properties(p -> p.strength(2.5F).sound(SoundType.STONE).noOcclusion()
                        .isValidSpawn((state, level, pos, ent) -> false))
                .lang("Foundry Casting Basin")
                .blockstate(NonNullBiConsumer.noop())
                .tag(BlockTags.MINEABLE_WITH_PICKAXE)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
        FOUNDRY_MOLD_CASTER = WF_MACHINES
                .block("foundry_mold_caster", p -> new FoundryCastingBlock(p, FoundryMolds.SIZE_CASTER,
                        Block.box(0, 0, 0, 16, 6, 16)))
                .initialProperties(() -> Blocks.BRICKS)
                .properties(p -> p.strength(2.5F).sound(SoundType.STONE).noOcclusion()
                        .isValidSpawn((state, level, pos, ent) -> false))
                .lang("Foundry Mold Caster")
                .blockstate(NonNullBiConsumer.noop())
                .tag(BlockTags.MINEABLE_WITH_PICKAXE)
                .item(BlockItem::new)
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
        // One BE type serves both blocks; each reads its mold size from the owning FoundryCastingBlock.
        FOUNDRY_CASTING_BE = WF_MACHINES.blockEntity("foundry_casting", FoundryCastingBlockEntity::new)
                .validBlocks(FOUNDRY_BASIN, FOUNDRY_MOLD_CASTER)
                .register();

        for (int i = 0; i < ACPipeType.VALUES.length; i++) {
            registerACPipe(i);
        }
        AC_PIPE_BE = WF_MACHINES.blockEntity("ac_pipe", ACPipeBlockEntity::new)
                .onRegister(ACPipeBlockEntity::onBlockEntityRegister)
                .validBlocks(AC_PIPES)
                .register();

        registerCopperNetworkCable();
        // Reuses GregTech's own OpticalPipeBlockEntity, so it shares the LevelOpticalPipeNet (see the block javadoc).
        COPPER_NETWORK_CABLE_BE = WF_MACHINES.blockEntity("copper_network_cable", OpticalPipeBlockEntity::new)
                .validBlocks(COPPER_NETWORK_CABLE)
                .register();

        SANDBAGS = createArmorBlock("sandbags", Blocks.SAND, SoundType.SAND, 0.5F, 9.0F,
                ResourceLocation.fromNamespaceAndPath("wfcore", "block/sandbags"), BlockTags.MINEABLE_WITH_SHOVEL);
        HESCO_BASTION = createSidedArmorBlock("hesco_bastion", Blocks.GRAVEL, SoundType.GRAVEL, 1.0F, 17.0F,
                WFCore.id("block/hesco_barrier_side"), WFCore.id("block/hesco_barrier_bottom"),
                WFCore.id("block/hesco_barrier_top"), BlockTags.MINEABLE_WITH_SHOVEL);
        // World model uses the "_ctm" variant sheet (Fusion picks one of its 4 tiles per position to break up
        // tiling on large walls -- see the .png.mcmeta next to each texture); the item icon uses the plain
        // single texture so the inventory/hand render isn't tied to a world position. Fusion is an optional
        // client-side dependency (mods.toml) -- without it, the world model just shows tile (0,0) statically.
        BALLISTIC_GLASS = createCtmArmorBlock("ballistic_glass", Blocks.GLASS, SoundType.GLASS, 3.0F, 7.0F,
                WFCore.id("block/reinforced_glass"), WFCore.id("block/reinforced_glass_ctm"),
                BlockTags.MINEABLE_WITH_PICKAXE);
        STANDARD_CONCRETE = createArmorBlock("standard_concrete", Blocks.LIGHT_GRAY_CONCRETE, SoundType.STONE, 2.0F,
                22.0F, ResourceLocation.fromNamespaceAndPath("minecraft", "block/light_gray_concrete"),
                BlockTags.MINEABLE_WITH_PICKAXE);
        REINFORCED_CONCRETE = createCtmArmorBlock("reinforced_concrete", Blocks.POLISHED_DEEPSLATE,
                SoundType.DEEPSLATE, 6.0F, 46.0F, WFCore.id("block/reinforced_concrete"),
                WFCore.id("block/reinforced_concrete_ctm"), BlockTags.MINEABLE_WITH_PICKAXE);
        // Placeholder art reusing GTCEu's steel/tungstensteel casing textures until this mod has its own.
        HARDENED_STEEL = createArmorBlock("hardened_steel", Blocks.IRON_BLOCK, SoundType.METAL, 10.0F, 75.0F,
                GTCEu.id("block/casings/solid/machine_casing_solid_steel"),
                CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH);
        TUNGSTEN_PLATING = createArmorBlock("tungsten_plating", Blocks.IRON_BLOCK, SoundType.METAL, 20.0F, 130.0F,
                GTCEu.id("block/casings/solid/machine_casing_robust_tungstensteel"),
                CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH);

        // Bolted and unbolted are separate blocks (post-flattening) so each has its own item and shows in the
        // creative menu. The bolt gun swaps one for the other via the data-driven BoltGunConversions map.
        BOLTABLE_CASING = WF_MACHINES
                .block("boltable_casing", BoltableCasingBlock::new)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.isValidSpawn((state, level, pos, ent) -> false))
                .addLayer(() -> RenderType::solid)
                .blockstate((ctx, prov) -> prov.simpleBlock(ctx.get(),
                        prov.models().cubeAll("boltable_casing", WFCore.id("block/casings/boltable_casing"))))
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .build()
                .register();

        BOLTABLE_CASING_BOLTED = WF_MACHINES
                .block("boltable_casing_bolted", BoltableCasingBlock::new)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.isValidSpawn((state, level, pos, ent) -> false))
                .addLayer(() -> RenderType::solid)
                .blockstate((ctx, prov) -> prov.simpleBlock(ctx.get(),
                        prov.models().cubeAll("boltable_casing_bolted",
                                WFCore.id("block/casings/boltable_casing_bolted"))))
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .build()
                .register();
    }

    @SuppressWarnings("unchecked")
    private static void registerCopperNetworkCable() {
        COPPER_NETWORK_CABLE = (BlockEntry<CopperNetworkCableBlock>) (BlockEntry<?>) WF_MACHINES
                .block("copper_network_cable", p -> new CopperNetworkCableBlock(p, OpticalPipeType.NORMAL))
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.dynamicShape().noOcclusion().forceSolidOn())
                .gtBlockstate(GTModels::createPipeBlockModel)
                .defaultLoot()
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WIRE_CUTTER)
                .addLayer(() -> RenderType::cutoutMipped)
                .item((block, props) -> new PipeBlockItem((PipeBlock) block, props))
                .model(NonNullBiConsumer.noop())
                .build()
                .register();
    }

    @SuppressWarnings("unchecked")
    private static void registerACPipe(int index) {
        ACPipeType type = ACPipeType.VALUES[index];
        AC_PIPES[index] = (BlockEntry<ACPipeBlock>) (BlockEntry<?>) WF_MACHINES
                .block("%s_ac_pipe".formatted(type.getSerializedName()), p -> new ACPipeBlock(p, type))
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.dynamicShape().noOcclusion().forceSolidOn())
                .gtBlockstate(GTModels::createPipeBlockModel)
                .defaultLoot()
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WIRE_CUTTER)
                .addLayer(() -> RenderType::cutoutMipped)
                .addLayer(() -> RenderType::translucent)
                .color(() -> ACPipeBlock::tintedColor)
                .item(ACPipeBlockItem::new)
                .model(NonNullBiConsumer.noop())
                .color(() -> ACPipeBlockItem::tintColor)
                .build()
                .register();
    }

    /** A solid fortification block with its own hardness and blast resistance (see {@code strength(F, F)}). */
    private static BlockEntry<Block> createArmorBlock(String name, Block base, SoundType sound, float hardness,
                                                      float resistance, ResourceLocation texture,
                                                      TagKey<Block> tool) {
        return WF_MACHINES.block(name, Block::new)
                .initialProperties(() -> base)
                .properties(p -> p.strength(hardness, resistance).sound(sound)
                        .isValidSpawn((state, level, pos, ent) -> false))
                .addLayer(() -> RenderType::solid)
                .exBlockstate(GTModels.cubeAllModel(texture))
                .tag(tool)
                .item(BlockItem::new)
                .build()
                .register();
    }

    /**
     * Like {@link #createArmorBlock}, but the placed block and its item icon use different textures: the
     * world model reads {@code worldTexture} (a Fusion "random" connected-texture sheet, see the matching
     * {@code .png.mcmeta}), while the item model reads {@code itemTexture} (the plain single-tile texture),
     * since a random per-position tile pick has no meaningful "position" for an inventory/hand icon.
     */
    private static BlockEntry<Block> createCtmArmorBlock(String name, Block base, SoundType sound, float hardness,
                                                          float resistance, ResourceLocation itemTexture,
                                                          ResourceLocation worldTexture, TagKey<Block> tool) {
        return WF_MACHINES.block(name, Block::new)
                .initialProperties(() -> base)
                .properties(p -> p.strength(hardness, resistance).sound(sound)
                        .isValidSpawn((state, level, pos, ent) -> false))
                .addLayer(() -> RenderType::solid)
                .exBlockstate(GTModels.cubeAllModel(worldTexture))
                .tag(tool)
                .item(BlockItem::new)
                .model((ctx, prov) -> prov.cubeAll(ctx.getName(), itemTexture))
                .build()
                .register();
    }

    private static BlockEntry<Block> createSidedArmorBlock(String name, Block base, SoundType sound, float hardness,
                                                           float resistance, ResourceLocation side,
                                                           ResourceLocation bottom, ResourceLocation top,
                                                           TagKey<Block> tool) {
        return createSidedArmorBlock(name, Block::new, base, sound, hardness, resistance, side, bottom, top, tool);
    }

    private static BlockEntry<Block> createSidedArmorBlock(String name, NonNullFunction<BlockBehaviour.Properties, Block> factory,
                                                           Block base, SoundType sound, float hardness,
                                                           float resistance, ResourceLocation side,
                                                           ResourceLocation bottom, ResourceLocation top,
                                                           TagKey<Block> tool) {
        return WF_MACHINES.block(name, factory)
                .initialProperties(() -> base)
                .properties(p -> p.strength(hardness, resistance).sound(sound)
                        .isValidSpawn((state, level, pos, ent) -> false))
                .addLayer(() -> RenderType::solid)
                .exBlockstate((ctx, prov) -> prov.simpleBlock(ctx.getEntry(),
                        prov.models().cubeBottomTop(ctx.getName(), side, bottom, top)))
                .tag(tool)
                .item(BlockItem::new)
                .build()
                .register();
    }

    private static BlockEntry<Block> createEnamelBlock(String name, String side) {
        ResourceLocation lid = WFCore.id("block/casings/enamel/top");
        return createSidedArmorBlock(name, Blocks.IRON_BLOCK, SoundType.METAL, 5.0F, 6.0F, WFCore.id("block/casings/enamel/" + side), lid, lid,
                CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH);
    }

    private static BlockEntry<Block> createCasingBlock(String name, ResourceLocation texture) {
        return WF_MACHINES.block(name, Block::new)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> p.isValidSpawn((state, level, pos, ent) -> false))
                .addLayer(() -> RenderType::solid)
                .exBlockstate(GTModels.cubeAllModel(texture))
                .tag(CustomTags.MINEABLE_WITH_CONFIG_VALID_PICKAXE_WRENCH)
                .item(BlockItem::new)
                .build()
                .register();
    }
}
