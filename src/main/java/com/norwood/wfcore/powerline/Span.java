package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.WireProperties;
import com.gregtechceu.gtceu.common.block.CableBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import org.jetbrains.annotations.Nullable;

/**
 * One strand, node {@code node} of the holder -> node {@code otherNode} of {@code other}; stored on both ends.
 * Endpoints relative to the holder: {@code ends[0..2]} near, {@code ends[3..5]} far.
 * {@code state} != null only on the owner end ({@code holder < other}).
 */
public final class Span {

    public final int node;
    public final BlockPos other;
    public final int otherNode;
    public final CableBlock wire;
    public final int length;
    public final float[] ends;
    @Nullable
    final SpanState state;

    public final long voltage;
    public final long amperage;
    public final int lossPerBlock;
    public final long loss;

    Span(int node, BlockPos other, int otherNode, CableBlock wire, int length, float[] ends,
         @Nullable SpanState state) {
        this.node = node;
        this.other = other;
        this.otherNode = otherNode;
        this.wire = wire;
        this.length = length;
        this.ends = ends;
        this.state = state;
        WireProperties props = wire.createProperties(wire.defaultBlockState(), null);
        this.voltage = props.getVoltage();
        this.amperage = props.getAmperage();
        this.lossPerBlock = props.getLossPerBlock();
        this.loss = (long) lossPerBlock * length;
    }

    public boolean is(int node, BlockPos other, int otherNode) {
        return this.node == node && this.otherNode == otherNode && this.other.equals(other);
    }

    public boolean insulated() {
        return wire.pipeType.isCable();
    }

    public int temperature() {
        return state == null ? SpanState.DEFAULT_TEMP : state.temperature;
    }

    public static boolean owner(BlockPos holder, BlockPos other) {
        return holder.compareTo(other) < 0;
    }

    Span withWire(CableBlock newWire) {
        return new Span(node, other, otherNode, newWire, length, ends, state);
    }

    Span mirrored(BlockPos holder, @Nullable SpanState otherState) {
        float dx = holder.getX() - other.getX(), dy = holder.getY() - other.getY(), dz = holder.getZ() - other.getZ();
        float[] m = { ends[3] + dx, ends[4] + dy, ends[5] + dz, ends[0] + dx, ends[1] + dy, ends[2] + dz };
        return new Span(otherNode, holder, node, wire, length, m, otherState);
    }

    /** NTM hang: {@code min(len/15, 2.5)}. */
    public float sag() {
        float dx = ends[3] - ends[0], dy = ends[4] - ends[1], dz = ends[5] - ends[2];
        return Math.min((float) Math.sqrt(dx * dx + dy * dy + dz * dz) / 15f, 2.5f);
    }

    /** Parabola of GemRender {@code rope.glsl}, absolute. */
    Vec3 point(BlockPos holder, float t) {
        float drop = sag() * 4f * t * (1f - t);
        return new Vec3(holder.getX() + ends[0] + (ends[3] - ends[0]) * t,
                holder.getY() + ends[1] + (ends[4] - ends[1]) * t - drop,
                holder.getZ() + ends[2] + (ends[5] - ends[2]) * t);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("node", node);
        tag.putLong("other", other.asLong());
        tag.putInt("otherNode", otherNode);
        tag.putString("wire", BuiltInRegistries.BLOCK.getKey(wire).toString());
        tag.putInt("length", length);
        int[] bits = new int[ends.length];
        for (int i = 0; i < ends.length; i++) bits[i] = Float.floatToRawIntBits(ends[i]);
        tag.putIntArray("ends", bits);
        if (state != null) tag.putInt("temperature", state.temperature);
        return tag;
    }

    @Nullable
    static Span load(CompoundTag tag, BlockPos holder, @Nullable Span previous) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("wire"));
        if (id == null || !(BuiltInRegistries.BLOCK.get(id) instanceof CableBlock wire)) return null;
        int node = tag.getInt("node"), otherNode = tag.getInt("otherNode");
        BlockPos other = BlockPos.of(tag.getLong("other"));
        int[] bits = tag.getIntArray("ends");
        float[] ends = new float[bits.length];
        for (int i = 0; i < bits.length; i++) ends[i] = Float.intBitsToFloat(bits[i]);
        SpanState state = null;
        if (owner(holder, other)) {
            state = previous != null && previous.state != null ? previous.state : new SpanState();
            state.temperature = tag.contains("temperature") ? tag.getInt("temperature") : SpanState.DEFAULT_TEMP;
        }
        return new Span(node, other, otherNode, wire, tag.getInt("length"), ends, state);
    }
}
