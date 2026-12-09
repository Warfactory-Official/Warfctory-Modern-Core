package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidPipeProperties;
import com.gregtechceu.gtceu.common.block.FluidPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import com.norwood.wfcore.span.SpanEnds;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Span endpoint hosted by an anchor or a GT fluid pipe. Hub {@link #node} = one virtual pipe block of {@link #pipe};
 * slot 0 = host side, span i = slot i+1. No hub => one {@link PipeSpan#face} node per run instead.
 * Run nodes may tick on another region thread => host tanks only ever touched by end-ticked nodes.
 */
abstract class PipeEnd {

    private static final int RECONCILE_PERIOD = 100;

    @Nullable
    private volatile FluidPipeBlock pipe;
    @Nullable
    private volatile PipeNode node;
    private volatile List<PipeSpan> spans = List.of();
    boolean suppressDrops;

    @Nullable
    abstract Level level();

    abstract BlockPos pos();

    abstract boolean hostRemoved();

    /** Hub slot 0 target. */
    @Nullable
    IFluidHandler hostSide() {
        return null;
    }

    /** No-hub: host side of {@code span}'s face node. */
    @Nullable
    IFluidHandler hostFace(PipeSpan span) {
        return null;
    }

    abstract boolean shut();

    /** GT {@code removeBlock(pipe)} for the host node. */
    abstract void removeHost();

    /** Persist; server => client sync. */
    abstract void changed();

    /** Pipe this end requires of a new span; null => any. */
    @Nullable
    abstract FluidPipeBlock required();

    /** Hub node joins the runs; false => host joins them itself. */
    boolean hub() {
        return true;
    }

    /** Node bound or dropped. */
    void rebound() {}

    void spanAdded(PipeSpan span) {}

    void spanRemoved(PipeSpan span) {}

    /** Spans became empty. */
    void idle() {}

    @Nullable
    static PipeEnd of(@Nullable BlockEntity be) {
        if (be instanceof PipeAnchorBlockEntity a) return a.end();
        if (be instanceof FluidPipeBlockEntity p) return GtPipeEnd.existing(p);
        return null;
    }

    /** Existing end at a FULL chunk. */
    @Nullable
    static PipeEnd loaded(Level level, BlockPos pos) {
        if (!SpanEnds.full(level, pos)) return null;
        return of(level.getBlockEntity(pos));
    }

    /** End at a FULL chunk, created on a bare GT pipe. */
    @Nullable
    static PipeEnd obtain(Level level, BlockPos pos) {
        if (!SpanEnds.full(level, pos)) return null;
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof FluidPipeBlockEntity p ? GtPipeEnd.obtain(p) : of(be);
    }

    /** Pipe a span ending at {@code pos} must use; null => any, or not an end. */
    @Nullable
    static FluidPipeBlock requiredAt(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be instanceof FluidPipeBlockEntity p) return GtPipeEnd.hostPipe(p);
        PipeEnd e = of(be);
        return e == null ? null : e.required();
    }

    static boolean endable(Level level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        return be instanceof PipeAnchorBlockEntity || be instanceof FluidPipeBlockEntity;
    }

    static FluidPipeProperties properties(FluidPipeBlock pipe) {
        return pipe.createProperties(pipe.defaultBlockState(), ItemStack.EMPTY);
    }

    @Nullable
    final FluidPipeBlock pipe() {
        return pipe;
    }

    final List<PipeSpan> spans() {
        return spans;
    }

    final int spanCount() {
        return spans.size();
    }

    /** Other end of each owned span. */
    final List<BlockPos> ownedSpanEnds() {
        List<BlockPos> out = new ArrayList<>();
        for (PipeSpan s : spans) if (PipeSpan.owner(pos(), s.other)) out.add(s.other);
        return out;
    }

    /** Hub + face node tanks. */
    @Nullable
    final PipeNode hubNode() {
        return node;
    }

    final FluidStack[] tanks() {
        List<FluidStack> out = new ArrayList<>();
        PipeNode n = node;
        if (n != null) out.addAll(List.of(n.tanks));
        for (PipeSpan s : spans) if (s.face != null) out.addAll(List.of(s.face.tanks));
        return out.toArray(FluidStack[]::new);
    }

    /** Slot-0 face of the node; null while unbound. */
    @Nullable
    final IFluidHandler hostPort() {
        PipeNode n = node;
        return n == null ? null : n.handler(0);
    }

    @Nullable
    final PipeSpan spanTo(BlockPos other) {
        for (PipeSpan s : spans) if (s.other.equals(other)) return s;
        return null;
    }

    final float radius() {
        FluidPipeBlock p = pipe;
        return p == null ? 0 : p.pipeType.getThickness() / 2f;
    }

    private void bind(FluidPipeBlock pipe) {
        if (this.pipe == pipe && (node != null || !hub())) return;
        this.pipe = pipe;
        if (hub()) {
            PipeNode n = new PipeNode(properties(pipe), true);
            n.bind(new EndSite());
            node = n;
        }
        rebound();
    }

    private void unbindIfIdle() {
        if (!spans.isEmpty() || pipe == null) return;
        PipeNode n = node;
        if (n != null) n.removed = true;
        pipe = null;
        node = null;
        rebound();
        idle();
    }

    final void addSpan(FluidPipeBlock pipe, PipeSpan span) {
        bind(pipe);
        if (span.segments != null) bindSegments(span);
        if (!hub()) bindFace(span, pipe);
        List<PipeSpan> next = new ArrayList<>(spans);
        next.add(span);
        setSpans(next);
        spanAdded(span);
        changed();
    }

    @Nullable
    final PipeSpan removeSpan(BlockPos other) {
        PipeSpan removed = null;
        List<PipeSpan> next = new ArrayList<>(spans.size());
        for (PipeSpan s : spans) {
            if (removed == null && s.other.equals(other)) removed = s;
            else next.add(s);
        }
        if (removed == null) return null;
        if (removed.segments != null) for (PipeNode seg : removed.segments) seg.removed = true;
        if (removed.face != null) removed.face.removed = true;
        setSpans(next);
        spanRemoved(removed);
        unbindIfIdle();
        changed();
        return removed;
    }

    /** Both ends; no item drop. */
    final void breakSpan(BlockPos other) {
        removeSpan(other);
        removeAtFar(other);
    }

    private void removeAtFar(BlockPos other) {
        Level l = level();
        BlockPos self = pos();
        SpanEnds.atOwner(l, other, () -> {
            PipeEnd far = loaded(l, other);
            if (far != null) far.removeSpan(self);
        });
    }

    final int disconnectAll() {
        List<PipeSpan> all = spans;
        FluidPipeBlock p = pipe;
        for (PipeSpan s : all) {
            removeSpan(s.other);
            removeAtFar(s.other);
            if (!suppressDrops && p != null) PipeLinking.drop(level(), PipeSpan.mount(pos()), p, s.length);
        }
        return all.size();
    }

    private void bindFace(PipeSpan span, FluidPipeBlock pipe) {
        PipeNode n = new PipeNode(properties(pipe), true);
        n.bind(new FaceSite(span));
        span.face = n;
    }

    private void bindSegments(PipeSpan span) {
        PipeNode[] seg = span.segments;
        for (int k = 0; k < seg.length; k++) seg[k].bind(new SegmentSite(span, k));
    }

    /** Server, host's thread. */
    final void tick(Level level) {
        BlockPos pos = pos();
        if ((level.getGameTime() + pos.hashCode()) % RECONCILE_PERIOD == 0) reconcile(level);
        if (pipe == null) return;
        PipeNode n = node;
        boolean dirty = false;
        if (n != null) {
            n.tick(level);
            dirty = n.takeDirty();
        }
        for (PipeSpan span : spans) {
            PipeNode face = span.face;
            if (face != null && !face.removed) {
                face.tick(level);
                dirty |= face.takeDirty();
            }
            if (span.segments == null) continue;
            for (PipeNode seg : span.segments) {
                if (seg.removed) break;
                seg.tick(level);
                dirty |= seg.takeDirty();
            }
        }
        if (dirty) level.getChunkAt(pos).setUnsaved(true);
    }

    private void reconcile(Level level) {
        for (PipeSpan s : spans) {
            if (!SpanEnds.full(level, s.other)) continue;
            PipeEnd far = loaded(level, s.other);
            if (far == null || far.spanTo(pos()) == null) removeSpan(s.other);
        }
    }

    /** Node of {@code span} that touches this end, or null if not loaded. */
    @Nullable
    private IFluidHandler spanEnd(PipeSpan span) {
        if (span.segments != null) return span.segments[0].handler(0);
        PipeEnd far = loaded(level(), span.other);
        if (far == null) return null;
        PipeSpan owned = far.spanTo(pos());
        if (owned == null || owned.segments == null) return null;
        return owned.segments[owned.segments.length - 1].handler(1);
    }

    /** This end, as seen from the span to {@code from}. */
    @Nullable
    IFluidHandler entry(BlockPos from) {
        if (!hub()) {
            PipeSpan s = spanTo(from);
            return s == null || s.face == null ? null : s.face.handler(1);
        }
        PipeNode n = node;
        if (n == null) return null;
        List<PipeSpan> list = spans;
        for (int i = 0; i < list.size(); i++) if (list.get(i).other.equals(from)) return n.handler(i + 1);
        return null;
    }

    private final class EndSite implements PipeNode.Site {

        @Override
        public Level level() {
            return PipeEnd.this.level();
        }

        @Override
        public int slots() {
            return 1 + spans.size();
        }

        @Override
        @Nullable
        public IFluidHandler target(int slot) {
            if (slot == 0) return hostSide();
            List<PipeSpan> list = spans;
            return slot - 1 < list.size() ? spanEnd(list.get(slot - 1)) : null;
        }

        @Override
        public boolean shut() {
            return PipeEnd.this.shut();
        }

        @Override
        public Vec3 at() {
            return PipeSpan.mount(pos());
        }

        @Override
        public void remove() {
            removeHost();
        }
    }

    private final class FaceSite implements PipeNode.Site {

        private final PipeSpan span;

        FaceSite(PipeSpan span) {
            this.span = span;
        }

        @Override
        public Level level() {
            return PipeEnd.this.level();
        }

        @Override
        public int slots() {
            return 2;
        }

        @Override
        @Nullable
        public IFluidHandler target(int slot) {
            return slot == 0 ? hostFace(span) : spanEnd(span);
        }

        @Override
        public boolean shut() {
            return false;
        }

        @Override
        public Vec3 at() {
            return PipeSpan.mount(pos());
        }

        @Override
        public void remove() {
            removeHost();
        }
    }

    private final class SegmentSite implements PipeNode.Site {

        private final PipeSpan span;
        private final int k;

        SegmentSite(PipeSpan span, int k) {
            this.span = span;
            this.k = k;
        }

        @Override
        public Level level() {
            return PipeEnd.this.level();
        }

        @Override
        public int slots() {
            return 2;
        }

        @Override
        @Nullable
        public IFluidHandler target(int slot) {
            PipeNode[] seg = span.segments;
            if (slot == 0) return k == 0 ? entry(span.other) : seg[k - 1].handler(1);
            if (k < seg.length - 1) return seg[k + 1].handler(0);
            PipeEnd far = loaded(level(), span.other);
            return far == null ? null : far.entry(pos());
        }

        @Override
        public boolean shut() {
            return false;
        }

        @Override
        public Vec3 at() {
            Vec3 a = PipeSpan.mount(pos()), b = PipeSpan.mount(span.other);
            return a.lerp(b, (k + 0.5) / span.segments.length);
        }

        @Override
        public void remove() {
            breakSpan(span.other);
        }
    }

    /** Index follows {@link #spans} on both sides; re-adding is idempotent. */
    private void setSpans(List<PipeSpan> next) {
        List<PipeSpan> before = spans;
        spans = List.copyOf(next);
        Level level = level();
        if (level == null || hostRemoved()) return;
        PipeSpanIndex index = PipeSpanIndex.of(level);
        BlockPos pos = pos();
        for (PipeSpan s : before) if (s.segments != null && !spans.contains(s)) index.remove(level, pos, s.other);
        FluidPipeBlock p = pipe;
        if (p != null) for (PipeSpan s : spans) if (s.segments != null) index.add(level, pos, s.other, p, s.segments);
    }

    /** Host loaded. */
    final void index() {
        setSpans(spans);
    }

    /** Host unloaded or removed. */
    final void unindex() {
        Level level = level();
        if (level == null) return;
        for (PipeSpan s : spans) if (s.segments != null) PipeSpanIndex.of(level).remove(level, pos(), s.other);
    }

    /** {@code contents == null} => client view: no tanks. */
    final void save(CompoundTag tag, @Nullable HolderLookup.Provider contents) {
        FluidPipeBlock p = pipe;
        if (p != null) tag.putString("pipe", BuiltInRegistries.BLOCK.getKey(p).toString());
        PipeNode n = node;
        if (contents != null && n != null) tag.put("tanks", n.save(contents));
        ListTag list = new ListTag();
        for (PipeSpan s : spans) {
            CompoundTag t = new CompoundTag();
            t.putLong("other", s.other.asLong());
            t.putInt("length", s.length);
            if (contents != null && s.segments != null) t.put("segments", PipeNode.saveAll(s.segments, contents));
            if (contents != null && s.face != null) t.put("face", s.face.save(contents));
            list.add(t);
        }
        tag.put("spans", list);
    }

    final void load(CompoundTag tag, HolderLookup.Provider registries) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("pipe"));
        FluidPipeBlock p = id != null && BuiltInRegistries.BLOCK.get(id) instanceof FluidPipeBlock f ? f : null;
        ListTag list = tag.getList("spans", Tag.TAG_COMPOUND);
        if (p == null) {
            setSpans(List.of());
            pipe = null;
            node = null;
            return;
        }
        if (pipe != p || (node == null && hub())) {
            pipe = p;
            if (hub()) {
                PipeNode n = new PipeNode(properties(p), true);
                n.bind(new EndSite());
                node = n;
            }
        }
        PipeNode hubNode = node;
        if (hubNode != null && tag.contains("tanks")) hubNode.load(tag.getList("tanks", Tag.TAG_COMPOUND), registries);
        FluidPipeProperties props = properties(p);
        BlockPos pos = pos();
        List<PipeSpan> loaded = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            BlockPos other = BlockPos.of(t.getLong("other"));
            int length = t.getInt("length");
            PipeNode[] seg = null;
            if (PipeSpan.owner(pos, other)) {
                seg = new PipeNode[length];
                for (int k = 0; k < length; k++) seg[k] = new PipeNode(props, k == length - 1);
                if (t.contains("segments")) PipeNode.loadAll(seg, t.getList("segments", Tag.TAG_LIST), registries);
            }
            PipeSpan span = new PipeSpan(other, length, seg);
            if (seg != null) bindSegments(span);
            if (!hub()) {
                bindFace(span, p);
                if (t.contains("face")) span.face.load(t.getList("face", Tag.TAG_COMPOUND), registries);
            }
            loaded.add(span);
        }
        setSpans(loaded);
    }
}
