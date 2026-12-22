package com.norwood.wfcore.mixin;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.server.packs.resources.ReloadInstance;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.norwood.wfcore.client.title.LoadingArt;

import java.util.Optional;
import java.util.function.Consumer;

@Mixin(LoadingOverlay.class)
public class LoadingOverlayMixin {
    @Final
    @Shadow
    private ReloadInstance reload;
    @Final
    @Shadow
    private Consumer<Optional<Throwable>> onFinish;
    @Final
    @Shadow
    private boolean fadeIn;
    @Unique
    private LoadingArt wfcore$art;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void wfcore$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (wfcore$art == null) {
            wfcore$art = new LoadingArt((Overlay) (Object) this, reload, onFinish, fadeIn, () -> {
            });
        }
        wfcore$art.render(graphics, mouseX, mouseY, partialTick);
        ci.cancel();
    }
}
