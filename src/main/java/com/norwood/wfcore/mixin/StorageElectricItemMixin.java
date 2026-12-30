package com.norwood.wfcore.mixin;

import net.minecraft.world.item.ItemStack;

import com.gregtechceu.gtceu.api.item.capability.ElectricItem;

import com.norwood.wfcore.power.storage.Cells;
import com.norwood.wfcore.power.storage.ToolBattery;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ElectricItem.class, remap = false)
public abstract class StorageElectricItemMixin {

    @Shadow
    protected ItemStack container;
    @Shadow
    @Final
    protected int tier;
    @Shadow
    @Final
    protected boolean chargeable;
    @Shadow
    @Final
    protected boolean canProvideEnergyExternally;

    @Shadow
    public abstract long getMaxCharge();

    @Inject(method = "getMaxCharge", at = @At("RETURN"), cancellable = true)
    private void wfcore$size(CallbackInfoReturnable<Long> cir) {
        cir.setReturnValue(Cells.maxCharge(container, cir.getReturnValueJ(), tier,
                chargeable && canProvideEnergyExternally));
    }

    @Inject(method = "getCharge", at = @At("RETURN"), cancellable = true)
    private void wfcore$held(CallbackInfoReturnable<Long> cir) {
        long charge = cir.getReturnValueJ();
        if (charge > 0) cir.setReturnValue(Cells.dead(container) ? 0 : Math.min(charge, getMaxCharge()));
    }

    @Inject(method = "charge", at = @At("HEAD"), cancellable = true)
    private void wfcore$dead(long amount, int chargerTier, boolean ignoreTransferLimit, boolean simulate,
                             CallbackInfoReturnable<Long> cir) {
        if (Cells.dead(container) || amount != Long.MAX_VALUE && ToolBattery.singleUse(container)) {
            cir.setReturnValue(0L);
        }
    }

    @Inject(method = "chargeable", at = @At("HEAD"), cancellable = true)
    private void wfcore$singleUse(CallbackInfoReturnable<Boolean> cir) {
        if (ToolBattery.singleUse(container)) cir.setReturnValue(false);
    }
}
