package com.norwood.wfcore.gunworks;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import com.norwood.wfcore.common.data.WFGunAlloys;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.api.recipe.lookup.StagingRecipeDB;
import com.gregtechceu.gtceu.api.recipe.lookup.RecipeDB;
import com.gregtechceu.gtceu.api.recipe.chance.logic.ChanceLogic;
import com.gregtechceu.gtceu.api.recipe.content.Content;
import com.gregtechceu.gtceu.api.recipe.GTRecipeSerializer;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;
import com.mojang.serialization.JsonOps;
import com.gregtechceu.gtceu.common.data.GTMaterials;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.gregtechceu.gtceu.GTCEu;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.recipe.ItemRecipeCapability;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.part.MultiblockPartMachine;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.data.WFRecipeTypes;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class GunworksGameTest {

    private static final String ARENA = "powerline_arena_wide";
    private static final int JOB = 40;

    private record Kind(MachineEntry<MultiblockMachineDefinition> machine, String[][] slices, int column, Block casing, BlockPos monitor) {}

    private record Built(GunworksMachine machine, BlockPos power, BlockPos in, BlockPos out, Direction front) {

        void power(ServerLevel level) {
            if (machine.isFormed()) {
                var energy = GTCapabilityHelper.getEnergyContainer(level, power, front);
                energy.changeEnergy(energy.getEnergyCapacity() - energy.getEnergyStored());
            }
        }

        void put(ServerLevel level, int slot, ItemStack stack) {
            GTCapabilityHelper.getItemHandler(level, in, front).insertItem(slot, stack, false);
        }

        ItemStack made(ServerLevel level) {
            return GTCapabilityHelper.getItemHandler(level, out, front).getStackInSlot(0);
        }
    }

    private static Kind press() {
        return new Kind(WFMachines.STAMPING_PRESS, StampingPressMachine.SLICES, StampingPressMachine.COLUMN, WFBlocks.GALVANIZED_STEEL_CASING.get(),
                new BlockPos(StampingPressMachine.MONITOR_SIDE, StampingPressMachine.MONITOR_UP, StampingPressMachine.MONITOR_BACK));
    }

    private static Kind precision() {
        return new Kind(WFMachines.PRECISION_MILL, PrecisionMillMachine.SLICES, PrecisionMillMachine.COLUMN, WFBlocks.REINFORCED_STAINLESS_CASING.get(),
                new BlockPos(PrecisionMillMachine.MONITOR_SIDE, PrecisionMillMachine.MONITOR_UP, PrecisionMillMachine.MONITOR_BACK));
    }

    private static Kind table() {
        return new Kind(WFMachines.GUN_TABLE, GunTableMachine.SLICES, GunTableMachine.COLUMN, WFBlocks.REINFORCED_STAINLESS_CASING.get(),
                new BlockPos(GunTableMachine.MONITOR_SIDE, GunTableMachine.MONITOR_UP, GunTableMachine.MONITOR_BACK));
    }

    private static Kind ammo() {
        return new Kind(WFMachines.AMMO_PRESS, AmmoPressMachine.SLICES, AmmoPressMachine.COLUMN, WFBlocks.GALVANIZED_STEEL_CASING.get(),
                new BlockPos(AmmoPressMachine.MONITOR_SIDE, AmmoPressMachine.MONITOR_UP, AmmoPressMachine.MONITOR_BACK));
    }

    private static BlockState facing(Block block, Direction front) {
        BlockState state = block.defaultBlockState();
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, front) :
                state.setValue(BlockStateProperties.HORIZONTAL_FACING, front);
    }

    private static Built build(GameTestHelper helper, Kind kind, int height, Direction front) {
        ServerLevel level = helper.getLevel();
        BlockPos controller = helper.absolutePos(new BlockPos(8, height, 8));
        BlockPos[] hatches = new BlockPos[4];
        Block[] kinds = { GTMachines.ENERGY_INPUT_HATCH[GTValues.LV].getBlock(), GTMachines.ITEM_IMPORT_BUS[GTValues.LV].getBlock(),
                GTMachines.ITEM_EXPORT_BUS[GTValues.LV].getBlock(), GTMachines.AUTO_MAINTENANCE_HATCH.getBlock() };
        int hatch = 0;
        for (int back = 0; back < kind.slices.length; back++) {
            for (int y = 0; y < kind.slices[back].length; y++) {
                String row = kind.slices[back][y];
                for (int x = 0; x < row.length(); x++) {
                    BlockPos pos = controller.relative(front.getClockWise(), x - kind.column).above(y).relative(front.getOpposite(), back);
                    if (row.charAt(x) == 'N' && hatch < hatches.length) {
                        hatches[hatch] = pos;
                        level.setBlockAndUpdate(pos, facing(kinds[hatch++], front));
                        continue;
                    }
                    BlockState state = switch (row.charAt(x)) {
                        case 'N', 'B', 'W' -> kind.casing.defaultBlockState();
                        case 'T' -> GTBlocks.CASING_STEEL_SOLID.getDefaultState();
                        case 'F' -> BuiltInRegistries.BLOCK.get(GTCEu.id("steel_frame")).defaultBlockState();
                        case 'M' -> facing(WFMachines.MONITOR.getBlock(), front);
                        case 'S' -> facing(kind.machine.getBlock(), front);
                        default -> null;
                    };
                    if (state != null) {
                        level.setBlockAndUpdate(pos, state);
                    }
                }
            }
        }
        return new Built((GunworksMachine) level.getBlockEntity(controller), hatches[0], hatches[1], hatches[2], front);
    }

    @GameTest(template = ARENA, timeoutTicks = 200)
    public static void theyFormFacingEveryWay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Kind[] kinds = { press(), precision(), table(), ammo() };
        Built[] all = new Built[kinds.length * 2];
        for (int i = 0; i < all.length; i++) {
            all[i] = build(helper, kinds[i % kinds.length], 130 + 14 * i, Direction.from2DDataValue(i + i / kinds.length));
        }
        helper.succeedWhen(() -> {
            for (int i = 0; i < all.length; i++) {
                Built built = all[i];
                String what = built.machine.getDefinition().getName() + " " + built.front;
                helper.assertTrue(built.machine.isFormed(), what + " not formed");
                helper.assertTrue(built.machine.getHiddenBlocks().stream().noneMatch(at -> level.getBlockState(at).isAir()), what + " hides air");
                BlockPos at = kinds[i % kinds.length].monitor;
                helper.assertTrue(MetaMachine.getMachine(level, built.machine.cell(at.getX(), at.getY(), at.getZ())) instanceof MonitorMachine part &&
                        ((MultiblockPartMachine) part).getControllers().contains(built.machine), what + " monitor not linked");
            }
        });
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void thePressWorksWithoutACutter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Built built = build(helper, press(), 250, Direction.SOUTH);
        GTRecipe recipe = WFRecipeTypes.STAMPING_PRESS.get().recipeBuilder(WFCore.id("test_stamping")).inputItems(Items.IRON_INGOT)
                .notConsumable(DieIngredient.of(PowderShape.RING.key())).outputItems(Items.IRON_NUGGET, 2).EUt(GTValues.VA[GTValues.LV]).duration(JOB).build();
        helper.onEachTick(() -> built.power(level));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(built.machine.isFormed(), "not formed"))
                .thenExecuteAfter(5, () -> {
                    built.put(level, 0, new ItemStack(Items.IRON_INGOT, 2));
                    StampingPressMachine press = (StampingPressMachine) built.machine;
                    press.getRecipeLogic().checkMatchedRecipeAvailable(recipe);
                    helper.assertTrue(!press.getRecipeLogic().isWorking(), "presses without a die");
                    press.setDie(StampDieItem.of(PowderShape.GEAR.key()));
                    built.put(level, 1, StampDieItem.of(PowderShape.RING.key()));
                    press.getRecipeLogic().checkMatchedRecipeAvailable(recipe);
                    helper.assertTrue(!press.getRecipeLogic().isWorking(), "presses with a die from the bus");
                    press.setDie(StampDieItem.of(PowderShape.RING.key()));
                    press.getRecipeLogic().checkMatchedRecipeAvailable(recipe);
                    helper.assertTrue(press.getRecipeLogic().isWorking(), "does not press");
                    helper.assertTrue(((StampingPressMachine) built.machine).getQuality() == StampingPressMachine.QUALITY, "quality");
                })
                .thenWaitUntil(() -> helper.assertValueEqual(built.made(level).getCount(), 4, "parts made"))
                .thenSucceed();
    }

    private static GTRecipe pressing(PowderShape shape, Material powder, int eut) {
        return WFRecipeTypes.STAMPING_PRESS.get().recipeBuilder(WFCore.id("test_" + shape.id)).notConsumable(DieIngredient.of(shape.key()))
                .inputItems(ChemicalHelper.get(TagPrefix.dust.get(), powder, shape.dust)).outputItems(shape.compact(powder)).EUt(eut).duration(JOB).build();
    }

    /** Written to JSON and read back, as every datapack and script recipe is. */
    private static GTRecipe reloaded(ServerLevel level, GTRecipe recipe) {
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        GTRecipe read = GTRecipeSerializer.CODEC.codec().parse(ops, GTRecipeSerializer.CODEC.codec().encodeStart(ops, recipe).getOrThrow()).getOrThrow();
        read.setId(recipe.getId());
        return read;
    }

    /** Same powder, die decides; a distinct bus still sees the die slot; four pressings at once. */
    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void theDieChoosesTheShape(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Material bronze = GTMaterials.Bronze.get();
        Built built = build(helper, press(), 274, Direction.EAST);
        StagingRecipeDB staging = new StagingRecipeDB();
        RecipeDB recipes = new RecipeDB();
        for (PowderShape shape : PowderShape.values()) {
            if (shape.fits(bronze)) {
                helper.assertTrue(staging.add(reloaded(level, pressing(shape, bronze, 7))), shape + " collides");
            }
        }
        staging.populateDB(recipes);
        StampingPressMachine press = (StampingPressMachine) built.machine;
        helper.onEachTick(() -> built.power(level));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(press.isFormed(), "not formed"))
                .thenExecuteAfter(5, () -> {
                    helper.assertValueEqual(press.getPressings(pressing(PowderShape.RING, bronze, 7)), 4, "pressings");
                    helper.assertValueEqual(press.getPressings(pressing(PowderShape.RING, bronze, 30)), 1, "pressings at full power");
                    ((ItemBusPartMachine) MetaMachine.getMachine(level, built.in)).setDistinct(true);
                    built.put(level, 0, ChemicalHelper.get(TagPrefix.dust.get(), bronze, 4));
                    for (PowderShape shape : new PowderShape[] { PowderShape.GEAR, PowderShape.PLATE, PowderShape.RING }) {
                        press.setDie(StampDieItem.of(shape.key()));
                        GTRecipe found = recipes.find(press, recipe -> RecipeHelper.matchContents(press, recipe).isSuccess());
                        helper.assertTrue(found != null && found.getId().getPath().endsWith("test_" + shape.id), shape + " finds " + (found == null ? null : found.getId()));
                    }
                    press.getRecipeLogic().checkMatchedRecipeAvailable(pressing(PowderShape.RING, bronze, 7));
                    helper.assertTrue(press.getRecipeLogic().isWorking(), "does not press powder");
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(PowderShape.isCompact(built.made(level)), "no compacts: " + built.made(level));
                    helper.assertValueEqual(built.made(level).getCount(), 16, "rings");
                })
                .thenExecute(() -> helper.assertTrue(PowderShape.RING.key().equals(StampDieItem.shape(press.getDie())), "die used up"))
                .thenSucceed();
    }

    @GameTest(template = ARENA)
    public static void aBatchIsPartsOrSlumpedNeverBoth(GameTestHelper helper) {
        Material alloy = WFGunAlloys.TungstenHeavyAlloy.get();
        for (PowderShape shape : new PowderShape[] { PowderShape.BILLET, PowderShape.ROD, PowderShape.ROUND }) {
            helper.assertTrue(!shape.compact(alloy).isEmpty() && !shape.part(alloy).isEmpty(), "no " + shape);
        }
        ItemStack part = PowderShape.ROD.part(alloy), slumped = PowderShape.ROD.slumped(alloy);
        helper.assertTrue(!slumped.isEmpty(), "nothing slumped");
        List<Content> outcomes = List.of(new Content(RecipeHelper.makeSizedIngredient(part), 8500, 10000), new Content(RecipeHelper.makeSizedIngredient(slumped), 1500, 10000));
        Object2IntMap<Object> carried = new Object2IntOpenHashMap<>();
        int runs = 2000, good = 0;
        boolean failed = false;
        for (int i = 0; i < runs; i++) {
            List<Content> rolled = ChanceLogic.XOR.get().roll(ItemRecipeCapability.CAP, outcomes, carried, 1);
            helper.assertValueEqual(rolled.size(), 1, "outcomes of run " + i);
            boolean fails = !((SizedIngredient) rolled.get(0).content()).ingredient().test(part);
            helper.assertTrue(!(fails && failed), "slumps twice running at " + i);
            failed = fails;
            good += fails ? 0 : 1;
        }
        helper.assertTrue(Math.abs((float) good / runs - 0.85F) < 0.02F, "success " + (float) good / runs);
        helper.succeed();
    }

    @GameTest(template = ARENA, timeoutTicks = 400)
    public static void theTableRemembersWhatItMade(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Built built = build(helper, table(), 262, Direction.WEST);
        GTRecipe recipe = WFRecipeTypes.GUN_TABLE.get().recipeBuilder(WFCore.id("test_assembly")).inputItems(Items.IRON_INGOT, 2).inputItems(Items.STICK)
                .outputItems(Items.IRON_HOE).EUt(GTValues.VA[GTValues.LV]).duration(JOB).build();
        helper.onEachTick(() -> built.power(level));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(built.machine.isFormed(), "not formed"))
                .thenExecuteAfter(5, () -> {
                    built.put(level, 0, new ItemStack(Items.IRON_INGOT, 2));
                    built.put(level, 1, new ItemStack(Items.STICK));
                    built.machine.getRecipeLogic().checkMatchedRecipeAvailable(recipe);
                    helper.assertTrue(built.machine.getRecipeLogic().isWorking(), "does not assemble");
                })
                .thenWaitUntil(() -> helper.assertTrue(built.made(level).is(Items.IRON_HOE), "nothing made"))
                .thenExecuteAfter(3, () -> {
                    var saved = built.machine.saveWithoutMetadata(level.registryAccess());
                    helper.assertTrue(saved.toString().contains("minecraft:iron_hoe"), "forgets it: " + saved);
                })
                .thenSucceed();
    }

    @GameTest(template = ARENA)
    public static void theCradleCutsEveryPieceOnce(GameTestHelper helper) {
        int cutting = 0;
        for (int i = 0; i <= 1000; i++) {
            float job = i / 1000F;
            if (PrecisionCycle.isCutting(job)) {
                cutting++;
                helper.assertTrue(PrecisionCycle.door(job) == 0, "cuts with the door open at " + job);
                helper.assertTrue(PrecisionCycle.lift(job) < 1e-4, "cuts in the air at " + job);
            }
        }
        helper.assertTrue(cutting > 500, "hardly cuts: " + cutting);
        for (int piece = 0; piece < PrecisionCycle.PIECES; piece++) {
            helper.assertTrue(PrecisionCycle.cut(piece, 0) == 0 && PrecisionCycle.cut(piece, 1) == 1, "piece " + piece);
        }
        helper.assertTrue(PrecisionCycle.door(0) == 1 && PrecisionCycle.door(1) == 1, "door stays shut");
        float best = MillMachine.quality(PrecisionMillMachine.GRADE, 1, 0.75F, 0, 0), start = MillMachine.quality(PrecisionMillMachine.GRADE, 0, 0.6F, 0, 0);
        helper.assertTrue(Math.abs(best - 1) < 1e-4 && Math.abs(start - 0.6F) < 1e-4, "quality " + start + " .. " + best);
        helper.assertTrue(PartQuality.ofBuilt(new ItemStack(Items.STICK)) == 1, "no parts");
        helper.assertTrue(PartQuality.built(recipeOf(Items.IRON_HOE), List.of()).getOutputContents(ItemRecipeCapability.CAP).size() == 1, "output lost");
        helper.succeed();
    }

    private static GTRecipe recipeOf(Item made) {
        return WFRecipeTypes.GUN_TABLE.get().recipeBuilder(WFCore.id("test_plain")).inputItems(Items.STICK).outputItems(made).EUt(30).duration(JOB).build();
    }
}
