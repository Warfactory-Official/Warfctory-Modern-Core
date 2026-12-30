package com.norwood.wfcore.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.CommonHooks;

import com.gregtechceu.gtceu.api.capability.IElectricItem;
import com.gregtechceu.gtceu.api.item.tool.ToolHelper;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.norwood.wfcore.power.storage.ToolBattery;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ToolHelper.class, remap = false)
public abstract class StorageToolHelperMixin {

    private static final String DAMAGE = "damageItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;I)V";

    @WrapOperation(method = DAMAGE,
                   at = @At(value = "INVOKE",
                            target = "Lcom/gregtechceu/gtceu/api/capability/IElectricItem;discharge(JIZZZ)J"))
    private static long wfcore$wear(IElectricItem item, long amount, int tier, boolean ignoreLimit,
                                    boolean externally, boolean simulate, Operation<Long> original,
                                    @Local(argsOnly = true) ItemStack stack,
                                    @Local(argsOnly = true) LivingEntity user) {
        long before = item.getCharge();
        long drawn = original.call(item, amount, tier, ignoreLimit, externally, simulate);
        if (drawn > 0) ToolBattery.drawn(stack, drawn, before, user);
        return drawn;
    }

    /** Crafting breaks a copy, see {@link StorageToolItemMixin}. */
    @Inject(method = DAMAGE, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/ItemStack;shrink(I)V"))
    private static void wfcore$broken(ItemStack stack, LivingEntity user, int damage, CallbackInfo ci) {
        if (user == null || user.level().isClientSide || CommonHooks.getCraftingPlayer() != null) return;
        ItemStack battery = ToolBattery.remove(stack);
        if (battery.isEmpty()) return;
        if (user instanceof Player player) {
            player.getInventory().placeItemBackInInventory(battery);
        } else {
            user.spawnAtLocation(battery);
        }
    }
}
