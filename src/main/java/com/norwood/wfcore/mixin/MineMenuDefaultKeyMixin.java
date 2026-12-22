package com.norwood.wfcore.mixin;

import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/** Stock default R = MineAssault reload. */
@SuppressWarnings("UnresolvedMixinReference")
@Mixin(targets = "com.girafi.minemenu.util.MineMenuKeybinds", remap = false)
public class MineMenuDefaultKeyMixin {

    @ModifyConstant(method = "<clinit>", constant = @Constant(intValue = GLFW.GLFW_KEY_R))
    private static int wfcore$defaultKey(int key) {
        return GLFW.GLFW_KEY_CAPS_LOCK;
    }
}
