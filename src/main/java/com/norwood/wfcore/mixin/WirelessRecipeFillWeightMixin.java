package com.norwood.wfcore.mixin;

import net.minecraft.server.level.ServerPlayer;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.norwood.wfcore.integration.wfweight.WirelessStorage;

import appeng.api.storage.MEStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Recipe fill reads the grid's storage, not the terminal host's. */
@Mixin(targets = "appeng.core.network.serverbound.FillCraftingGridFromRecipePacket", remap = false)
public class WirelessRecipeFillWeightMixin {

    @ModifyExpressionValue(
            method = "handleOnServer",
            at = @At(
                    value = "INVOKE",
                    target = "Lappeng/api/networking/storage/IStorageService;getInventory()Lappeng/api/storage/MEStorage;"))
    private MEStorage wfcore$excludeWeighted(MEStorage network, ServerPlayer player) {
        return WirelessStorage.isWireless(player.containerMenu) ? new WirelessStorage(network) : network;
    }
}
