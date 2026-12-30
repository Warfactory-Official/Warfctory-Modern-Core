package com.norwood.wfcore.screen;

import java.util.Arrays;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

/** Between a machine and its screens, which may tick on other threads, in other dimensions, at any distance. */
public final class ScreenFeed {

    private static final int EVERY = 10, SECOND = 20, STALE = 40, FORGOTTEN = 100, MINUTE = 100;
    private static final Map<GlobalPos, ScreenFeed> OPEN = new ConcurrentHashMap<>();

    private record Picture(CompoundTag data, int at) {}

    private final Queue<Integer> presses = new ConcurrentLinkedQueue<>();
    private volatile int wanted;
    @Nullable
    private volatile Picture picture;
    private byte[] trend = new byte[0];

    private ScreenFeed() {}

    static void clear() {
        OPEN.clear();
    }

    /** Asks the machine at {@code at} for its data; repeat to keep it coming. */
    static ScreenFeed open(ServerLevel level, GlobalPos at) {
        ScreenFeed feed = OPEN.computeIfAbsent(at, pos -> new ScreenFeed());
        feed.wanted = level.getServer().getTickCount();
        return feed;
    }

    /** Null while the machine does not answer. Not to be changed. */
    @Nullable
    CompoundTag data(ServerLevel level) {
        Picture now = picture;
        return now == null || level.getServer().getTickCount() - now.at > STALE ? null : now.data;
    }

    void press(int button) {
        presses.add(button);
    }

    /** Every server tick of a working {@code source}. */
    public static void serve(ServerLevel level, BlockPos pos, ScreenSource source) {
        if (OPEN.isEmpty()) return;
        GlobalPos at = GlobalPos.of(level.dimension(), pos);
        ScreenFeed feed = OPEN.get(at);
        if (feed == null) return;
        int now = level.getServer().getTickCount();
        if (now - feed.wanted > FORGOTTEN) {
            OPEN.remove(at, feed);
            return;
        }
        source.watched();
        boolean pressed = false;
        for (Integer button; (button = feed.presses.poll()) != null; pressed = true) source.pressScreen(button);
        if (now % SECOND == 0) feed.remember(source.screenTrend());
        if (pressed || feed.picture == null || now % EVERY == 0) {
            CompoundTag data = new CompoundTag();
            source.writeScreen(data);
            data.putInt("time", (int) (level.getDayTime() % Level.TICKS_PER_DAY) / MINUTE * MINUTE);
            data.putString("page", source.screenPage());
            data.putByteArray("trend", feed.trend);
            feed.picture = new Picture(data, now);
        }
    }

    private void remember(double value) {
        byte[] next = trend.length < ScreenPages.TREND ? Arrays.copyOf(trend, trend.length + 1) : Arrays.copyOfRange(trend, 1, ScreenPages.TREND + 1);
        next[next.length - 1] = (byte) Math.round(Mth.clamp(value, 0, 1) * Byte.MAX_VALUE);
        trend = next;
    }
}
