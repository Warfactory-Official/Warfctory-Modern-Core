package com.norwood.wfcore.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {

    @Mutable
    @Accessor("defaultKey")
    void wfcore$setDefaultKey(InputConstants.Key key);

    @Mutable
    @Accessor(value = "keyModifierDefault", remap = false)
    void wfcore$setDefaultModifier(KeyModifier modifier);
}
