package com.norwood.wfcore.lifesupport;

import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.mojang.authlib.GameProfile;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.pressuretank.PressureTank;
import com.wf.wflib.backpack.api.BackpackContainer;
import com.wf.wflib.backpack.api.WornGear;
import com.wf.wflib.spacesuit.api.SuitFeed;

import java.util.UUID;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LifeSupportPackGameTest {

    private LifeSupportPackGameTest() {}

    private static ItemStack tank(FluidStack fluid) {
        var handler = FluidUtil.getFluidHandler(PressureTank.ITEM.asStack()).orElseThrow();
        handler.fill(fluid, FluidAction.EXECUTE);
        return handler.getContainer();
    }

    @GameTest(template = "powerline_arena", batch = "life_support_pack")
    public static void itsTankSlotsFeedAndItsCargoDoesNot(GameTestHelper helper) {
        var player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "pack"));
        helper.assertTrue(SuitFeed.of(player) == null, "no pack worn");
        WornGear.BACKPACK.setWorn(player, LifeSupportPack.ITEM.asStack());
        BackpackContainer pack = WornGear.BACKPACK.container(player);
        ItemStack oxygen = tank(GTMaterials.Oxygen.getFluid(PressureTank.CAPACITY)), methane = tank(GTMaterials.Methane.getFluid(PressureTank.CAPACITY));
        helper.assertTrue(pack.canPlace(0, oxygen) && pack.canPlace(1, PressureTank.ITEM.asStack()) && !pack.canPlace(0, methane), "oxygen slots");
        helper.assertTrue(pack.canPlace(2, methane) && !pack.canPlace(2, oxygen) && !pack.canPlace(2, new ItemStack(Items.WATER_BUCKET)), "methane slot");
        helper.assertTrue(pack.canPlace(3, oxygen) && pack.canPlace(3, new ItemStack(Items.TORCH)), "cargo takes anything");

        pack.setItem(0, tank(GTMaterials.Oxygen.getFluid(1000)));
        pack.setItem(1, oxygen.copy());
        pack.setItem(2, methane.copy());
        pack.setItem(3, oxygen.copy());
        SuitFeed feed = SuitFeed.of(player);
        var supply = feed.supply();
        helper.assertTrue(feed.held(supply.air()) == 1000 + PressureTank.CAPACITY, "the spare in the cargo is not breathed: " + feed.held(supply.air()));
        helper.assertTrue(feed.draw(supply.air(), 3000) == 3000, "drawn across both tanks");
        helper.assertTrue(PressureTank.contents(pack.getItem(0)).isEmpty() &&
                PressureTank.contents(pack.getItem(1)).getAmount() == PressureTank.CAPACITY - 2000, "first tank first");
        helper.assertTrue(feed.draw(supply.fuel(), 2 * PressureTank.CAPACITY) == PressureTank.CAPACITY && feed.thrustSeconds() == 0, "methane gone, no thrust");
        helper.assertTrue(PressureTank.contents(WornGear.BACKPACK.contents(WornGear.BACKPACK.worn(player)).get(1)).getAmount() == PressureTank.CAPACITY - 2000, "kept on the worn stack");
        helper.succeed();
    }
}
