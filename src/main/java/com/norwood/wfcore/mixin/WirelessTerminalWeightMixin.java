package com.norwood.wfcore.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.norwood.wfcore.integration.wfweight.WirelessStorage;

import appeng.api.storage.MEStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "appeng.helpers.WirelessTerminalMenuHost", remap = false)
public class WirelessTerminalWeightMixin {

    @ModifyReturnValue(method = "getInventory()Lappeng/api/storage/MEStorage;", at = @At("RETURN"))
    private MEStorage wfcore$excludeWeighted(MEStorage network) {
        return new WirelessStorage(network);
    }
}
