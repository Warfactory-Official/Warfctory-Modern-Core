package com.norwood.wfcore.reactor;

import com.gregtechceu.gtceu.api.data.chemical.ChemicalHelper;
import com.gregtechceu.gtceu.api.data.chemical.material.Material;
import com.gregtechceu.gtceu.api.data.tag.TagPrefix;
import com.gregtechceu.gtceu.common.data.GTMaterials;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.norwood.wfcore.WFCore;
import com.wf.wflib.hazard.api.HazardRules;

@GameTestHolder(WFCore.MOD_ID)
@PrefixGameTestTemplate(false)
public class MaterialRadiationGameTest {

    private static void expect(GameTestHelper helper, TagPrefix form, Material material, double rad) {
        ItemStack stack = ChemicalHelper.get(form, material);
        double found = HazardRules.getRawRadsFromStack(stack);
        helper.assertTrue(!stack.isEmpty() && Math.abs(found - rad) < 1e-6, stack + ": " + found + ", not " + rad);
    }

    @GameTest(template = ReactorTestRig.ARENA, batch = "material_radiation", timeoutTicks = 20)
    public static void gregtechMaterialsRadiate(GameTestHelper helper) {
        expect(helper, TagPrefix.ingot.get(), GTMaterials.NaquadahEnriched.get(), 1);
        expect(helper, TagPrefix.dust.get(), GTMaterials.Naquadria.get(), 5);
        expect(helper, TagPrefix.dust.get(), GTMaterials.Uranium235.get(), 3);
        expect(helper, TagPrefix.ingot.get(), GTMaterials.Plutonium239.get(), 5);
        expect(helper, TagPrefix.nugget.get(), GTMaterials.Plutonium241.get(), 25 / 9D);
        expect(helper, TagPrefix.rawOre.get(), GTMaterials.Uraninite.get(), 0.35);
        expect(helper, TagPrefix.rawOre.get(), GTMaterials.Naquadah.get(), 0);
        helper.succeed();
    }
}
