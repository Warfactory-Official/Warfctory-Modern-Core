package com.norwood.wfcore.power.storage;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.api.item.capability.ElectricItem;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.TieredEnergyMachine;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;
import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableEnergyContainer;
import com.gregtechceu.gtceu.common.block.BatteryBlock;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.machines.GTMultiMachines;
import com.gregtechceu.gtceu.common.machine.electric.BatteryBufferMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.electric.PowerSubstationMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.MaintenanceHatchPartMachine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFCreativeTabs;
import com.norwood.wfcore.power.climate.Climate;
import com.norwood.wfcore.power.grid.ChargeGauge;
import com.norwood.wfcore.reactor.ReactorTestRig;
import com.wf.wflib.compat.api.GregtechCompat;

import java.util.ArrayList;
import java.util.List;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class StorageGameTest {

    private static final String BATCH = "storage_wear";
    private static final BlockPos AT = new BlockPos(8, 2, 8);

    private static ItemStack charged(ItemStack stack) {
        ElectricItem item = electric(stack);
        item.charge(item.getMaxCharge(), item.getTier(), true, false);
        return stack;
    }

    private static ElectricItem electric(ItemStack stack) {
        return (ElectricItem) GTCapabilityHelper.getElectricItem(stack);
    }

    private static BatteryBufferMachine buffer(GameTestHelper helper, BlockPos at, Direction front, ItemStack... batteries) {
        return buffer(helper, at, front, GTValues.LV, batteries);
    }

    private static BatteryBufferMachine buffer(GameTestHelper helper, BlockPos at, Direction front, int tier, ItemStack... batteries) {
        BlockState state = GTMachines.BATTERY_BUFFER_4[tier].getBlock().defaultBlockState()
                .setValue(BlockStateProperties.FACING, front);
        helper.setBlock(at, state);
        BatteryBufferMachine buffer = (BatteryBufferMachine) helper.getBlockEntity(at);
        for (int i = 0; i < batteries.length; i++) buffer.getBatteryInventory().setStackInSlot(i, batteries[i]);
        return buffer;
    }

    private static NotifiableEnergyContainer energy(BatteryBufferMachine buffer) {
        return buffer.energyContainer;
    }

    /** Charge on the items themselves, after a write back. */
    private static long items(BatteryBufferMachine buffer) {
        long sum = 0;
        for (int i = 0; i < buffer.getBatteryInventory().getSlots(); i++) {
            ItemStack stack = buffer.getBatteryInventory().getStackInSlot(i);
            if (!stack.isEmpty()) sum += electric(stack).getCharge();
        }
        return sum;
    }

    private static boolean pooled(BatteryBufferMachine buffer) {
        return ((PooledBatteryInventory) buffer.getBatteryInventory()).pooled();
    }

    private static void drain(BatteryBufferMachine buffer, long amount) {
        long left = amount;
        while (left > 0) {
            long got = energy(buffer).removeEnergy(left);
            if (got == 0) throw new IllegalStateException("stuck with " + left);
            left -= got;
        }
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void aBufferFeedingAnotherWearsAndConserves(GameTestHelper helper) {
        BatteryBufferMachine source = buffer(helper, AT, Direction.EAST,
                charged(GTItems.BATTERY_LV_LITHIUM.asStack()), charged(GTItems.BATTERY_LV_CADMIUM.asStack()));
        BatteryBufferMachine sink = buffer(helper, AT.east(), Direction.EAST,
                GTItems.BATTERY_LV_LITHIUM.asStack(), GTItems.BATTERY_LV_CADMIUM.asStack());
        long total = energy(source).getEnergyStored();
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(pooled(source) && pooled(sink), "not running pooled");
            long stored = energy(source).getEnergyStored() + energy(sink).getEnergyStored();
            helper.assertTrue(energy(sink).getEnergyStored() > 1000, "nothing moved");
            long held = items(source) + items(sink);
            helper.assertTrue(held == stored, "items " + held + " pool " + stored);
            // internal buffers hold what a packet left over
            CompoundTag a = source.saveWithFullMetadata(helper.getLevel().registryAccess());
            CompoundTag b = sink.saveWithFullMetadata(helper.getLevel().registryAccess());
            long internal = internal(a) + internal(b);
            helper.assertTrue(held + internal == total, "held " + held + " internal " + internal + " of " + total);
            ItemStack lithium = source.getBatteryInventory().getStackInSlot(0);
            helper.assertTrue(Cells.wear(lithium).wear() > 0, "no wear");
            helper.assertTrue(electric(lithium).getMaxCharge() < 120_000, "capacity not lowered");
            helper.succeed();
        });
    }

    private static long internal(CompoundTag machine) {
        return findLong(machine, "energyStored");
    }

    private static long findLong(CompoundTag tag, String key) {
        if (tag.contains(key)) return tag.getLong(key);
        for (String child : tag.getAllKeys()) {
            if (tag.get(child) instanceof CompoundTag compound) {
                long found = findLong(compound, key);
                if (found != 0) return found;
            }
        }
        return 0;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void thePoolIsWrittenBackBeforeAnyoneTakesABattery(GameTestHelper helper) {
        BatteryBufferMachine buffer = buffer(helper, AT, Direction.NORTH,
                charged(GTItems.BATTERY_LV_LITHIUM.asStack()), charged(GTItems.BATTERY_LV_CADMIUM.asStack()));
        long total = energy(buffer).getEnergyStored();
        drain(buffer, 50_000);
        helper.assertTrue(pooled(buffer), "not pooled");
        ItemStack out = buffer.getBatteryInventory().extractItem(0, 1, false);
        long rest = energy(buffer).getEnergyStored();
        helper.assertTrue(electric(out).getCharge() + rest == total - 50_000,
                "taken " + electric(out).getCharge() + " left " + rest + " of " + total);
        drain(buffer, 1_000);
        buffer.getBatteryInventory().setStackInSlot(0, out);
        helper.assertTrue(energy(buffer).getEnergyStored() == total - 51_000,
                "after putting back " + energy(buffer).getEnergyStored());
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void aSaveHoldsThePooledCharge(GameTestHelper helper) {
        BatteryBufferMachine buffer = buffer(helper, AT, Direction.NORTH,
                charged(GTItems.BATTERY_LV_LITHIUM.asStack()), charged(GTItems.BATTERY_LV_CADMIUM.asStack()));
        long total = energy(buffer).getEnergyStored();
        drain(buffer, 70_000);
        var registries = helper.getLevel().registryAccess();
        CompoundTag saved = buffer.saveWithFullMetadata(registries);
        BlockEntity loaded = BlockEntity.loadStatic(helper.absolutePos(AT), helper.getBlockState(AT), saved, registries);
        BatteryBufferMachine copy = (BatteryBufferMachine) loaded;
        long held = items(copy);
        helper.assertTrue(held == total - 70_000, "saved " + held + " of " + (total - 70_000));
        helper.assertTrue(Cells.wear(copy.getBatteryInventory().getStackInSlot(0)).wear() > 0, "wear not saved");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void aBrokenBufferDropsThePooledCharge(GameTestHelper helper) {
        BatteryBufferMachine buffer = buffer(helper, AT, Direction.NORTH,
                charged(GTItems.BATTERY_LV_LITHIUM.asStack()), charged(GTItems.BATTERY_LV_CADMIUM.asStack()));
        long total = energy(buffer).getEnergyStored();
        drain(buffer, 30_000);
        helper.destroyBlock(AT);
        long dropped = 0;
        for (ItemEntity drop : helper.getEntities(EntityType.ITEM, AT, 3)) {
            ElectricItem item = electric(drop.getItem());
            if (item != null) dropped += item.getCharge();
        }
        helper.assertTrue(dropped == total - 30_000, "dropped " + dropped + " of " + (total - 30_000));
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void anEmpLeavesNothingInThePool(GameTestHelper helper) {
        BatteryBufferMachine buffer = buffer(helper, AT, Direction.NORTH,
                charged(GTItems.BATTERY_LV_LITHIUM.asStack()), charged(GTItems.BATTERY_LV_CADMIUM.asStack()));
        drain(buffer, 10_000);
        helper.assertTrue(GregtechCompat.applyEMP(helper.getLevel(), helper.absolutePos(AT), 100, true, false, false),
                "no EMP");
        helper.assertTrue(energy(buffer).getEnergyStored() == 0, "pool " + energy(buffer).getEnergyStored());
        helper.assertTrue(items(buffer) == 0, "items " + items(buffer));
        helper.assertTrue(energy(buffer).acceptEnergyFromNetwork(Direction.SOUTH, 32, 1) == 0, "lock ignored");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void crystalsAndOrbsWearOut(GameTestHelper helper) {
        for (var cell : List.of(GTItems.ENERGIUM_CRYSTAL, GTItems.LAPOTRON_CRYSTAL, GTItems.ENERGY_LAPOTRONIC_ORB,
                GTItems.ENERGY_LAPOTRONIC_ORB_CLUSTER)) {
            ItemStack full = charged(cell.asStack());
            helper.setBlock(AT, Blocks.AIR);
            BatteryBufferMachine buffer = buffer(helper, AT, Direction.NORTH, electric(full).getTier(), full);
            drain(buffer, energy(buffer).getEnergyCapacity() / 2);
            ItemStack out = buffer.getBatteryInventory().extractItem(0, 1, false);
            helper.assertTrue(Cells.wear(out).wear() > 0, cell.getId() + " did not wear");
            out.set(StorageContent.WEAR.get(), new BatteryWear(1, 0));
            helper.assertTrue(Cells.dead(out) && electric(out).getMaxCharge() <= 1, cell.getId() + " outlives its wear");
        }
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void noRecipeTakesAWornCrystal(GameTestHelper helper) {
        ItemStack orb = GTItems.ENERGY_LAPOTRONIC_ORB.asStack(), lithium = GTItems.BATTERY_LV_LITHIUM.asStack();
        Ingredient wantsOrb = Ingredient.of(orb.getItem()), wantsLithium = Ingredient.of(lithium.getItem());
        helper.assertTrue(wantsOrb.test(orb), "fresh orb refused");
        for (BatteryWear worn : List.of(new BatteryWear(0.01, 0), new BatteryWear(0, 1), new BatteryWear(1, 0))) {
            orb.set(StorageContent.WEAR.get(), worn);
            helper.assertTrue(!wantsOrb.test(orb), "takes " + worn);
        }
        lithium.set(StorageContent.WEAR.get(), new BatteryWear(1, 0));
        helper.assertTrue(wantsLithium.test(lithium), "dead lithium battery refused");
        CraftingInput grid = CraftingInput.of(2, 1, List.of(orb, StorageContent.KIT.get().getDefaultInstance()));
        helper.assertTrue(helper.getLevel().getRecipeManager()
                .getRecipeFor(RecipeType.CRAFTING, grid, helper.getLevel()).isPresent(), "dead orb not refurbishable");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void sodiumLastsLongerAndHoldsLess(GameTestHelper helper) {
        BatteryBufferMachine sodium = buffer(helper, AT, Direction.NORTH, charged(GTItems.BATTERY_LV_SODIUM.asStack()));
        BatteryBufferMachine lithium = buffer(helper, AT.east(2), Direction.NORTH,
                charged(GTItems.BATTERY_LV_LITHIUM.asStack()));
        long small = energy(sodium).getEnergyCapacity(), large = energy(lithium).getEnergyCapacity();
        helper.assertTrue(small < large, small + " / " + large);
        drain(sodium, small / 2);
        drain(lithium, large / 2);
        double a = Cells.wear(sodium.getBatteryInventory().getStackInSlot(0)).wear();
        double b = Cells.wear(lithium.getBatteryInventory().getStackInSlot(0)).wear();
        helper.assertTrue(a > 0 && Math.abs(b / a - 3) < 0.05, "sodium " + a + " lithium " + b);
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void aDeadBatteryDoesNothingUntilRefurbished(GameTestHelper helper) {
        ItemStack battery = charged(GTItems.BATTERY_LV_CADMIUM.asStack());
        battery.set(StorageContent.WEAR.get(), new BatteryWear(1, 0));
        helper.assertTrue(electric(battery).getCharge() == 0, "dead holds charge");
        helper.assertTrue(electric(battery).charge(100, GTValues.LV, false, false) == 0, "dead takes charge");
        BatteryBufferMachine buffer = buffer(helper, AT, Direction.NORTH, battery);
        helper.assertTrue(energy(buffer).getEnergyCapacity() == 0, "capacity " + energy(buffer).getEnergyCapacity());
        helper.assertTrue(energy(buffer).acceptEnergyFromNetwork(Direction.SOUTH, 32, 1) == 0, "accepted");
        helper.assertTrue(energy(buffer).removeEnergy(100) == 0, "gave");
        helper.assertTrue(helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .anyMatch(holder -> holder.value().getResultItem(helper.getLevel().registryAccess())
                        .is(StorageContent.KIT.get())), "the kit cannot be crafted");

        ItemStack worn = buffer.getBatteryInventory().getStackInSlot(0).copy();
        CraftingInput input = CraftingInput.of(2, 1, List.of(worn, StorageContent.KIT.asStack()));
        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());
        helper.assertTrue(recipe.isPresent(), "no refurbish recipe");
        ItemStack fixed = recipe.get().value().assemble(input, helper.getLevel().registryAccess());
        BatteryWear wear = Cells.wear(fixed);
        helper.assertTrue(wear.wear() == 0 && wear.refurbs() == 1, "wear " + wear);
        helper.assertTrue(electric(fixed).getMaxCharge() == 70_000, "ceiling " + electric(fixed).getMaxCharge());
        helper.assertTrue(electric(fixed).getCharge() == 0, "charge out of nowhere");
        helper.assertTrue(helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING,
                CraftingInput.of(2, 1, List.of(GTItems.BATTERY_LV_CADMIUM.asStack(), StorageContent.KIT.asStack())),
                helper.getLevel()).isEmpty(), "an unworn battery was accepted");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void orbsAndSubstationBlocksAreCut(GameTestHelper helper) {
        long orb = electric(GTItems.ENERGY_LAPOTRONIC_ORB.asStack()).getMaxCharge();
        helper.assertTrue(orb == GTValues.V[GTValues.IV] * 12_000, "orb " + orb);
        helper.assertTrue(electric(GTItems.BATTERY_LV_LITHIUM.asStack()).getMaxCharge() == 120_000, "LV changed");
        long block = BatteryBlock.BatteryPartType.EV_LAPOTRONIC.getCapacity();
        helper.assertTrue(block == GTValues.V[GTValues.EV] * 16 * 24_000 / 162, "EV block " + block);
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "storage_cold")
    public static void coldSitesHoldLess(GameTestHelper helper) {
        double offset = Climate.ambientBiomeOffset();
        long cold;
        try {
            Climate.ambientBiomeOffset(-60);
            BatteryBufferMachine buffer = buffer(helper, AT, Direction.NORTH, GTItems.BATTERY_LV_CADMIUM.asStack());
            cold = energy(buffer).getEnergyCapacity();
        } finally {
            Climate.ambientBiomeOffset(offset);
        }
        helper.assertTrue(cold < 95_000 && cold >= 75_000, "cold capacity " + cold);
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void leadAcidWearsFasterThanSodium(GameTestHelper helper) {
        BatteryBufferMachine lead = buffer(helper, AT, Direction.NORTH,
                charged(StorageContent.LEAD_ACID_LV.asStack()));
        BatteryBufferMachine sodium = buffer(helper, AT.east(2), Direction.NORTH,
                charged(GTItems.BATTERY_LV_SODIUM.asStack()));
        helper.assertTrue(energy(lead).getEnergyCapacity() == 50_000, "lead " + energy(lead).getEnergyCapacity());
        drain(lead, 25_000);
        drain(sodium, 25_000);
        double a = Cells.wear(lead.getBatteryInventory().getStackInSlot(0)).wear();
        double b = Cells.wear(sodium.getBatteryInventory().getStackInSlot(0)).wear();
        helper.assertTrue(b > 0 && a > 4 * b, "lead " + a + " sodium " + b);
        ElectricItem mv = electric(charged(StorageContent.LEAD_ACID_MV.asStack()));
        helper.assertTrue(mv.getCharge() == 200_000, "MV " + mv.getCharge());
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH, timeoutTicks = 200)
    public static void aSingleUseBatteryFeedsAGridAndConserves(GameTestHelper helper) {
        BatteryBufferMachine source = buffer(helper, AT, Direction.EAST, StorageContent.SINGLE_USE_LV.asStack());
        BatteryBufferMachine sink = buffer(helper, AT.east(), Direction.EAST, GTItems.BATTERY_LV_CADMIUM.asStack());
        helper.runAfterDelay(100, () -> {
            var registries = helper.getLevel().registryAccess();
            long internal = internal(source.saveWithFullMetadata(registries)) +
                    internal(sink.saveWithFullMetadata(registries));
            ItemStack cell = source.getBatteryInventory().getStackInSlot(0);
            long left = electric(cell).getCharge(), held = items(sink);
            helper.assertTrue(held > 1000, "nothing moved");
            helper.assertTrue(left + held + internal == 60_000, left + " + " + held + " + " + internal);
            helper.assertTrue(!cell.has(StorageContent.WEAR.get()), "worn");
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void aSingleUseBatteryRunsAMachineSlot(GameTestHelper helper) {
        helper.setBlock(AT, GTMachines.ELECTRIC_FURNACE[GTValues.LV].getBlock().defaultBlockState());
        TieredEnergyMachine machine = (TieredEnergyMachine) helper.getBlockEntity(AT);
        CustomItemStackHandler slot = new CustomItemStackHandler(1);
        slot.setStackInSlot(0, StorageContent.SINGLE_USE_LV.asStack());
        while (machine.energyContainer.dischargeOrRechargeEnergyContainers(slot, 0, false)) {}
        long stored = machine.energyContainer.getEnergyStored();
        long left = electric(slot.getStackInSlot(0)).getCharge();
        helper.assertTrue(stored > 0 && stored + left == 60_000, stored + " + " + left);
        machine.energyContainer.addEnergy(machine.energyContainer.getEnergyCanBeInserted());
        helper.assertTrue(!machine.energyContainer.dischargeOrRechargeEnergyContainers(slot, 0, false),
                "a full machine used the slot");
        helper.assertTrue(electric(slot.getStackInSlot(0)).getCharge() == left, "recharged");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void aSingleUseBatteryRefusesCharge(GameTestHelper helper) {
        ItemStack fresh = StorageContent.SINGLE_USE_LV.asStack();
        helper.assertTrue(electric(fresh).getCharge() == 60_000, "ships with " + electric(fresh).getCharge());
        electric(fresh).discharge(10_000, GTValues.LV, true, true, false);
        helper.assertTrue(electric(fresh).charge(100, GTValues.HV, true, false) == 0, "item took charge");
        ItemStack empty = StorageContent.SINGLE_USE_LV.asStack();
        electric(empty).discharge(60_000, GTValues.LV, true, true, false);

        BatteryBufferMachine buffer = buffer(helper, AT, Direction.NORTH, fresh, empty);
        helper.assertTrue(energy(buffer).acceptEnergyFromNetwork(Direction.SOUTH, 32, 4) == 0, "accepted");
        helper.assertTrue(items(buffer) == 50_000, "items " + items(buffer));
        buffer.getBatteryInventory().setStackInSlot(2, GTItems.BATTERY_LV_CADMIUM.asStack());
        long amps = energy(buffer).acceptEnergyFromNetwork(Direction.SOUTH, 32, 4);
        helper.assertTrue(amps > 0, "cadmium refused");
        long cadmium = electric(buffer.getBatteryInventory().getStackInSlot(2)).getCharge();
        helper.assertTrue(cadmium == amps * 32, "cadmium got " + cadmium + " of " + amps * 32);
        helper.assertTrue(items(buffer) == 50_000 + cadmium, "items " + items(buffer));
        helper.assertTrue(!Cells.refurbishable(buffer.getBatteryInventory().getStackInSlot(1)), "refurbishable");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void theNewBatteriesFitTheCreativeTab(GameTestHelper helper) {
        var level = helper.getLevel();
        CreativeModeTab tab = WFCreativeTabs.WFCORE_TAB.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), false,
                level.registryAccess()));
        for (var entry : List.of(StorageContent.LEAD_ACID_LV, StorageContent.LEAD_ACID_MV,
                StorageContent.SINGLE_USE_LV, StorageContent.SINGLE_USE_MV)) {
            long shown = tab.getDisplayItems().stream().filter(stack -> stack.is(entry.get())).count();
            int expected = entry == StorageContent.LEAD_ACID_LV || entry == StorageContent.LEAD_ACID_MV ? 2 : 1;
            helper.assertTrue(shown == expected, entry.getId() + " shown " + shown);
        }
        helper.succeed();
    }

    private static final String[][] SUBSTATION = {
            { "XXSXX", "XXXXX", "XXXXX", "XXXXX", "XXXXX" },
            { "XXXXX", "XCCCX", "XCCCX", "XCCCX", "XXXXX" },
            { "GGGGG", "GBBBG", "GBBBG", "GBBBG", "GGGGG" },
            { "GGGGG", "GGGGG", "GGGGG", "GGGGG", "GGGGG" } };

    /** Slices go up, rows back, characters across; the controller faces north. */
    private static PowerSubstationMachine substation(GameTestHelper helper, BlockPos base) {
        Block casing = GTBlocks.CASING_PALLADIUM_SUBSTATION.get();
        List<BlockState> hatches = List.of(
                GTMachines.ENERGY_INPUT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                GTMachines.ENERGY_OUTPUT_HATCH[GTValues.EV].getBlock().defaultBlockState(),
                GTMachines.MAINTENANCE_HATCH.getBlock().defaultBlockState());
        int placed = 0;
        BlockPos controller = null;
        for (int up = 0; up < SUBSTATION.length; up++) {
            for (int back = 0; back < 5; back++) {
                for (int side = 0; side < 5; side++) {
                    char c = SUBSTATION[up][back].charAt(side);
                    BlockPos pos = base.offset(side, up, back);
                    BlockState state = switch (c) {
                        case 'S' -> GTMultiMachines.POWER_SUBSTATION.getBlock().defaultBlockState();
                        case 'G' -> GTBlocks.CASING_LAMINATED_GLASS.get().defaultBlockState();
                        case 'B' -> GTBlocks.BATTERY_LAPOTRONIC_EV.get().defaultBlockState();
                        case 'X' -> up == 0 && back == 4 && placed < hatches.size() ? hatches.get(placed++) :
                                casing.defaultBlockState();
                        default -> casing.defaultBlockState();
                    };
                    if (state.hasProperty(BlockStateProperties.FACING)) {
                        state = state.setValue(BlockStateProperties.FACING, c == 'S' ? Direction.NORTH : Direction.SOUTH);
                    }
                    helper.setBlock(pos, state);
                    if (c == 'S') controller = pos;
                }
            }
        }
        PowerSubstationMachine machine = (PowerSubstationMachine) helper.getBlockEntity(controller);
        machine.checkAndFormStructure();
        return machine;
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "storage_substation", timeoutTicks = 200)
    public static void aSubstationWearsAndKeepsItOverASave(GameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        PowerSubstationMachine machine = substation(helper, base);
        helper.assertTrue(machine.isFormed(), "not formed");
        var bank = machine.getEnergyBank();
        SubstationBank wear = (SubstationBank) bank;
        long block = BatteryBlock.BatteryPartType.EV_LAPOTRONIC.getCapacity();
        long fresh = bank.getCapacity().longValueExact();
        helper.assertTrue(fresh == block * 9, "capacity " + fresh);
        for (int i = 0; i < 20; i++) {
            bank.fill(fresh);
            bank.drain(fresh);
            wear.wfcore$settle();
        }
        double worn = wear.wfcore$wear().get("ev_lapotronic").wear();
        long capacity = bank.getCapacity().longValueExact();
        helper.assertTrue(worn > 0.01 && capacity < fresh, "wear " + worn + " capacity " + capacity);

        var registries = helper.getLevel().registryAccess();
        var data = SubstationWearData.get(helper.getLevel());
        var reloaded = SubstationWearData.load(data.save(new CompoundTag(), registries), registries);
        double saved = reloaded.site(machine.getBlockPos()).get("ev_lapotronic").wear();
        helper.assertTrue(saved == worn, "saved " + saved + " of " + worn);

        // a new controller on the same spot
        BlockPos controller = base.offset(2, 0, 0);
        BlockState state = helper.getBlockState(controller);
        helper.destroyBlock(controller);
        helper.setBlock(controller, state);
        PowerSubstationMachine replaced = (PowerSubstationMachine) helper.getBlockEntity(controller);
        replaced.checkAndFormStructure();
        long after = replaced.getEnergyBank().getCapacity().longValueExact();
        helper.assertTrue(replaced.isFormed() && Math.abs(after - capacity) < fresh / 500,
                "after replacing " + after + " was " + capacity);

        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        var kit = StorageContent.KIT.get();
        helper.assertTrue(!kit.refurbish(replaced, player), "refurbished for free");
        player.getInventory().add(new ItemStack(kit, 9));
        helper.assertTrue(kit.refurbish(replaced, player), "refused");
        helper.assertTrue(player.getInventory().countItem(kit) == 0, "kits kept");
        long restored = replaced.getEnergyBank().getCapacity().longValueExact();
        helper.assertTrue(Math.abs(restored - fresh * 7 / 10) <= 9, "restored " + restored + " of " + fresh);
        helper.succeed();
    }

    private static IEnergyContainer hatch(GameTestHelper helper, BlockPos base, int side) {
        return GTCapabilityHelper.getEnergyContainer(helper.getLevel(),
                helper.absolutePos(base.offset(side, 0, 4)), Direction.SOUTH);
    }

    /** A full output hatch with nowhere to go keeps the bank from discharging. */
    private static void block(IEnergyContainer output) {
        output.changeEnergy(output.getEnergyCapacity());
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "storage_substation_loss", timeoutTicks = 100)
    public static void chargingASubstationLosesEnergy(GameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        PowerSubstationMachine machine = substation(helper, base);
        block(hatch(helper, base, 1));
        IEnergyContainer input = hatch(helper, base, 0);
        input.changeEnergy(10_000);
        helper.runAfterDelay(10, () -> {
            long stored = machine.getEnergyBank().getStored().longValueExact();
            helper.assertTrue(input.getEnergyStored() == 0, "not taken: " + input.getEnergyStored());
            helper.assertTrue(Math.abs(stored - 8_500) <= 1, "10000 in stored " + stored);
            helper.succeed();
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "storage_substation_leak", timeoutTicks = 500)
    public static void aChargedSubstationLeaksByTheSettingOnly(GameTestHelper helper) {
        BlockPos base = new BlockPos(5, 2, 5);
        PowerSubstationMachine machine = substation(helper, base);
        block(hatch(helper, base, 1));
        ((MaintenanceHatchPartMachine) helper.getBlockEntity(base.offset(2, 0, 4))).setMaintenanceProblems((byte) 63);
        var bank = machine.getEnergyBank();
        bank.fill(bank.getCapacity().longValueExact());
        SubstationBank site = (SubstationBank) bank;
        helper.runAfterDelay(30, () -> {
            long before = bank.getStored().longValueExact();
            long capacity = bank.getCapacity().longValueExact();
            double expected = 0, left = before;
            for (int second = 0; second < 10; second++) {
                double out = Wear.leak(left, StorageTuning.SUBSTATION_LEAK.get(), 20);
                expected += out;
                left -= out;
            }
            double leaked = expected;
            helper.runAfterDelay(200, () -> {
                long lost = before - bank.getStored().longValueExact();
                helper.assertTrue(Math.abs(lost - leaked) <= 3, "lost " + lost + " not " + leaked);
                helper.assertTrue(bank.getCapacity().longValueExact() == capacity &&
                        site.wfcore$wear().get("ev_lapotronic").wear() == 0, "leaking wore the capacitors");
                helper.assertTrue(((ChargeGauge) machine).wfcore$charge() == 100, "gauge " +
                        ((ChargeGauge) machine).wfcore$charge());
                long rate = machine.getPassiveDrain();
                helper.assertTrue(Math.abs(rate - leaked / 200) <= 2, "shown " + rate + " EU/t");
                machine.setWorkingEnabled(false);
                long paused = bank.getStored().longValueExact();
                helper.runAfterDelay(100, () -> {
                    long more = paused - bank.getStored().longValueExact();
                    helper.assertTrue(Math.abs(more - leaked / 2) <= 5, "switched off it lost " + more);
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void theSubstationTooltipShowsItsLosses(GameTestHelper helper) {
        List<Component> lines = new ArrayList<>(List.of(
                Component.translatable("gtceu.machine.power_substation.tooltip.2", 18),
                Component.translatable("gtceu.machine.power_substation.tooltip.3"),
                Component.translatable("gtceu.machine.power_substation.tooltip.4", 100)));
        StorageTooltip.onTooltip(new ItemTooltipEvent(GTMultiMachines.POWER_SUBSTATION.asStack(), null, lines,
                TooltipFlag.NORMAL, Item.TooltipContext.of(helper.getLevel())));
        var keys = lines.stream()
                .map(line -> line.getContents() instanceof TranslatableContents text ? text.getKey() : "")
                .toList();
        helper.assertTrue(keys.contains("wfcore.power.storage.substation.losses"), "no losses line: " + keys);
        helper.assertTrue(!keys.contains("gtceu.machine.power_substation.tooltip.3"), "passive drain still claimed");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void substationWearDataIsSharedSafelyOffTheServerThread(GameTestHelper helper) {
        var level = helper.getLevel();
        SubstationWearData data = SubstationWearData.get(level);
        var failures = new java.util.concurrent.CopyOnWriteArrayList<Throwable>();
        var threads = new java.util.ArrayList<Thread>();
        for (int i = 0; i < 4; i++) {
            int region = i;
            Thread thread = new Thread(() -> {
                if (SubstationWearData.get(level) != data) throw new IllegalStateException("second instance");
                for (int site = 0; site < 500; site++) {
                    data.site(new BlockPos(1_000_000 + region, 0, site)).put("test", BatteryWear.NONE);
                }
            });
            thread.setUncaughtExceptionHandler((t, e) -> failures.add(e));
            thread.start();
            threads.add(thread);
        }
        for (Thread thread : threads) {
            try {
                thread.join();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
        }
        helper.assertTrue(failures.isEmpty(), "threw " + failures);
        for (int i = 0; i < 4; i++) {
            for (int site = 0; site < 500; site++) {
                var wear = data.site(new BlockPos(1_000_000 + i, 0, site));
                helper.assertTrue(wear.containsKey("test"), "site lost");
                wear.clear();
            }
        }
        helper.succeed();
    }
}
