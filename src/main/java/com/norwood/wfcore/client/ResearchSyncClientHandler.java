package com.norwood.wfcore.client;

import net.minecraft.network.Connection;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.research.ResearchSyncMessage;


@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class ResearchSyncClientHandler {

    private ResearchSyncClientHandler() {}

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        Connection connection = event.getConnection();
        // null: fired by every world load, before there is a connection
        if (connection != null && !connection.isMemoryConnection()) {
            ResearchSyncMessage.restoreLocal();
        }
    }
}
