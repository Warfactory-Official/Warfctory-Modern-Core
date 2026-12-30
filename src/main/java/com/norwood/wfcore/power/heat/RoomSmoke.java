package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.HazardProperty;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.wf.wflib.hazard.api.HazardContent;
import com.wf.wflib.respiration.api.AirThreats;
import com.wf.wflib.respiration.api.Respiration;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import org.jetbrains.annotations.Nullable;

import java.util.List;

/** The smoke of a fire without a flue. It hangs below the roof and comes down as it gets more; no gas, one level for the whole room. */
public final class RoomSmoke {

    /** Ticks between two looks for a way out, and between two breaths. */
    static final int LOOK = 100;
    private static final int BREATH = 20, COUGHS = 3, SLOW = 60;
    /** Share of the smoke a mask may let through before its wearer coughs. */
    private static final double BEARABLE = 0.25;

    /** 0 to 1. */
    private double level;
    private int age;
    @Nullable
    private BlockPos mouth;
    /** Found no way out at the last look. */
    private boolean stuck;
    private LongOpenHashSet room = new LongOpenHashSet();
    private long[] cells = {};
    private int top, bottom;

    /** Every {@code ticks} with the mouths that smoke. */
    void tick(ServerLevel world, List<BlockPos> smoking, int ticks) {
        if (age % LOOK == 0) look(world, smoking);
        age += ticks;
        if (stuck && !smoking.isEmpty()) level = Math.min(1, level + ticks / 20.0 * smoking.size() * HeatContent.SMOKE_BLOCKS.get() / room.size());
        else level = Math.max(0, level - ticks / 20.0 / HeatContent.SMOKE_CLEARS.get());
        if (level > 0 && age % BREATH == 0) choke(world);
    }

    private void look(Level world, List<BlockPos> smoking) {
        if (smoking.isEmpty()) return;
        stuck = false;
        for (BlockPos at : smoking) {
            if (Flue.draws(world, at)) continue;
            stuck = true;
            fill(world, at);
            return;
        }
    }

    /** Client side: {@code level} from the server, the room looked up anew. */
    public void show(Level world, @Nullable BlockPos at, double level) {
        this.level = level;
        if (at == null) mouth = null;
        else if (!at.equals(mouth) || age++ % LOOK == 0) fill(world, at);
    }

    private void fill(Level world, BlockPos at) {
        mouth = at;
        room = Flue.room(world, at);
        cells = room.toLongArray();
        top = Integer.MIN_VALUE;
        bottom = Integer.MAX_VALUE;
        for (long cell : cells) {
            int y = BlockPos.getY(cell);
            top = Math.max(top, y + 1);
            bottom = Math.min(bottom, y);
        }
    }

    private void choke(ServerLevel world) {
        if (mouth == null) return;
        AABB near = new AABB(mouth).inflate(Flue.REACH, top - bottom, Flue.REACH);
        for (Player player : world.getEntitiesOfClass(Player.class, near)) {
            if (player.isCreative() || player.isSpectator() || !reaches(player.getEyePosition())) continue;
            Respiration.wear(player, AirThreats.PARTICLE, BREATH);
            if (Respiration.pass(player, AirThreats.PARTICLE) <= BEARABLE || HazardProperty.ProtectionType.MASK.isProtected(player)) continue;
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SLOW, 0, true, false));
            if (world.random.nextInt(COUGHS) != 0) continue;
            world.playSound(null, player.blockPosition(), HazardContent.COUGH.get(), SoundSource.PLAYERS, 1, 1);
            player.displayClientMessage(Component.translatable("wfcore.power.heat.smoke"), true);
        }
    }

    /** Whether the smoke has come down to {@code eye}. */
    public boolean reaches(Vec3 eye) {
        return level > 0 && eye.y >= floor() && room.contains(BlockPos.containing(eye).asLong());
    }

    /** Lower edge of the smoke. */
    public double floor() {
        return top - level * (top - bottom);
    }

    public double level() {
        return level;
    }

    /** Packed positions. */
    public long[] cells() {
        return cells;
    }

    @Nullable
    BlockPos mouth() {
        return mouth;
    }
}
