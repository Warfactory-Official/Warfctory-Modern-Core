package com.norwood.wfcore.client.preview;

import com.mojang.blaze3d.platform.InputConstants;
import com.norwood.wfcore.WFCore;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.norwood.wfcore.common.worldgen.preview.PreviewCommands;
import com.norwood.wfcore.common.worldgen.preview.PreviewEngine;
import com.norwood.wfcore.common.worldgen.preview.PreviewNet;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/** In-game entry: key (unbound by default) + {@code /wfpreview}. Singleplayer = local engine, else server. */
@EventBusSubscriber(modid = WFCore.MOD_ID, value = Dist.CLIENT)
public final class PreviewClient {

    public static final KeyMapping KEY = new KeyMapping("key.wfcore.worldgen_preview", InputConstants.Type.KEYSYM,
            InputConstants.UNKNOWN.getValue(), "key.categories.wfcore");
    private static boolean openNextTick;
    private static boolean editNextTick;
    private static GpuCheck check;

    private PreviewClient() {}

    @SubscribeEvent
    public static void onKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY);
    }

    @SubscribeEvent
    public static void onCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("wfpreview").executes(c -> {
            openNextTick = true;
            return 1;
        }).then(Commands.literal("edit").executes(c -> {
            editNextTick = true;
            return 1;
        })).then(Commands.literal("gpucheck").executes(c -> gpucheck(0, 8, PreviewEngine.NO_FIELD))
                .then(Commands.argument("level", IntegerArgumentType.integer(0, 12))
                        .executes(c -> gpucheck(IntegerArgumentType.getInteger(c, "level"), 8, PreviewEngine.NO_FIELD))
                        .then(Commands.argument("field", StringArgumentType.greedyString())
                                .executes(c -> gpucheck(IntegerArgumentType.getInteger(c, "level"), 8,
                                        StringArgumentType.getString(c, "field")))))));
    }

    private static int gpucheck(int level, int tiles, String field) {
        if (Minecraft.getInstance().getSingleplayerServer() == null) {
            return 0;
        }
        check = new GpuCheck(level, tiles, field, PreviewEngine.SURFACE);
        return 1;
    }

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY.consumeClick()) {
            openNextTick = true;
        }
        if (check != null) {
            check.step(mc);
            if (check.done) {
                check = null;
            }
        }
        if (openNextTick && mc.screen == null) {
            openNextTick = false;
            open(mc);
        }
        if (editNextTick && mc.screen == null) {
            editNextTick = false;
            edit(mc);
        }
    }

    /** Singleplayer: wfworld editor over this world's packs (what-if; export/save only). */
    static void edit(Minecraft mc) {
        if (mc.getSingleplayerServer() == null || mc.player == null) {
            if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal("wfworld editor needs singleplayer"), false);
            }
            return;
        }
        try {
            mc.setScreen(new com.norwood.wfcore.client.preview.editor.WfEditorScreen(null,
                    com.norwood.wfcore.common.worldgen.wfworld.live.WfBase.server(mc.getSingleplayerServer()), null));
        } catch (RuntimeException e) {
            WFCore.LOGGER.error("wfworld editor failed to open", e);
            mc.player.displayClientMessage(Component.literal("wfworld editor: " + e.getMessage()), false);
        }
    }

    static void open(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            return;
        }
        double[] player = { mc.player.getX(), mc.player.getZ() };
        var dimension = mc.level.dimension();
        PreviewBackend backend;
        if (mc.getSingleplayerServer() != null) {
            ServerLevel level = mc.getSingleplayerServer().getLevel(dimension);
            if (level == null) {
                return;
            }
            backend = new LocalBackend(() -> PreviewCommands.engine(level), true);
        } else if (mc.getConnection() != null && mc.getConnection().hasChannel(PreviewNet.Open.TYPE)) {
            backend = new RemoteBackend(dimension.location());
        } else {
            mc.player.displayClientMessage(Component.literal("Server has no wfcore worldgen preview"), false);
            return;
        }
        mc.setScreen(new WorldPreviewScreen(null, backend, mc.level.registryAccess(), null, player,
                mc.player.hasPermissions(2)));
    }
}
