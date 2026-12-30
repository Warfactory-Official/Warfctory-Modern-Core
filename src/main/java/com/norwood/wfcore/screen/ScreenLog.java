package com.norwood.wfcore.screen;

import java.util.ArrayDeque;
import java.util.Deque;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;

import org.jetbrains.annotations.Nullable;

/** What happened to a machine lately, for its screen. Gone with the machine's chunk. */
public final class ScreenLog {

    public static final int CALM = 0, WARNING = 1, ALARM = 2;
    private static final int KEPT = 12;

    private final Deque<CompoundTag> lines = new ArrayDeque<>();
    @Nullable
    private String state;

    /** @param key of {@code wfcore.screen.log.}, given {@code value} */
    public void add(Level level, String key, int value, int weight) {
        CompoundTag line = new CompoundTag();
        line.putInt("time", (int) (level.getDayTime() % Level.TICKS_PER_DAY));
        line.putString("key", key);
        line.putInt("value", value);
        line.putInt("weight", weight);
        lines.addFirst(line);
        if (lines.size() > KEPT) lines.removeLast();
    }

    /** Adds {@code state} if it is a new one. */
    public void state(Level level, String state, int weight) {
        if (this.state != null && !this.state.equals(state)) add(level, state, 0, weight);
        this.state = state;
    }

    public void write(CompoundTag out) {
        ListTag list = new ListTag();
        list.addAll(lines);
        out.put("log", list);
    }

    public static ListTag read(CompoundTag data) {
        return data.getList("log", Tag.TAG_COMPOUND);
    }
}
