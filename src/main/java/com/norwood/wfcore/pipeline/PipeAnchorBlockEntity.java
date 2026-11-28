package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidPipeProperties;
import com.gregtechceu.gtceu.common.block.FluidPipeBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.EmptyFluidHandler;

import com.norwood.wfcore.pipeline.client.PipelinesClient;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Anchor = one virtual pipe block of {@link #pipe}; back face slot 0, span i slot i+1. */
public class PipeAnchorBlockEntity extends BlockEntity {

    private static final int RECONCILE_PERIOD = 100;

    @Nullable
    private volatile FluidPipeBlock pipe;
    @Nullable
    private volatile PipeNode node;
    private volatile List<PipeSpan> spans = List.of();
    boolean suppressDrops;

    public PipeAnchorBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Nullable
    public FluidPipeBlock pipe() {
        return pipe;
    }

    List<PipeSpan> spans() {
        return spans;
    }

    /** Client view: other anchor of each owned span. */
    public List<BlockPos> ownedSpanEnds() {
        List<BlockPos> out = new ArrayList<>();
        for (PipeSpan s : spans) if (PipeSpan.owner(worldPosition, s.other)) out.add(s.other);
        return out;
    }

    public int spanCount() {
        return spans.size();
    }

    @Nullable
    PipeSpan spanTo(BlockPos other) {
        for (PipeSpan s : spans) if (s.other.equals(other)) return s;
        return null;
    }

    Direction back() {
        return getBlockState().getValue(PipeAnchorBlock.FACING).getOpposite();
    }

    boolean shut() {
        return getBlockState().getValue(PipeAnchorBlock.SHUT);
    }

    static FluidPipeProperties properties(FluidPipeBlock pipe) {
        return pipe.createProperties(pipe.defaultBlockState(), ItemStack.EMPTY);
    }

    @Nullable
    static PipeAnchorBlockEntity loaded(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        return level.getBlockEntity(pos) instanceof PipeAnchorBlockEntity a ? a : null;
    }

    @Nullable
    IFluidHandler capability(@Nullable Direction side) {
        if (side != null && side != back()) return null;
        PipeNode n = node;
        return n == null ? EmptyFluidHandler.INSTANCE : n.handler(0);
    }

    private void bind(FluidPipeBlock pipe) {
        if (this.pipe == pipe) return;
        this.pipe = pipe;
        PipeNode n = new PipeNode(properties(pipe));
        n.bind(new AnchorSite());
        node = n;
        if (level != null) level.invalidateCapabilities(worldPosition);
    }

    private void unbindIfIdle() {
        if (!spans.isEmpty() || pipe == null) return;
        PipeNode n = node;
        if (n != null) n.removed = true;
        pipe = null;
        node = null;
        if (level != null) level.invalidateCapabilities(worldPosition);
    }

    void addSpan(FluidPipeBlock pipe, PipeSpan span) {
        bind(pipe);
        if (span.segments != null) bindSegments(span);
        List<PipeSpan> next = new ArrayList<>(spans);
        next.add(span);
        spans = List.copyOf(next);
        if (span.segments != null && level instanceof ServerLevel server) {
            PipeSpanIndex.of(server).add(worldPosition, span.other, radius());
        }
        sync();
    }

    @Nullable
    PipeSpan removeSpan(BlockPos other) {
        PipeSpan removed = null;
        List<PipeSpan> next = new ArrayList<>(spans.size());
        for (PipeSpan s : spans) {
            if (removed == null && s.other.equals(other)) removed = s;
            else next.add(s);
        }
        if (removed == null) return null;
        if (removed.segments != null) {
            for (PipeNode seg : removed.segments) seg.removed = true;
            if (level instanceof ServerLevel server) PipeSpanIndex.of(server).remove(worldPosition, removed.other);
        }
        spans = List.copyOf(next);
        unbindIfIdle();
        sync();
        return removed;
    }

    /** Both ends; no item drop. */
    void breakSpan(BlockPos other) {
        removeSpan(other);
        PipeAnchorBlockEntity far = loaded(level, other);
        if (far != null) far.removeSpan(worldPosition);
    }

    int disconnectAll() {
        List<PipeSpan> all = spans;
        FluidPipeBlock p = pipe;
        for (PipeSpan s : all) {
            removeSpan(s.other);
            PipeAnchorBlockEntity far = loaded(level, s.other);
            if (far != null) far.removeSpan(worldPosition);
            if (!suppressDrops && p != null) drop(p, s.length);
        }
        return all.size();
    }

    private void drop(FluidPipeBlock p, int count) {
        while (count > 0) {
            ItemStack stack = new ItemStack(p.asItem());
            int n = Math.min(count, stack.getMaxStackSize());
            stack.setCount(n);
            count -= n;
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                    worldPosition.getZ() + 0.5, stack);
        }
    }

    float radius() {
        FluidPipeBlock p = pipe;
        return p == null ? 0 : p.pipeType.getThickness() / 2f;
    }

    private void bindSegments(PipeSpan span) {
        PipeNode[] seg = span.segments;
        for (int k = 0; k < seg.length; k++) seg[k].bind(new SegmentSite(span, k));
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, PipeAnchorBlockEntity be) {
        if ((level.getGameTime() + pos.hashCode()) % RECONCILE_PERIOD == 0) be.reconcile();
        PipeNode n = be.node;
        if (n == null) return;
        boolean dirty = false;
        n.tick(level);
        dirty |= n.takeDirty();
        for (PipeSpan span : be.spans) {
            if (span.segments == null) continue;
            for (PipeNode seg : span.segments) {
                if (seg.removed) break;
                seg.tick(level);
                dirty |= seg.takeDirty();
            }
        }
        if (dirty) level.getChunkAt(pos).setUnsaved(true);
    }

    private void reconcile() {
        for (PipeSpan s : spans) {
            if (!level.isLoaded(s.other)) continue;
            PipeAnchorBlockEntity far = loaded(level, s.other);
            if (far == null || far.spanTo(worldPosition) == null) removeSpan(s.other);
        }
    }

    /** Node of {@code span} that touches this anchor, or null if not loaded. */
    @Nullable
    private IFluidHandler spanEnd(PipeSpan span) {
        if (span.segments != null) return span.segments[0].handler(0);
        PipeAnchorBlockEntity far = loaded(level, span.other);
        if (far == null) return null;
        PipeSpan owned = far.spanTo(worldPosition);
        if (owned == null || owned.segments == null) return null;
        return owned.segments[owned.segments.length - 1].handler(1);
    }

    /** This anchor's node, as seen from the span to {@code from}. */
    @Nullable
    private IFluidHandler anchorEnd(BlockPos from) {
        PipeNode n = node;
        if (n == null) return null;
        List<PipeSpan> list = spans;
        for (int i = 0; i < list.size(); i++) if (list.get(i).other.equals(from)) return n.handler(i + 1);
        return null;
    }

    private final class AnchorSite implements PipeNode.Site {

        @Override
        public Level level() {
            return level;
        }

        @Override
        public int slots() {
            return 1 + spans.size();
        }

        @Override
        @Nullable
        public IFluidHandler target(int slot) {
            if (slot == 0) {
                Direction back = back();
                BlockPos at = worldPosition.relative(back);
                if (!level.isLoaded(at)) return null;
                return level.getCapability(Capabilities.FluidHandler.BLOCK, at, back.getOpposite());
            }
            List<PipeSpan> list = spans;
            return slot - 1 < list.size() ? spanEnd(list.get(slot - 1)) : null;
        }

        @Override
        public boolean shut() {
            return PipeAnchorBlockEntity.this.shut();
        }

        @Override
        public Vec3 at() {
            return PipeSpan.mount(worldPosition);
        }

        @Override
        public void remove() {
            level.removeBlock(worldPosition, false);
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
            return level;
        }

        @Override
        public int slots() {
            return 2;
        }

        @Override
        @Nullable
        public IFluidHandler target(int slot) {
            PipeNode[] seg = span.segments;
            if (slot == 0) return k == 0 ? anchorEnd(span.other) : seg[k - 1].handler(1);
            if (k < seg.length - 1) return seg[k + 1].handler(0);
            PipeAnchorBlockEntity far = loaded(level, span.other);
            return far == null ? null : far.anchorEnd(worldPosition);
        }

        @Override
        public boolean shut() {
            return false;
        }

        @Override
        public Vec3 at() {
            Vec3 a = PipeSpan.mount(worldPosition), b = PipeSpan.mount(span.other);
            return a.lerp(b, (k + 0.5) / span.segments.length);
        }

        @Override
        public void remove() {
            breakSpan(span.other);
        }
    }

    @Override
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        if (level != null && level.isClientSide) PipelinesClient.refresh(this);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            for (PipeSpan s : spans) if (s.segments != null) PipeSpanIndex.of(server).add(worldPosition, s.other, radius());
        }
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        unindex();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        unindex();
    }

    private void unindex() {
        if (!(level instanceof ServerLevel server)) return;
        for (PipeSpan s : spans) if (s.segments != null) PipeSpanIndex.of(server).remove(worldPosition, s.other);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        save(tag, registries);
    }

    private void save(CompoundTag tag, @Nullable HolderLookup.Provider contents) {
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
            list.add(t);
        }
        tag.put("spans", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("pipe"));
        FluidPipeBlock p = id != null && BuiltInRegistries.BLOCK.get(id) instanceof FluidPipeBlock f ? f : null;
        ListTag list = tag.getList("spans", Tag.TAG_COMPOUND);
        if (p == null) {
            pipe = null;
            node = null;
            spans = List.of();
            return;
        }
        if (pipe != p || node == null) {
            pipe = p;
            PipeNode n = new PipeNode(properties(p));
            n.bind(new AnchorSite());
            node = n;
        }
        if (tag.contains("tanks")) node.load(tag.getList("tanks", Tag.TAG_COMPOUND), registries);
        FluidPipeProperties props = node.props;
        List<PipeSpan> loaded = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            BlockPos other = BlockPos.of(t.getLong("other"));
            int length = t.getInt("length");
            PipeNode[] seg = null;
            if (PipeSpan.owner(worldPosition, other)) {
                seg = new PipeNode[length];
                for (int k = 0; k < length; k++) seg[k] = new PipeNode(props);
                if (t.contains("segments")) PipeNode.loadAll(seg, t.getList("segments", Tag.TAG_LIST), registries);
            }
            PipeSpan span = new PipeSpan(other, length, seg);
            if (seg != null) bindSegments(span);
            loaded.add(span);
        }
        spans = List.copyOf(loaded);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        save(tag, null);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        super.onDataPacket(net, pkt, registries);
        if (level != null && level.isClientSide) PipelinesClient.refresh(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (level != null && level.isClientSide) PipelinesClient.refresh(this);
    }
}
