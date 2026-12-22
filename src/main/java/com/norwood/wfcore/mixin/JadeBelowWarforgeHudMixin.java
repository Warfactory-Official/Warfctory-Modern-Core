package com.norwood.wfcore.mixin;

import com.flansmod.warforge.client.util.ScreenSpaceUtil;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.Rect2i;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * WarForge TOP column (siege, area, vein) joins the boss bars Jade moves below. Position only: {@code getBossBarRect}
 * itself also drives HIDE_TOOLTIP. Jade sets y = rect height => rect starts at 0.
 */
@SuppressWarnings("UnresolvedMixinReference")
@Mixin(targets = "snownee.jade.impl.ui.BoxElement", remap = false)
public class JadeBelowWarforgeHudMixin {

    private static final int WIDTH = 182;
    private static final int GAP = 2;

    @Nullable
    @ModifyExpressionValue(method = "updateExpectedRect",
            at = @At(value = "INVOKE", target = "Lsnownee/jade/util/ClientProxy;getBossBarRect()Lnet/minecraft/client/renderer/Rect2i;"))
    private Rect2i wfcore$belowWarforge(@Nullable Rect2i boss) {
        if (!ModList.get().isLoaded("warforge")) {
            return boss;
        }
        int bottom = ScreenSpaceUtil.currentY(ScreenSpaceUtil.ScreenPos.TOP);
        if (bottom <= 0 || boss != null && bottom + GAP <= boss.getHeight()) {
            return boss;
        }
        return new Rect2i((Minecraft.getInstance().getWindow().getGuiScaledWidth() - WIDTH) / 2, 0, WIDTH, bottom + GAP);
    }
}
