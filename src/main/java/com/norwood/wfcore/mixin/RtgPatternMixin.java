package com.norwood.wfcore.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;

import com.norwood.wfcore.power.rtg.RtgPatterns;
import com.norwood.wfcore.power.rtg.RtgWhitelist;

/** Whitelisted multiblocks take an RTG hatch where they take energy hatches. */
@Mixin(value = MultiblockControllerMachine.class, remap = false)
public class RtgPatternMixin {

    @Inject(method = "createStructurePatterns", at = @At("TAIL"))
    private void wfcore$takeRtgHatches(CallbackInfo ci) {
        MultiblockControllerMachine self = (MultiblockControllerMachine) (Object) this;
        if (RtgWhitelist.allows(self.getDefinition().getId())) {
            self.getStructurePatterns().values().forEach(RtgPatterns::widen);
        }
    }
}
