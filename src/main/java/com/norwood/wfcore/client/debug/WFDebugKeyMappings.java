package com.norwood.wfcore.client.debug;

import net.minecraft.client.KeyMapping;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import com.mojang.blaze3d.platform.InputConstants;
import com.norwood.wfcore.WFCore;

/** {@link ModelTransformDebug} and {@code DrillScanDebugRenderer} keys; unbound. */
@EventBusSubscriber(modid = WFCore.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class WFDebugKeyMappings {

    private static final String CATEGORY = "key.categories.wfcore.debug";

    public static final KeyMapping TOGGLE = key("toggle");
    public static final KeyMapping X_NEG = key("x_neg");
    public static final KeyMapping X_POS = key("x_pos");
    public static final KeyMapping Y_POS = key("y_pos");
    public static final KeyMapping Y_NEG = key("y_neg");
    public static final KeyMapping Z_NEG = key("z_neg");
    public static final KeyMapping Z_POS = key("z_pos");
    public static final KeyMapping CYCLE_STEP = key("cycle_step");
    public static final KeyMapping MODE = key("mode");
    public static final KeyMapping EXPORT = key("export");
    public static final KeyMapping RESET = key("reset");
    public static final KeyMapping TOGGLE_DRILL_SCAN = key("toggle_drill_scan");

    private static KeyMapping key(String id) {
        return new KeyMapping("key.wfcore.debug." + id, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), CATEGORY);
    }

    @SubscribeEvent
    public static void onRegister(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
        event.register(X_NEG);
        event.register(X_POS);
        event.register(Y_POS);
        event.register(Y_NEG);
        event.register(Z_NEG);
        event.register(Z_POS);
        event.register(CYCLE_STEP);
        event.register(MODE);
        event.register(EXPORT);
        event.register(RESET);
        event.register(TOGGLE_DRILL_SCAN);
    }
}
