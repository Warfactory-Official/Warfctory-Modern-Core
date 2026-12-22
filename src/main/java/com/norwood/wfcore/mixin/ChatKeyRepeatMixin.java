package com.norwood.wfcore.mixin;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Chat on Enter: a held key's repeats close the chat it opened, then reopen it. */
@Mixin(KeyboardHandler.class)
public class ChatKeyRepeatMixin {

    @Final
    @Shadow
    private Minecraft minecraft;

    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void wfcore$dropChatRepeat(long window, int key, int scanCode, int action, int modifiers, CallbackInfo ci) {
        if (action == GLFW.GLFW_REPEAT && (minecraft.screen == null || minecraft.screen instanceof ChatScreen)
                && minecraft.options.keyChat.matches(key, scanCode)) {
            ci.cancel();
        }
    }
}
