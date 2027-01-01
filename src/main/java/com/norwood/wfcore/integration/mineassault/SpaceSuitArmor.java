package com.norwood.wfcore.integration.mineassault;

import com.mojang.serialization.Codec;
import com.norwood.wfcore.WFCore;
import com.wf.mineassault.pack.PackArmorItem;
import com.wf.mineassault.pack.api.feature.ArmorFeature;
import com.wf.mineassault.pack.api.feature.FeatureConfig;
import com.wf.mineassault.pack.api.feature.Features;
import com.wf.wflib.core.api.WFSystems;
import com.wf.wflib.spacesuit.api.SpaceSuit;
import com.wf.wflib.spacesuit.api.SpaceSuits;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import java.util.Set;

/** MineAssault armour with feature {@code wfcore:space_suit} = WFLib space suit. Class-loaded only with MineAssault. */
public final class SpaceSuitArmor {

    private static final ResourceLocation FEATURE = WFCore.id("space_suit");

    private SpaceSuitArmor() {}

    public static void install() {
        WFSystems.require(WFCore.MOD_ID, "wflib:spacesuit");
        Features.REGISTRY.register(FEATURE, new ArmorFeature<SpaceSuit>() {

            @Override
            public Codec<SpaceSuit> codec() {
                return SpaceSuit.CODEC;
            }

            @Override
            public Set<Target> targets() {
                return Set.of(Target.ARMOR);
            }
        });
        SpaceSuits.SOURCES.register(FEATURE, 0, SpaceSuitArmor::of);
    }

    @Nullable
    private static SpaceSuit of(ItemStack stack) {
        if (!(stack.getItem() instanceof PackArmorItem armor)) return null;
        FeatureConfig feature = armor.def().features().get(FEATURE);
        return feature == null ? null : (SpaceSuit) feature.config();
    }
}
