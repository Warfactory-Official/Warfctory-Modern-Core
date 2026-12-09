package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.WireProperties;

import net.minecraft.core.BlockPos;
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
    public final Wire wire;
    public final int length;
    public final float[] ends;
    @Nullable
    final SpanState state;

    public final long voltage;
    public final long amperage;
    public final int lossPerBlock;
    public final long loss;
    /** AC only, flat EU/t. */
    public final long throughput;
    /** Vertical drop at midspan. */
    public final float sag;

    Span(int node, BlockPos other, int otherNode, Wire wire, int length, float[] ends,
         @Nullable SpanState state) {
        this.node = node;
        this.other = other;
        this.otherNode = otherNode;
        this.wire = wire;
        this.length = length;
        this.ends = ends;
        this.state = state;
        if (wire instanceof Wire.Dc dc) {
            WireProperties props = dc.props();
            this.voltage = props.getVoltage();
            this.amperage = props.getAmperage();
            this.lossPerBlock = props.getLossPerBlock();
            this.throughput = 0;
        } else {
            this.voltage = 0;
            this.amperage = 0;
            this.lossPerBlock = 0;
            this.throughput = wire instanceof ACConductor ac ? ac.throughput : 0;
        }
        this.loss = (long) lossPerBlock * length;
        this.sag = sag(wire, ends);
    }

    public boolean ac() {
        return wire.ac();
    }

    /** Parabola {@code w*L^2 / (8*H)}, {@code L} = end to end. */
    static float sag(Wire wire, float[] ends) {
        float dx = ends[3] - ends[0], dy = ends[4] - ends[1], dz = ends[5] - ends[2];
        return wire.weight() * (dx * dx + dy * dy + dz * dz) / (8f * wire.strength());
    }

    public boolean is(int node, BlockPos other, int otherNode) {
        return this.node == node && this.otherNode == otherNode && this.other.equals(other);
    }

    public boolean insulated() {
        return wire.insulated();
    }

    public float radius() {
        return wire.radius();
    }

    public int temperature() {
        return state == null ? SpanState.DEFAULT_TEMP : state.temperature;
    }

    public static boolean owner(BlockPos holder, BlockPos other) {
        return holder.compareTo(other) < 0;
    }

    Span withWire(Wire newWire) {
        return new Span(node, other, otherNode, newWire, length, ends, state);
    }

    Span mirrored(BlockPos holder, @Nullable SpanState otherState) {
        float dx = holder.getX() - other.getX(), dy = holder.getY() - other.getY(), dz = holder.getZ() - other.getZ();
        float[] m = { ends[3] + dx, ends[4] + dy, ends[5] + dz, ends[0] + dx, ends[1] + dy, ends[2] + dz };
        return new Span(otherNode, holder, node, wire, length, m, otherState);
    }

    /** Parabola of GemRender {@code rope.glsl}, absolute. */
    Vec3 point(BlockPos holder, float t) {
        float drop = sag * 4f * t * (1f - t);
        return new Vec3(holder.getX() + ends[0] + (ends[3] - ends[0]) * t,
                holder.getY() + ends[1] + (ends[4] - ends[1]) * t - drop,
                holder.getZ() + ends[2] + (ends[5] - ends[2]) * t);
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("node", node);
        tag.putLong("other", other.asLong());
        tag.putInt("otherNode", otherNode);
        tag.putString("wire", wire.id().toString());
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
        Wire wire = id == null ? null : Wire.load(id);
        if (wire == null) return null;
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
