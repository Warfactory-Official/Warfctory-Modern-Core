package com.norwood.wfcore.common.machine;

import java.util.UUID;

import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.bombcore.BombConfig;
import com.norwood.wfcore.common.data.WFMachines;
import com.norwood.wfcore.common.data.WFMissiles;
import com.norwood.wfcore.common.data.WFRecipeTypes;
import com.norwood.wfcore.reactor.ReactorTestRig;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class MissileFactoryGameTest {

    private static final BlockPos AT = new BlockPos(5, 3, 5);

    @GameTest(template = ReactorTestRig.ARENA)
    public static void smallNukesStopAtTheLimit(GameTestHelper helper) {
        helper.setBlock(AT, WFMachines.MISSILE_FACTORY.getBlock().defaultBlockState());
        helper.setBlock(AT.east(3), WFMachines.MISSILE_FACTORY.getBlock().defaultBlockState());
        MissileFactoryMachine a = helper.getBlockEntity(AT);
        MissileFactoryMachine b = helper.getBlockEntity(AT.east(3));
        UUID owner = UUID.randomUUID();
        a.setOwnerUUID(owner);
        b.setOwnerUUID(owner);
        GTRecipe nuke = WFRecipeTypes.MISSILE_FACTORY.recipeBuilder(WFCore.id("nuke_limit_test"))
                .outputItems(WFMissiles.MININUKE.asStack()).duration(20).EUt(2).build();
        int limit = BombConfig.SMALL_NUKES.get();
        for (int i = 0; i < limit; i++) {
            helper.assertTrue(a.beforeWorking(nuke), "refused below the limit: " + i);
            a.missileStore.storage.insertItem(0, WFMissiles.MININUKE.asStack(), false);
        }
        helper.assertFalse(a.beforeWorking(nuke), "own factory went over the limit");
        helper.assertFalse(b.beforeWorking(nuke), "a second factory went over the limit");
        helper.assertFalse(a.extractMissile("wfcore:missile_mininuke").isEmpty(), "nothing to launch");
        helper.assertTrue(b.beforeWorking(nuke), "a launch freed no place");
        helper.assertFalse(a.beforeWorking(nuke), "a nuke in production is not counted");
        b.onMachineDestroyed();
        helper.assertTrue(a.beforeWorking(nuke), "a lost factory kept its count");
        helper.succeed();
    }
}
