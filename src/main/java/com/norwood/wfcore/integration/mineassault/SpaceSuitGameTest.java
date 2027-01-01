package com.norwood.wfcore.integration.mineassault;

import com.norwood.wfcore.WFCore;
import com.wf.wflib.armor.api.ArmorProfiles;
import com.wf.wflib.spacesuit.api.SpaceSuit;
import com.wf.wflib.spacesuit.api.SpaceSuits;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SpaceSuitGameTest {

    private SpaceSuitGameTest() {}

    @GameTest(template = "powerline_arena", batch = "space_suits")
    public static void thePackSuitsAreSpaceSuits(GameTestHelper helper) {
        helper.assertTrue(ModList.get().isLoaded("mineassault"), "MineAssault in the test run");
        suit(helper, "cabin");
        suit(helper, "spacewalk");
        helper.assertTrue(SpaceSuits.of(new ItemStack(Items.IRON_CHESTPLATE)) == null, "iron is no space suit");
        helper.succeed();
    }

    private static SpaceSuit suit(GameTestHelper helper, String name) {
        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(WFCore.id("suit/" + name)));
        SpaceSuit suit = SpaceSuits.of(stack);
        helper.assertTrue(suit != null, name + " is no space suit: " + stack);
        helper.assertTrue(ArmorProfiles.specFor(stack).sealed(), name + " does not leak when holed");
        return suit;
    }
}
