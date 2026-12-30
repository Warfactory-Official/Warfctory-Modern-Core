package com.norwood.wfcore.client.render.gltf;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

import com.norwood.wfcore.WFCore;
import com.wf.gemrender.direct.DirectScope;

import java.util.ArrayList;
import java.util.List;

/** GemRender's own blended draws come after weather, over every flame and smoke in front of them. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
final class Panes {

    private static final List<Runnable> WAITING = new ArrayList<>();

    private Panes() {}

    static void add(Runnable draw) {
        WAITING.add(draw);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || WAITING.isEmpty()) return;
        try (DirectScope scope = DirectScope.open(false)) {
            WAITING.forEach(Runnable::run);
            scope.flush();
        }
        WAITING.clear();
    }
}
