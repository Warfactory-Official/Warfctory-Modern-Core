package com.norwood.wfcore.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.mixin.KeyMappingAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.settings.KeyModifier;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/**
 * Pack defaults of vanilla and third-party keys, and the default Mine Menu. {@code options.txt} is read again after mod loading,
 * so saved bindings win.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class WFKeyDefaults {

    private static final Map<String, String> DEFAULTS = Map.ofEntries(
            Map.entry("key.inventory", "key.keyboard.tab"),
            Map.entry("key.drop", "key.keyboard.z"),
            Map.entry("key.chat", "key.keyboard.enter"),
            Map.entry("key.playerlist", "key.keyboard.unknown"),
            Map.entry("key.open_menu", "key.keyboard.caps.lock"),
            Map.entry("key.journeymap.map_toggle_alt", "key.keyboard.m"),
            Map.entry("key.advancements", "key.keyboard.unknown"),
            Map.entry("key.socialInteractions", "key.keyboard.unknown"),
            Map.entry("key.corpse.death_history", "key.keyboard.unknown"),
            Map.entry("key.fbp.open_settings", "key.keyboard.unknown"),
            Map.entry("key.fbp.freeze_particles", "key.keyboard.unknown"),
            Map.entry("key.fbp.add_to_blacklist", "key.keyboard.unknown"),
            Map.entry("dsurround.text.keybind.modConfigurationMenu", "key.keyboard.unknown"),
            Map.entry("key.kubejs.kubedex", "key.keyboard.unknown"),
            Map.entry("placebo.toggleTrails", "key.keyboard.unknown"),
            Map.entry("placebo.toggleWings", "key.keyboard.unknown"),
            Map.entry("key.jade.config", "key.keyboard.unknown"),
            Map.entry("key.jade.show_overlay", "key.keyboard.unknown"),
            Map.entry("key.jade.toggle_liquid", "key.keyboard.unknown"),
            Map.entry("key.jade.show_recipes", "key.keyboard.unknown"),
            Map.entry("key.jade.show_uses", "key.keyboard.unknown"),
            Map.entry("key.jade.narrate", "key.keyboard.unknown"),
            Map.entry("key.journeymap.minimap_preset", "key.keyboard.unknown"),
            Map.entry("key.journeymap.toggle_entity_names", "key.keyboard.unknown"),
            Map.entry("key.journeymap.zoom_in", "key.keyboard.unknown"),
            Map.entry("key.journeymap.zoom_out", "key.keyboard.unknown"),
            Map.entry("key.journeymap.fullscreen_waypoints", "key.keyboard.unknown"),
            Map.entry("key.journeymap.create_waypoint", "key.keyboard.unknown"),
            Map.entry("key.journeymap.minimap_type", "key.keyboard.unknown"),
            Map.entry("key.journeymap.minimap_toggle_alt", "key.keyboard.unknown"),
            Map.entry("key.mute_microphone", "key.keyboard.unknown"),
            Map.entry("key.disable_voice_chat", "key.keyboard.unknown"),
            Map.entry("key.hide_icons", "key.keyboard.unknown"),
            Map.entry("key.voice_chat", "key.keyboard.unknown"),
            Map.entry("key.voice_chat_group", "key.keyboard.unknown"),
            Map.entry("gtceu.key.enable_night_vision", "key.keyboard.unknown"),
            Map.entry("gtceu.key.enable_jetpack", "key.keyboard.unknown"),
            Map.entry("gtceu.key.tool_aoe_change", "key.keyboard.unknown"),
            Map.entry("gtceu.key.modular_item_gui", "key.keyboard.unknown"),
            Map.entry("gtceu.key.armor_hover", "key.keyboard.unknown"));

    private WFKeyDefaults() {
    }

    @SubscribeEvent
    public static void onLoadComplete(FMLLoadCompleteEvent event) {
        event.enqueueWork(() -> {
            for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
                String key = DEFAULTS.get(mapping.getName());
                if (key != null) {
                    KeyMappingAccessor accessor = (KeyMappingAccessor) mapping;
                    accessor.wfcore$setDefaultKey(InputConstants.getKey(key));
                    accessor.wfcore$setDefaultModifier(KeyModifier.NONE);
                    mapping.setToDefault();
                }
            }
            KeyMapping.resetMapping();
        });
    }

    /** Seeds only the global file, only when absent: Mine Menu copies it to each world and server. */
    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        if (!ModList.get().isLoaded("minemenu")) {
            return;
        }
        Path menu = FMLPaths.GAMEDIR.get().resolve("minemenu/menu.json");
        if (Files.exists(menu)) {
            return;
        }
        try (InputStream in = WFKeyDefaults.class.getResourceAsStream("/assets/wfcore/minemenu/menu.json")) {
            Files.createDirectories(menu.getParent());
            Files.copy(in, menu);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
