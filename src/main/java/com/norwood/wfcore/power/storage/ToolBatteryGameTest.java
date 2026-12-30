package com.norwood.wfcore.power.storage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.api.item.IGTTool;
import com.gregtechceu.gtceu.api.item.capability.ElectricItem;
import com.gregtechceu.gtceu.api.item.tool.GTToolType;
import com.gregtechceu.gtceu.api.item.tool.ToolHelper;
import com.gregtechceu.gtceu.api.machine.TieredEnergyMachine;
import com.gregtechceu.gtceu.api.transfer.item.CustomItemStackHandler;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.GTMaterialItems;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.config.ConfigHolder;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.power.climate.Climate;
import com.norwood.wfcore.reactor.ReactorTestRig;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class ToolBatteryGameTest {

    private static final String BATCH = "storage_tool";
    private static final BlockPos AT = new BlockPos(8, 2, 8);
    private static final int HOTBAR = 36;

    private static ItemStack drill(long charge, long max) {
        return GTMaterialItems.TOOL_ITEMS.column(GTToolType.DRILL_LV).values().iterator().next().get()
                .get(charge, max);
    }

    private static ElectricItem electric(ItemStack stack) {
        return (ElectricItem) GTCapabilityHelper.getElectricItem(stack);
    }

    private static ItemStack charged(ItemStack stack, long charge) {
        electric(stack).setCharge(charge);
        return stack;
    }

    private static ItemStack held(Player player) {
        return player.getInventory().getItem(0);
    }

    /** Right click on the hotbar slot holding the tool. */
    private static void click(Player player) {
        player.inventoryMenu.clicked(HOTBAR, 1, ClickType.PICKUP, player);
    }

    private static ItemStack cursor(Player player) {
        return player.inventoryMenu.getCarried();
    }

    private static Player holding(GameTestHelper helper, ItemStack tool) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.getInventory().selected = 0;
        player.getInventory().setItem(0, tool);
        return player;
    }

    private static ItemStack swapped(GameTestHelper helper, ItemStack battery) {
        Player player = holding(helper, drill(0, 100_000));
        player.inventoryMenu.setCarried(battery);
        click(player);
        return held(player);
    }

    private static void same(GameTestHelper helper, ItemStack expected, ItemStack got) {
        helper.assertTrue(ItemStack.matches(expected, got),
                "expected " + expected.getComponentsPatch() + " got " + got + " " + got.getComponentsPatch());
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void swappingConservesChargeAndWear(GameTestHelper helper) {
        ItemStack lithium = charged(GTItems.BATTERY_LV_LITHIUM.asStack(), 50_000);
        lithium.set(StorageContent.WEAR.get(), new BatteryWear(0.3, 1));
        lithium.set(DataComponents.CUSTOM_NAME, Component.literal("Old Faithful"));
        ItemStack cadmium = charged(GTItems.BATTERY_LV_CADMIUM.asStack(), 30_000);
        long lithiumMax = electric(lithium).getMaxCharge();
        ItemStack tool = drill(40_000, 100_000);
        tool.set(DataComponents.CUSTOM_NAME, Component.literal("Drill"));
        tool.setDamageValue(3);
        Player player = holding(helper, tool);

        player.inventoryMenu.setCarried(lithium.copy());
        click(player);
        IGTTool drill = (IGTTool) tool.getItem();
        helper.assertTrue(cursor(player).isEmpty(), "built in cell came out: " + cursor(player));
        helper.assertTrue(drill.getCharge(held(player)) == 50_000 && drill.getMaxCharge(held(player)) == lithiumMax,
                drill.getCharge(held(player)) + "/" + drill.getMaxCharge(held(player)));
        helper.assertTrue(ToolBattery.battery(held(player)).get(GTDataComponents.ENERGY_CONTENT).charge() == 0,
                "a second copy of the charge");
        helper.assertTrue(held(player).getDamageValue() == 3 &&
                held(player).getHoverName().getString().equals("Drill"), "tool data touched");

        player.inventoryMenu.setCarried(cadmium.copy());
        click(player);
        same(helper, lithium, cursor(player));
        helper.assertTrue(drill.getCharge(held(player)) == 30_000, "cadmium " + drill.getCharge(held(player)));

        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        click(player);
        same(helper, cadmium, cursor(player));
        helper.assertTrue(drill.getCharge(held(player)) == 0 && drill.getMaxCharge(held(player)) == 0, "not empty");
        helper.assertTrue(electric(held(player)).charge(1000, GTValues.HV, true, false) == 0, "empty tool charged");

        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        click(player);
        helper.assertTrue(cursor(player).is(tool.getItem()) && held(player).isEmpty(), "no plain pick up");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void aToolWithoutABatteryBehavesAsBefore(GameTestHelper helper) {
        Player player = holding(helper, drill(40_000, 100_000));
        ItemStack tool = held(player);
        helper.assertTrue(electric(tool).charge(100, GTValues.LV, true, false) == 100, "not charging");
        ToolHelper.damageItem(tool, player, 1);
        helper.assertTrue(electric(tool).getCharge() == 40_100 - ConfigHolder.INSTANCE.machines.energyUsageMultiplier,
                "drain " + electric(tool).getCharge());
        ItemStack before = tool.copy();
        click(player);
        same(helper, before, cursor(player));
        helper.assertTrue(held(player).isEmpty() && !ToolBattery.swappable(cursor(player)), "battery appeared");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void wrongDeadAndStackedBatteriesAreRefused(GameTestHelper helper) {
        ItemStack dead = GTItems.BATTERY_LV_CADMIUM.asStack();
        dead.set(StorageContent.WEAR.get(), new BatteryWear(1, 0));
        ItemStack stacked = StorageContent.SINGLE_USE_LV.asStack(2);
        for (ItemStack battery : new ItemStack[] { GTItems.BATTERY_MV_LITHIUM.asStack(), dead, stacked,
                GTItems.POWER_UNIT_LV.asStack() }) {
            Player player = holding(helper, drill(40_000, 100_000));
            ItemStack tool = held(player).copy();
            ItemStack offered = battery.copy();
            player.inventoryMenu.setCarried(battery);
            click(player);
            ItemStack keptTool = held(player).is(tool.getItem()) ? held(player) : cursor(player);
            ItemStack keptBattery = keptTool == held(player) ? cursor(player) : held(player);
            helper.assertTrue(!ToolBattery.swappable(keptTool) && electric(keptTool).getCharge() == 40_000,
                    "tool changed by " + offered);
            helper.assertTrue(keptBattery.is(offered.getItem()) && keptBattery.getCount() == offered.getCount(),
                    "battery changed " + keptBattery);
        }
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void aSingleUseBatteryInAToolIsNeverRecharged(GameTestHelper helper) {
        ItemStack tool = swapped(helper, StorageContent.SINGLE_USE_LV.asStack());
        ItemStack rechargeable = swapped(helper, GTItems.BATTERY_LV_CADMIUM.asStack());
        electric(tool).discharge(32, GTValues.LV, true, false, false);
        long left = electric(tool).getCharge();
        helper.assertTrue(left == 60_000 - 32, "left " + left);
        helper.assertTrue(!electric(tool).chargeable(), "chargeable");
        helper.assertTrue(electric(tool).charge(32, GTValues.HV, true, false) == 0, "took charge");

        helper.setBlock(AT, GTMachines.COMBUSTION[GTValues.LV].getBlock().defaultBlockState());
        TieredEnergyMachine generator = (TieredEnergyMachine) helper.getBlockEntity(AT);
        generator.energyContainer.addEnergy(generator.energyContainer.getEnergyCapacity());
        CustomItemStackHandler slot = new CustomItemStackHandler(1);
        slot.setStackInSlot(0, rechargeable);
        helper.assertTrue(generator.energyContainer.dischargeOrRechargeEnergyContainers(slot, 0, false),
                "the machine slot charges nothing at all");
        slot.setStackInSlot(0, tool);
        helper.assertTrue(!generator.energyContainer.dischargeOrRechargeEnergyContainers(slot, 0, false),
                "machine slot used");
        helper.assertTrue(electric(slot.getStackInSlot(0)).getCharge() == left, "recharged by the slot");

        ItemStack source = charged(GTItems.BATTERY_LV_LITHIUM.asStack(), 10_000);
        electric(source).setDischargeMode(true);
        Player player = holding(helper, tool);
        player.getInventory().setItem(1, source);
        source.getItem().inventoryTick(source, helper.getLevel(), player, 1, false);
        helper.assertTrue(electric(tool).getCharge() == left && electric(source).getCharge() == 10_000,
                "recharged by a battery");
        ItemStack other = swapped(helper, GTItems.BATTERY_LV_CADMIUM.asStack());
        player.getInventory().setItem(0, other);
        source.getItem().inventoryTick(source, helper.getLevel(), player, 1, false);
        helper.assertTrue(electric(other).getCharge() == 32, "control " + electric(other).getCharge());
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void toolUseDrainsAndWearsTheBattery(GameTestHelper helper) {
        Player player = holding(helper, swapped(helper, charged(StorageContent.LEAD_ACID_LV.asStack(), 50_000)));
        ItemStack tool = held(player);
        ItemStack before = tool.copy();
        int blocks = 20;
        for (int i = 0; i < blocks; i++) {
            tool.getItem().mineBlock(tool, helper.getLevel(), Blocks.STONE.defaultBlockState(), helper.absolutePos(AT),
                    player);
        }
        long cost = (long) ((IGTTool) tool.getItem()).getToolStats().getToolDamagePerBlockBreak(tool) *
                ConfigHolder.INSTANCE.machines.energyUsageMultiplier;
        long charge = electric(tool).getCharge();
        helper.assertTrue(charge == 50_000 - blocks * cost, "charge " + charge + " cost " + cost);
        ItemStack battery = ToolBattery.battery(tool);
        double wear = Cells.wear(battery).wear();
        double heat = StorageTuning.heatWear(Climate.ambient(helper.getLevel(), player.blockPosition()));
        double expected = Wear.added(blocks * cost * StorageTuning.stress(1) * heat, 2, 50_000,
                StorageTuning.LIFE.get());
        helper.assertTrue(wear >= expected && wear < expected * 1.1, "wear " + wear + " expected " + expected);
        long max = ((IGTTool) tool.getItem()).getMaxCharge(tool);
        helper.assertTrue(max < 50_000 && max == electric(battery).getMaxCharge(), "capacity " + max);
        helper.assertTrue(!tool.getItem().shouldCauseBlockBreakReset(before, tool), "mining resets");

        ItemStack dying = tool.copy();
        ItemStack worn = ToolBattery.battery(dying);
        worn.set(StorageContent.WEAR.get(), new BatteryWear(0.9999999, 0));
        dying.set(StorageContent.TOOL_BATTERY.get(),
                net.minecraft.world.item.component.ItemContainerContents.fromItems(java.util.List.of(worn)));
        ToolHelper.damageItem(dying, player, 1);
        helper.assertTrue(electric(dying).getCharge() == 0 && electric(dying).getMaxCharge() == 0,
                "dead battery still holds " + electric(dying).getCharge());
        helper.assertTrue(Cells.dead(ToolBattery.battery(dying)), "not dead");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void theInstalledBatterySurvivesSaveAndSync(GameTestHelper helper) {
        ItemStack battery = charged(GTItems.BATTERY_LV_SODIUM.asStack(), 12_345);
        battery.set(StorageContent.WEAR.get(), new BatteryWear(0.25, 2));
        battery.set(DataComponents.CUSTOM_NAME, Component.literal("Spare"));
        ItemStack tool = swapped(helper, battery);
        ItemStack emptied = tool.copy();
        ToolBattery.remove(emptied);
        var registries = helper.getLevel().registryAccess();
        for (ItemStack stack : new ItemStack[] { tool, emptied }) {
            same(helper, stack, ItemStack.parse(registries, stack.save(registries)).orElseThrow());
            var buffer = new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), registries,
                    ConnectionType.NEOFORGE);
            ItemStack.STREAM_CODEC.encode(buffer, stack);
            same(helper, stack, ItemStack.STREAM_CODEC.decode(buffer));
        }
        helper.assertTrue(ToolBattery.swappable(emptied) && !ToolBattery.installed(emptied), "emptied");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void aBreakingToolReturnsTheBattery(GameTestHelper helper) {
        Player player = holding(helper, swapped(helper, charged(GTItems.BATTERY_LV_LITHIUM.asStack(), 100_000)));
        ItemStack tool = held(player);
        tool.setDamageValue(((IGTTool) tool.getItem()).getTotalMaxDurability(tool));
        long cost = (long) ((IGTTool) tool.getItem()).getToolStats().getToolDamagePerBlockBreak(tool) *
                ConfigHolder.INSTANCE.machines.energyUsageMultiplier;
        ItemStack copy = ItemStack.EMPTY;
        int blocks = 0;
        while (!held(player).isEmpty() && blocks < 1000) {
            copy = held(player).copy();
            held(player).getItem().mineBlock(held(player), helper.getLevel(), Blocks.STONE.defaultBlockState(),
                    helper.absolutePos(AT), player);
            blocks++;
        }
        helper.assertTrue(held(player).isEmpty(), "never broke");
        EventHooks.onPlayerDestroyItem(player, copy, InteractionHand.MAIN_HAND);
        ItemStack unit = held(player);
        helper.assertTrue(unit.is(GTItems.POWER_UNIT_LV.get()), "in hand " + unit);
        helper.assertTrue(electric(unit).getCharge() == 0 && electric(unit).getMaxCharge() == 0,
                "power unit " + electric(unit).getCharge() + "/" + electric(unit).getMaxCharge());
        int batteries = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (!stack.is(GTItems.BATTERY_LV_LITHIUM.get())) continue;
            batteries += stack.getCount();
            helper.assertTrue(electric(stack).getCharge() == 100_000 - blocks * cost,
                    electric(stack).getCharge() + " after " + blocks);
            helper.assertTrue(Cells.wear(stack).wear() > 0, "wear lost");
        }
        helper.assertTrue(batteries == 1, batteries + " batteries");
        helper.succeed();
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = BATCH)
    public static void craftingKeepsTheBattery(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        ItemStack tool = swapped(helper, charged(GTItems.BATTERY_LV_LITHIUM.asStack(), 70_000));
        tool.setDamageValue(5);

        CraftingInput head = CraftingInput.of(2, 1, java.util.List.of(tool.copy(),
                ChemicalHelper.get(TagPrefix.toolHeadDrill,
                        GTMaterialItems.TOOL_ITEMS.column(GTToolType.DRILL_LV).keySet().stream()
                                .filter(material -> material != ((IGTTool) tool.getItem()).getMaterial())
                                .findFirst().orElseThrow())));
        var replace = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, head, level);
        helper.assertTrue(replace.isPresent(), "no head replacement recipe");
        ItemStack replaced = replace.get().value().assemble(head, registries);
        helper.assertTrue(!replaced.is(tool.getItem()) && ToolBattery.installed(replaced) &&
                electric(replaced).getCharge() == 70_000, "replaced " + replaced.getComponentsPatch());
        ItemStack spent = tool.copy();
        spent.setDamageValue(((IGTTool) tool.getItem()).getTotalMaxDurability(spent));
        electric(spent).setCharge(1);
        CraftingInput last = CraftingInput.of(2, 1, java.util.List.of(spent, head.getItem(1)));
        helper.assertTrue(replace.get().value().getRemainingItems(last).stream().allMatch(ItemStack::isEmpty),
                "a second battery from the replaced tool");

        CraftingInput merge = CraftingInput.of(2, 1, java.util.List.of(tool.copy(), tool.copy()));
        helper.assertTrue(level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, merge, level).isEmpty(),
                "batteries merged away");

        ItemStack breaking = tool.copy();
        breaking.setDamageValue(((IGTTool) tool.getItem()).getTotalMaxDurability(breaking));
        electric(breaking).setCharge(1);
        ItemStack rest = breaking.getItem().getCraftingRemainingItem(breaking);
        helper.assertTrue(rest.is(GTItems.BATTERY_LV_LITHIUM.get()) && electric(rest).getCharge() == 0,
                "remainder " + rest);

        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        ItemStack plain = drill(0, 100_000);
        plain.setDamageValue(5);
        for (ItemStack second : new ItemStack[] { plain, tool }) {
            var menu = new GrindstoneMenu(0, player.getInventory());
            menu.getSlot(0).set(plain.copy());
            menu.getSlot(1).set(second.copy());
            boolean output = !menu.getSlot(2).getItem().isEmpty();
            helper.assertTrue(output == (second == plain), "grindstone gave " + output);
        }
        helper.succeed();
    }
}
