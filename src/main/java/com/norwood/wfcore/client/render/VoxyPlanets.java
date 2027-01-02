package com.norwood.wfcore.client.render;

import com.norwood.wfcore.WFCore;
import com.wf.wflib.core.api.Ground;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Voxy's far land is flat: on a planet, whose far land curves away, it stands in the sky. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class VoxyPlanets {

    private static ClientLevel seen;
    private static boolean planet;

    private VoxyPlanets() {
    }

    public static boolean onPlanet() {
        var level = Minecraft.getInstance().level;
        return level != null && Ground.of(level) != Ground.FLAT;
    }

    /** On joining, the planet's shape comes after the level and Voxy's renderer: made anew then. */
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        var level = Minecraft.getInstance().level;
        boolean now = onPlanet();
        if (now && !planet && (seen == null || seen == level) && ModList.get().isLoaded("voxy")) {
            Minecraft.getInstance().levelRenderer.allChanged();
        }
        seen = level;
        planet = now;
    }
}
