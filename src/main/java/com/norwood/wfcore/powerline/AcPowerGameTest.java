package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.common.block.CableBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.machine.ACHatchPartMachine;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class AcPowerGameTest {

    static final String ARENA = "powerline_arena";
    static final String WIDE = "powerline_arena_wide";

    static ACHatchPartMachine hatch(GameTestHelper h, int x, int y, int z, boolean output, Direction front) {
        BlockPos rel = new BlockPos(x, y, z);
        h.setBlock(rel, (output ? WFMachines.AC_OUTPUT_HATCH : WFMachines.AC_INPUT_HATCH).getBlock());
        MetaMachine m = MetaMachine.getMachine(h.getLevel(), h.absolutePos(rel));
        m.setFrontFacing(front);
        return (ACHatchPartMachine) m;
    }

    static void linkAc(PylonBlockEntity a, int na, PylonBlockEntity b, int nb, ACConductor wire) {
        PylonWiring.link(a, na, b, nb, wire, PylonWiring.length(a, na, b, nb));
    }

    /** Output hatch west of {@code from}, input hatch east of {@code to}, same row. */
    static ACHatchPartMachine[] acLine(GameTestHelper h, int z, ACConductor wire, int x0, int x1) {
        PylonBlockEntity a = PowerLineGameTest.pylon(h, x0, 1, z, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = PowerLineGameTest.pylon(h, x1, 1, z, PylonKind.PYLON_WOOD);
        ACHatchPartMachine out = hatch(h, x0 - 1, 1, z, true, Direction.EAST);
        ACHatchPartMachine in = hatch(h, x1 + 1, 1, z, false, Direction.WEST);
        linkAc(a, 0, b, 0, wire);
        return new ACHatchPartMachine[] { out, in };
    }

    @GameTest(template = ARENA)
    public static void acRoutesLosslesslyAndIsCappedBySpan(GameTestHelper h) {
        ACHatchPartMachine[] acsr = acLine(h, 2, ACConductor.ACSR, 3, 16);
        ACHatchPartMachine[] steel = acLine(h, 8, ACConductor.GALVANIZED_STEEL, 3, 16);
        h.runAfterDelay(2, () -> {
            h.assertTrue(acsr[0].pushAC(1000, false) == 1000, "pushed 1000");
            h.assertTrue(acsr[1].getStored() == 1000, "lossy: " + acsr[1].getStored());
        });
        h.runAfterDelay(4, () -> {
            long moved = acsr[0].pushAC(1_000_000, false);
            h.assertTrue(moved == ACConductor.ACSR.throughput, "acsr moved " + moved);
            long thin = steel[0].pushAC(1_000_000, false);
            h.assertTrue(thin == ACConductor.GALVANIZED_STEEL.throughput, "steel moved " + thin);
            h.assertTrue(acsr[0].pushAC(1, false) == 0, "second push in a saturated tick");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void acChainCapIsOneSpanNotTheSum(GameTestHelper h) {
        PylonBlockEntity a = PowerLineGameTest.pylon(h, 3, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = PowerLineGameTest.pylon(h, 10, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity c = PowerLineGameTest.pylon(h, 17, 1, 2, PylonKind.PYLON_WOOD);
        ACHatchPartMachine out = hatch(h, 2, 1, 2, true, Direction.EAST);
        ACHatchPartMachine in = hatch(h, 18, 1, 2, false, Direction.WEST);
        linkAc(a, 0, b, 0, ACConductor.AAAC);
        linkAc(b, 0, c, 0, ACConductor.AAAC);
        h.runAfterDelay(2, () -> {
            long moved = out.pushAC(1_000_000, false);
            h.assertTrue(moved == ACConductor.AAAC.throughput, "moved " + moved);
            h.assertTrue(in.getStored() == moved, "stored " + in.getStored());
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void acPortRefusesDcDrawAndDcPortRefusesAc(GameTestHelper h) {
        ACHatchPartMachine[] line = acLine(h, 2, ACConductor.ACSR, 3, 16);
        PylonBlockEntity a = (PylonBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(3, 1, 2)));
        h.runAfterDelay(2, () -> {
            h.assertTrue(PowerLineGameTest.energy(h, a.getBlockPos(), Direction.WEST)
                    .acceptEnergyFromNetwork(Direction.WEST, 32, 1) == 0, "DC pushed along an AC node");
            h.assertTrue(!PowerLineGameTest.energy(h, a.getBlockPos(), Direction.WEST).inputsEnergy(Direction.WEST),
                    "AC port still advertises DC input");
            h.succeed();
        });
    }

    @GameTest(template = ARENA)
    public static void mixedPortIsRefused(GameTestHelper h) {
        PylonBlockEntity hub = PowerLineGameTest.pylon(h, 8, 1, 4, PylonKind.MEDIUM_WOOD_TRANSFORMER);
        PylonBlockEntity dcFar = PowerLineGameTest.pylon(h, 2, 1, 10, PylonKind.PYLON_WOOD);
        PylonBlockEntity acFar = PowerLineGameTest.pylon(h, 14, 1, 10, PylonKind.PYLON_WOOD);
        PylonWiring.link(hub, 0, dcFar, 0, new Wire.Dc((CableBlock) PowerLineGameTest.gt("tin_single_wire")),
                PylonWiring.length(hub, 0, dcFar, 0));
        Component refusal = PylonWiring.validate(hub, 1, acFar, 0, ACConductor.ACSR);
        h.assertTrue(refusal != null && refusal.getString().contains("current type"), "mixed accepted: " + refusal);
        h.assertTrue(PylonWiring.validate(hub, 1, acFar, 0,
                new Wire.Dc((CableBlock) PowerLineGameTest.gt("tin_single_wire"))) == null, "same type refused");
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void nodeRunIsOneWireAcrossTypes(GameTestHelper h) {
        PylonBlockEntity a = PowerLineGameTest.pylon(h, 2, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = PowerLineGameTest.pylon(h, 12, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity c = PowerLineGameTest.pylon(h, 2, 1, 9, PylonKind.PYLON_WOOD);
        linkAc(a, 0, b, 0, ACConductor.ACSR);
        h.assertTrue(PylonWiring.validate(a, 0, c, 0, ACConductor.ACSR) == null, "same conductor refused");
        h.assertTrue(PylonWiring.validate(a, 0, c, 0, ACConductor.AAAC) != null, "other conductor joined the run");
        h.succeed();
    }

    private static void floor(GameTestHelper h, int x0, int x1, int y, int z) {
        for (int x = x0; x <= x1; x++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
    }

    /** Floor 3.5 m under the mounts: galvanized steel sags 1 m over 20 m (clears), 5.3 m over 46 m (refused); ACCC 0.8 m. */
    @GameTest(template = WIDE)
    public static void sagIntoGroundRefusesTheLink(GameTestHelper h) {
        floor(h, 6, 52, 2, 8);
        PylonBlockEntity a = PowerLineGameTest.pylon(h, 2, 1, 8, PylonKind.PYLON_WOOD);
        PylonBlockEntity near = PowerLineGameTest.pylon(h, 22, 1, 8, PylonKind.PYLON_WOOD);
        PylonBlockEntity far = PowerLineGameTest.pylon(h, 48, 1, 8, PylonKind.PYLON_WOOD);
        Component ok = PylonWiring.validate(a, 0, near, 0, ACConductor.GALVANIZED_STEEL);
        Component refused = PylonWiring.validate(a, 0, far, 0, ACConductor.GALVANIZED_STEEL);
        h.assertTrue(ok == null, "short span refused: " + ok);
        h.assertTrue(refused != null && refused.getString().contains("touch"), "sagging span accepted: " + refused);
        Component stronger = PylonWiring.validate(a, 0, far, 0, ACConductor.ACCC);
        h.assertTrue(stronger == null, "stronger conductor refused: " + stronger);
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void blockInsideClearanceRefusesTheLink(GameTestHelper h) {
        PylonBlockEntity a = PowerLineGameTest.pylon(h, 2, 1, 2, PylonKind.PYLON_WOOD);
        PylonBlockEntity b = PowerLineGameTest.pylon(h, 16, 1, 2, PylonKind.PYLON_WOOD);
        Wire dc = new Wire.Dc((CableBlock) PowerLineGameTest.gt("tin_single_wire"));
        h.assertTrue(PylonWiring.validate(a, 0, b, 0, dc) == null, "clear span refused");
        h.setBlock(new BlockPos(9, 6, 2), Blocks.STONE);
        Component refusal = PylonWiring.validate(a, 0, b, 0, dc);
        h.assertTrue(refusal != null && refusal.getString().contains("touch"), "obstructed span accepted: " + refusal);
        h.succeed();
    }

    @GameTest(template = ARENA)
    public static void conductorRecipesResolve(GameTestHelper h) {
        int seen = 0;
        for (RecipeHolder<?> r : h.getLevel().getRecipeManager().getRecipes()) {
            ResourceLocation id = r.id();
            if (!id.getNamespace().equals(WFCore.MOD_ID)) continue;
            String path = id.getPath();
            if (!path.startsWith("ac_conductor_") && !path.startsWith("insulator_") && !path.equals("shield_wire")
                    && !path.equals("surge_arrester")) continue;
            seen++;
            for (Ingredient i : r.value().getIngredients()) {
                h.assertTrue(i.getItems().length > 0, path + " has an empty ingredient " + i);
            }
            h.assertTrue(!r.value().getResultItem(h.getLevel().registryAccess()).isEmpty(), path + " empty result");
        }
        h.assertTrue(seen == ACConductor.VALUES.length + 5, "recipes found " + seen);
        for (ACConductor c : ACConductor.VALUES) {
            h.assertTrue(BuiltInRegistries.ITEM.getKey(c.item()).getPath().equals("ac_conductor_" + c.id), c.id);
        }
        h.succeed();
    }
}
