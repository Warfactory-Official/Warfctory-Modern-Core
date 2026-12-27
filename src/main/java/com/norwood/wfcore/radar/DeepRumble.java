package com.norwood.wfcore.radar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.Map;
import java.util.WeakHashMap;

/** What a player deep in a running deep scan hears; carries nothing about the scanner. */
public final class DeepRumble {

    public static final int MIN_GAP = 1200, MAX_GAP = 2400;
    private static final float VOLUME = 0.25F, PITCH = 0.5F;

    /** Several scanners do not add up. */
    private static final Map<ServerPlayer, Long> LAST = new WeakHashMap<>();

    private DeepRumble() {}

    public static boolean reaches(RadarProfile profile, BlockPos scanner, BlockPos player, int seaLevel) {
        long dx = player.getX() - scanner.getX(), dz = player.getZ() - scanner.getZ();
        return (profile.range() == 0 || dx * dx + dz * dz <= (long) profile.range() * profile.range())
                && profile.weight(player.getY(), seaLevel) > 0;
    }

    public static synchronized void send(ServerLevel level, BlockPos scanner, RadarProfile profile) {
        long now = level.getGameTime();
        for (ServerPlayer player : level.players()) {
            Long last = LAST.get(player);
            if ((last == null || now - last >= MIN_GAP)
                    && reaches(profile, scanner, player.blockPosition(), level.getSeaLevel())) {
                LAST.put(player, now);
                player.playNotifySound(SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.AMBIENT, VOLUME, PITCH);
            }
        }
    }
}
