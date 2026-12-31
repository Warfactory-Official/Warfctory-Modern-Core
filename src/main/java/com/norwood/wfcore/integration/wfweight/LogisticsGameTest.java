package com.norwood.wfcore.integration.wfweight;

import java.util.List;
import java.util.function.ToIntFunction;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.GameType;

import com.gregtechceu.gtceu.api.item.datacomponents.LargeItemContent;
import com.gregtechceu.gtceu.api.transfer.item.IVirtualItemHandler;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;
import com.gregtechceu.gtceu.common.pipelike.item.longdistance.LDItemEndpointMachine;
import com.gregtechceu.gtceu.utils.GTTransferUtils;
import com.norwood.wfcore.WFCore;
import com.wf.combinedassault.cargo.HoldRules;
import com.wf.wfweight.api.WeightQueries;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageCells;
import appeng.helpers.WirelessTerminalMenuHost;
import appeng.items.tools.powered.WirelessTerminalItem;
import appeng.menu.locator.MenuLocators;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import net.neoforged.neoforge.items.ItemStackHandler;

/** AE2 parts pass vacuously without AE2 (compile-only here): put the pack's ae2, guideme, ae2things jars in the run's mods/. */
@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class LogisticsGameTest {

    private static final String ARENA = "powerline_arena";
    /** 5 kg in both the bundled and the pack weight table. */
    private static final double SHIELD = 5;

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(id)));
    }

    private static void weighs(GameTestHelper helper, ItemStack stack, double kg, String what) {
        double now = WeightQueries.weightOf(stack);
        helper.assertTrue(Math.abs(now - kg) < 1e-6, what + ": " + now + " kg, not " + kg);
    }

    private static boolean without(String mod) {
        if (ModList.get().isLoaded(mod)) {
            return false;
        }
        WFCore.LOGGER.warn("LogisticsGameTest: {} absent, not checked", mod);
        return true;
    }

    @GameTest(template = ARENA)
    public static void aQuantumChestWeighsItsContents(GameTestHelper helper) {
        ItemStack chest = GTMachines.SUPER_CHEST[1].asStack();
        weighs(helper, chest, 0, "empty chest");
        chest.set(GTDataComponents.LARGE_ITEM_CONTENT,
                new LargeItemContent(new ItemStack(Items.SHIELD), 300));
        weighs(helper, chest, 300 * SHIELD, "chest of 300 shields");
        chest.set(GTDataComponents.LARGE_ITEM_CONTENT,
                new LargeItemContent(new ItemStack(Items.COBBLESTONE), 4000));
        weighs(helper, chest, 0, "chest of cobblestone");
        helper.succeed();
    }

    private static ItemStack crated(ItemStack stack) {
        ItemStack box = new ItemStack(Items.SHULKER_BOX);
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(stack)));
        return box;
    }

    @GameTest(template = ARENA)
    public static void cratesOfOneSizeWeighTheirOwnContents(GameTestHelper helper) {
        ItemStack light = crated(new ItemStack(Items.COBBLESTONE));
        ItemStack heavy = crated(new ItemStack(Items.SHIELD));
        weighs(helper, light, 0, "crate of cobblestone");
        weighs(helper, heavy, SHIELD, "crate of a shield");
        weighs(helper, light, 0, "crate of cobblestone, again");
        weighs(helper, crated(light), 0, "crate in a crate");
        weighs(helper, crated(heavy), SHIELD, "shield two crates deep");
        ItemStack chest = GTMachines.SUPER_CHEST[1].asStack();
        chest.set(GTDataComponents.LARGE_ITEM_CONTENT, new LargeItemContent(light, 1));
        weighs(helper, chest, 0, "chest with a light crate");
        chest.set(GTDataComponents.LARGE_ITEM_CONTENT, new LargeItemContent(heavy, 1));
        weighs(helper, chest, SHIELD, "chest with a heavy crate");
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void longDistancePipesRefuseWeight(GameTestHelper helper) throws ReflectiveOperationException {
        ItemStackHandler far = new ItemStackHandler(4);
        IVirtualItemHandler end = endpoint(far);
        ItemStack shield = new ItemStack(Items.SHIELD);
        ItemStack stone = new ItemStack(Items.COBBLESTONE, 8);
        helper.assertTrue(end.insertItem(0, shield, false).getCount() == 1, "insertItem took a shield");
        helper.assertTrue(end.insertItemBundle(shield, false).getCount() == 1, "insertItemBundle took a shield");
        ((IItemHandlerModifiable) end).setStackInSlot(0, shield);
        ItemStackHandler near = new ItemStackHandler(2);
        near.setStackInSlot(0, shield.copy());
        near.setStackInSlot(1, stone.copy());
        ToIntFunction<ItemStack> all = stack -> 64;
        GTTransferUtils.stockInventoryItems(near, end, 64, all);
        for (int slot = 0; slot < far.getSlots(); slot++) {
            helper.assertFalse(far.getStackInSlot(slot).is(Items.SHIELD), "a shield went through");
        }
        helper.assertTrue(near.getStackInSlot(0).is(Items.SHIELD), "the shield vanished");
        helper.assertTrue(near.getStackInSlot(1).isEmpty(), "cobblestone stayed behind");
        helper.assertTrue(end.insertItem(1, stone.copy(), false).isEmpty(), "insertItem refused cobblestone");
        helper.succeed();
    }

    private static IVirtualItemHandler endpoint(IItemHandler far) throws ReflectiveOperationException {
        var made = Class.forName(LDItemEndpointMachine.class.getName() + "$ItemHandlerWrapper")
                .getDeclaredConstructor(IItemHandler.class);
        made.setAccessible(true);
        return (IVirtualItemHandler) made.newInstance(far);
    }

    /** defaultRequire => a load failure is a missed injection point. */
    @GameTest(template = ARENA)
    public static void gatedClassesLoad(GameTestHelper helper) throws ClassNotFoundException {
        Class.forName("com.gregtechceu.gtceu.common.cover.ender.EnderItemLinkCover");
        if (!without("ae2")) {
            for (String name : List.of("appeng.parts.p2p.ItemP2PTunnelPart$InputItemHandler",
                    "appeng.core.network.serverbound.FillCraftingGridFromRecipePacket")) {
                Class.forName(name);
            }
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void cellsWeighTheirContents(GameTestHelper helper) {
        if (!without("ae2")) {
            Ae2.cells(helper);
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void disksWeighTheirContents(GameTestHelper helper) {
        if (!without("ae2") && !without("ae2things")) {
            Ae2.disks(helper);
        }
        helper.succeed();
    }

    @GameTest(template = ARENA)
    public static void wirelessTerminalsMoveNoWeight(GameTestHelper helper) {
        if (!without("ae2")) {
            Ae2.wireless(helper);
        }
        helper.succeed();
    }

    private static final class Ae2 {

        private static final IActionSource NOBODY = IActionSource.empty();

        static long put(ItemStack cell, ItemStack what, long amount) {
            return StorageCells.getCellInventory(cell, null).insert(AEItemKey.of(what), amount, Actionable.MODULATE, NOBODY);
        }

        static void cells(GameTestHelper helper) {
            ItemStack cell = item("ae2:item_storage_cell_64k");
            weighs(helper, cell, 0, "empty cell");
            put(cell, new ItemStack(Items.COBBLESTONE), 1000);
            weighs(helper, cell, 0, "cell of cobblestone");
            helper.assertTrue(HoldRules.accepts(cell) && HoldRules.accepts(crated(cell)), "hold refused a cell of cobblestone");
            helper.assertTrue(put(cell, new ItemStack(Items.SHIELD), 100) == 100, "cell took no shields");
            weighs(helper, cell, 100 * SHIELD, "cell of 100 shields");
            weighs(helper, crated(cell), 100 * SHIELD, "crated cell");
            helper.assertFalse(HoldRules.accepts(cell), "hold took a cell of shields");
            helper.assertFalse(HoldRules.accepts(crated(cell)), "hold took a crated cell of shields");
            helper.assertTrue(HoldRules.accepts(new ItemStack(Items.SHIELD)) && HoldRules.accepts(crated(new ItemStack(Items.SHIELD))),
                    "hold refused loose shields");
        }

        static void disks(GameTestHelper helper) {
            ItemStack disk = item("ae2things:disk_drive_64k");
            weighs(helper, disk, 0, "empty disk");
            helper.assertTrue(put(disk, new ItemStack(Items.COBBLESTONE), 10) == 10, "disk took no cobblestone");
            weighs(helper, disk, 0, "disk of cobblestone");
            ItemStack box = crated(disk.copy());
            weighs(helper, box, 0, "crated disk of cobblestone");
            StorageCells.getCellInventory(disk, null).extract(AEItemKey.of(Items.COBBLESTONE), 9, Actionable.MODULATE, NOBODY);
            helper.assertTrue(put(disk, new ItemStack(Items.SHIELD), 9) == 9, "disk took no shields");
            weighs(helper, disk, 9 * SHIELD, "disk of 9 shields");
            weighs(helper, box, 9 * SHIELD, "crated disk, same components as before");
            helper.assertFalse(HoldRules.accepts(disk), "hold took a disk of shields");
        }

        static void wireless(GameTestHelper helper) {
            Player player = helper.makeMockPlayer(GameType.SURVIVAL);
            for (String id : List.of("ae2:wireless_terminal", "ae2:wireless_crafting_terminal")) {
                ItemStack terminal = item(id);
                player.setItemInHand(InteractionHand.MAIN_HAND, terminal);
                var host = new WirelessTerminalMenuHost<>((WirelessTerminalItem) terminal.getItem(), player,
                        MenuLocators.forHand(player, InteractionHand.MAIN_HAND), (p, menu) -> {});
                helper.assertTrue(host.getInventory() instanceof WirelessStorage, id + " reaches the network ungated");
            }
            MEStorage gated = new WirelessStorage(new MEStorage() {

                @Override
                public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
                    return amount;
                }

                @Override
                public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
                    return amount;
                }

                @Override
                public Component getDescription() {
                    return Component.empty();
                }
            });
            AEItemKey shield = AEItemKey.of(Items.SHIELD);
            AEItemKey stone = AEItemKey.of(Items.COBBLESTONE);
            helper.assertTrue(gated.extract(shield, 1, Actionable.MODULATE, NOBODY) == 0, "withdrew a shield");
            helper.assertTrue(gated.insert(shield, 1, Actionable.MODULATE, NOBODY) == 0, "deposited a shield");
            helper.assertTrue(gated.extract(stone, 64, Actionable.MODULATE, NOBODY) == 64
                    && gated.insert(stone, 64, Actionable.MODULATE, NOBODY) == 64, "cobblestone refused");
        }
    }
}
