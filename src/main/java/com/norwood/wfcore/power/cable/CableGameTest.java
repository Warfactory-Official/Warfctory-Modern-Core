package com.norwood.wfcore.power.cable;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.PropertyKey;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.WireProperties;
import com.gregtechceu.gtceu.common.block.CableBlock;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.common.pipelike.cable.Insulation;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.reactor.ReactorTestRig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class CableGameTest {

    private static final Map<Insulation, Integer> MULTIPLIER = Map.of(Insulation.CABLE_SINGLE, 0,
            Insulation.CABLE_DOUBLE, 0, Insulation.CABLE_QUADRUPLE, 1, Insulation.CABLE_OCTAL, 2,
            Insulation.CABLE_HEX, 3);

    private static CableBlock cable(String id) {
        return (CableBlock) block("gtceu", id);
    }

    private static Block block(String namespace, String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.fromNamespaceAndPath(namespace, id)).orElseThrow();
    }

    @GameTest(template = ReactorTestRig.ARENA)
    public static void cableLossBySizeAndTier(GameTestHelper h) {
        int changed = 0, kept = 0;
        for (var entry : GTMaterialBlocks.CABLE_BLOCKS.values()) {
            CableBlock cable = entry.get();
            WireProperties base = cable.material.getProperty(PropertyKey.WIRE);
            WireProperties props = cable.createProperties(cable.defaultBlockState(), null);
            Insulation insulation = cable.pipeType;
            boolean affected = insulation.isCable() && !base.isSuperconductor()
                    && GTUtil.getTierByVoltage(base.getVoltage()) <= GTValues.MV;
            int expected;
            if (affected) {
                expected = base.getLossPerBlock() * MULTIPLIER.get(insulation);
                changed++;
            } else {
                expected = !base.isSuperconductor() && base.getLossPerBlock() == 0
                        ? (int) (0.75 * insulation.lossMultiplier)
                        : base.getLossPerBlock() * insulation.lossMultiplier;
                kept++;
            }
            String name = BuiltInRegistries.BLOCK.getKey(cable).toString();
            h.assertTrue(props.getLossPerBlock() == expected, name + " loss " + props.getLossPerBlock() + " != " + expected);
            h.assertTrue(props.getAmperage() == base.getAmperage() * insulation.amperage, name + " amperage");
            h.assertTrue(props.getVoltage() == base.getVoltage(), name + " voltage");
        }
        h.assertTrue(changed > 0 && kept > 0, "changed " + changed + " kept " + kept);
        h.assertTrue(loss(cable("tin_hex_cable")) == 3, "LV 16x tin");
        h.assertTrue(loss(cable("tin_single_wire")) > 0, "bare LV wire keeps loss");
        h.assertTrue(loss(cable("gold_single_cable")) > 0, "HV cable keeps loss");
        h.succeed();
    }

    private static int loss(CableBlock cable) {
        return cable.createProperties(cable.defaultBlockState(), null).getLossPerBlock();
    }

    @GameTest(template = ReactorTestRig.ARENA)
    public static void cableTooltipShowsTheSameLoss(GameTestHelper h) {
        List<Component> tooltip = new ArrayList<>();
        CableBlock cable = cable("tin_hex_cable");
        cable.appendHoverText(new ItemStack(cable), Item.TooltipContext.of(h.getLevel()), tooltip, TooltipFlag.NORMAL);
        for (Component line : tooltip) {
            if (line.getContents() instanceof TranslatableContents t && t.getKey().equals("gtceu.cable.loss_per_block")) {
                h.assertTrue(t.getArgs()[0].toString().equals("3"), "tooltip loss " + t.getArgs()[0]);
                h.succeed();
                return;
            }
        }
        h.fail("no loss line");
    }

    private static final int BLOCKS = 6;

    /** {@code BLOCKS} cables west -> east, then an LV furnace; returns the furnace. */
    private static BlockPos run(GameTestHelper h, int z, String id) {
        for (int x = 1; x <= BLOCKS; x++) {
            BlockPos rel = new BlockPos(x, 1, z);
            h.setBlock(rel, block("gtceu", id));
            PipeBlockEntity<?, ?> pipe = (PipeBlockEntity<?, ?>) h.getLevel().getBlockEntity(h.absolutePos(rel));
            pipe.setConnection(Direction.WEST, true, false);
            pipe.setConnection(Direction.EAST, true, false);
        }
        BlockPos sink = new BlockPos(BLOCKS + 1, 1, z);
        h.setBlock(sink, block("gtceu", "lv_electric_furnace"));
        return h.absolutePos(sink);
    }

    private static IEnergyContainer energy(GameTestHelper h, BlockPos abs) {
        IEnergyContainer c = GTCapabilityHelper.getEnergyContainer(h.getLevel(), abs, Direction.WEST);
        if (c == null) throw new IllegalStateException("no energy container at " + abs);
        return c;
    }

    private static void deliver(GameTestHelper h, int z, BlockPos sink, long expected) {
        long amps = energy(h, h.absolutePos(new BlockPos(1, 1, z)))
                .acceptEnergyFromNetwork(Direction.WEST, GTValues.V[GTValues.LV], 1);
        long stored = energy(h, sink).getEnergyStored();
        h.assertTrue(amps == 1, "amps " + amps + " at z " + z);
        h.assertTrue(stored == expected, "furnace at z " + z + " stored " + stored + " != " + expected);
    }

    @GameTest(template = ReactorTestRig.ARENA)
    public static void energyArrivesWithTheLossOfTheSize(GameTestHelper h) {
        BlockPos thin = run(h, 1, "tin_single_cable");
        BlockPos thick = run(h, 4, "tin_hex_cable");
        h.runAfterDelay(2, () -> {
            deliver(h, 1, thin, 32);
            deliver(h, 4, thick, 32 - 3 * BLOCKS);
            h.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA)
    public static void everyAcPartHasAnUnambiguousRecipe(GameTestHelper h) {
        List<String> parts = new ArrayList<>(List.of("large_transformer", "aluminium_sheet_casing", "ac_input_hatch",
                "ac_output_hatch", "insulator_porcelain", "insulator_glass", "insulator_composite", "shield_wire",
                "surge_arrester"));
        for (String size : new String[] { "single", "double", "quadruple", "octal", "hex" }) {
            parts.add(size + "_ac_pipe");
        }
        for (String conductor : new String[] { "galvanized_steel", "acsr", "aaac", "invar_core", "accc" }) {
            parts.add("ac_conductor_" + conductor);
        }
        RecipeManager recipes = h.getLevel().getRecipeManager();
        for (String part : parts) {
            Item item = BuiltInRegistries.ITEM.getOptional(WFCore.id(part)).orElseThrow();
            List<RecipeHolder<CraftingRecipe>> made = recipes.getAllRecipesFor(RecipeType.CRAFTING).stream()
                    .filter(r -> r.value().getResultItem(h.getLevel().registryAccess()).is(item))
                    .toList();
            h.assertTrue(!made.isEmpty(), "no recipe for " + part);
            for (RecipeHolder<CraftingRecipe> holder : made) {
                var matches = recipes.getRecipesFor(RecipeType.CRAFTING, grid(holder.value()), h.getLevel());
                h.assertTrue(!matches.isEmpty(), holder.id() + " does not match its own ingredients");
                for (var match : matches) {
                    h.assertTrue(match.value().getResultItem(h.getLevel().registryAccess()).is(item),
                            holder.id() + " conflicts with " + match.id());
                }
            }
        }
        h.succeed();
    }

    private static CraftingInput grid(CraftingRecipe recipe) {
        int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        int height = recipe instanceof ShapedRecipe shaped ? shaped.getHeight() : 3;
        List<ItemStack> stacks = new ArrayList<>(Collections.nCopies(width * height, ItemStack.EMPTY));
        List<Ingredient> ingredients = recipe.getIngredients();
        for (int i = 0; i < ingredients.size(); i++) {
            if (!ingredients.get(i).isEmpty()) stacks.set(i, ingredients.get(i).getItems()[0]);
        }
        return CraftingInput.of(width, height, stacks);
    }
}
