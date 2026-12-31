package com.norwood.wfcore.bombcore;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** Use key held on a block: the client repeats the click every 4 ticks. */
final class Holds {

    private static final int GAP = 12;

    private record Hold(BlockPos pos, String action, long started, long last) {}

    private static final Map<UUID, Hold> HELD = new ConcurrentHashMap<>();

    private Holds() {}

    /** @return true once {@code action} has been held for {@code ticks} */
    static boolean held(Player player, BlockPos pos, String action, int ticks) {
        long now = player.level().getGameTime();
        Hold hold = HELD.get(player.getUUID());
        long started = hold != null && hold.pos.equals(pos) && hold.action.equals(action) && now - hold.last <= GAP
                ? hold.started : now;
        if (now - started >= ticks) {
            HELD.remove(player.getUUID());
            return true;
        }
        HELD.put(player.getUUID(), new Hold(pos.immutable(), action, started, now));
        player.displayClientMessage(Component.translatable("wfcore.bomb.hold." + action,
                (ticks - (now - started) + 19) / 20).withStyle(ChatFormatting.YELLOW), true);
        return false;
    }

    static void forget(Player player) {
        HELD.remove(player.getUUID());
    }
}
