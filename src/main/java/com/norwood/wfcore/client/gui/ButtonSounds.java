package com.norwood.wfcore.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import com.norwood.wfcore.WFCore;

/** Hover and release for buttons; the pack defines both events and overrides {@code ui.button.click}. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class ButtonSounds {
    private static final SoundEvent HOVER = event("ui.button.hover");
    private static final SoundEvent RELEASE = event("ui.button.release");

    @Nullable
    private static ScreenRectangle hovered;
    private static int lastX, lastY;
    private static boolean pressing, clicked;

    private ButtonSounds() {}

    /** Bounds, not identity: screens that rebuild their widgets must not repeat the sound. */
    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post event) {
        int x = event.getMouseX(), y = event.getMouseY();
        boolean moved = x != lastX || y != lastY;
        lastX = x;
        lastY = y;
        ScreenRectangle now = buttonAt(event.getScreen(), x, y);
        if (now != null && moved && !now.equals(hovered)) {
            play(HOVER);
        }
        hovered = now;
    }

    /** Before the screen sees the button: sliders click on release and must not arm. */
    @SubscribeEvent
    public static void onMouse(InputEvent.MouseButton.Pre event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return;
        }
        pressing = event.getAction() == GLFW.GLFW_PRESS;
        if (!pressing && clicked) {
            play(RELEASE);
        }
        clicked = false;
    }

    @SubscribeEvent
    public static void onSound(PlaySoundEvent event) {
        if (pressing && event.getOriginalSound().getLocation().equals(SoundEvents.UI_BUTTON_CLICK.value().getLocation())) {
            clicked = true;
        }
    }

    @Nullable
    private static ScreenRectangle buttonAt(ContainerEventHandler parent, int x, int y) {
        for (GuiEventListener child : parent.children()) {
            // isHovered: respects list scissor. isMouseOver: stale isHovered on rows no longer rendered.
            if ((child instanceof AbstractButton || child instanceof AbstractSliderButton)
                    && ((AbstractWidget) child).isHovered() && child.isMouseOver(x, y)) {
                return child.getRectangle();
            }
            if (child instanceof ContainerEventHandler nested) {
                ScreenRectangle found = buttonAt(nested, x, y);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void play(SoundEvent sound) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F));
    }

    private static SoundEvent event(String path) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("wf2", path));
    }
}
