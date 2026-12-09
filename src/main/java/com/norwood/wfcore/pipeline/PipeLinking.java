package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.api.block.PipeBlock;
import com.gregtechceu.gtceu.common.block.FluidPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;
import com.gregtechceu.gtceu.common.data.item.GTItemAbilities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;

import com.norwood.wfcore.powerline.PylonWiring;
import com.norwood.wfcore.span.Segments;
import com.norwood.wfcore.span.SpanEnds;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Run between two ends (anchor: use with a GT fluid pipe; GT fluid pipe: sneak-use): consumes {@code ceil(distance)}
 * of it. No length cap.
 * Aimed span (probe): wrench takes it down; anchor item splits it at the aimed block, contents kept.
 */
public final class PipeLinking {

    private static final long PENDING_TICKS = 1200;
    /** Pick tolerance beyond pipe radius. */
    private static final double AIM_SLACK = 0.1;
    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    private record Pending(ResourceKey<Level> dimension, BlockPos at, FluidPipeBlock pipe, long expires) {}

    /** Span under the look ray; {@code owner} holds the segments; {@code distance} along the ray. */
    public record Aim(BlockPos owner, BlockPos other, Vec3 point, double distance) {}

    private PipeLinking() {}

    @Nullable
    static FluidPipeBlock pipe(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof FluidPipeBlock p ? p : null;
    }

    static boolean wrench(ItemStack stack) {
        return stack.canPerformAction(GTItemAbilities.WRENCH_CONNECT);
    }

    static boolean mallet(ItemStack stack) {
        return stack.canPerformAction(GTItemAbilities.MALLET_PAUSE);
    }

    static boolean anchorItem(ItemStack stack) {
        return stack.is(Pipelines.ANCHOR.asItem());
    }

    static ItemInteractionResult use(ItemStack stack, Level level, BlockPos pos, BlockState state, Player player) {
        FluidPipeBlock pipe = pipe(stack);
        boolean mallet = pipe == null && mallet(stack);
        boolean wrench = pipe == null && !mallet && wrench(stack);
        if (pipe == null && !mallet && !wrench) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof PipeAnchorBlockEntity anchor)) return ItemInteractionResult.FAIL;
        if (mallet) toggleShut(anchor, player);
        else if (wrench) cutAll(anchor.end(), player);
        else lay(level, pos, pipe, player);
        return ItemInteractionResult.SUCCESS;
    }

    static void toggleShut(PipeAnchorBlockEntity anchor, Player player) {
        BlockState state = anchor.getBlockState();
        boolean shut = !state.getValue(PipeAnchorBlock.SHUT);
        anchor.getLevel().setBlockAndUpdate(anchor.getBlockPos(), state.setValue(PipeAnchorBlock.SHUT, shut));
        tell(player, Component.translatable(shut ? "wfcore.pipeline.shut" : "wfcore.pipeline.open"));
    }

    static void cutAll(PipeEnd end, Player player) {
        end.suppressDrops = player.isCreative();
        int cut = end.disconnectAll();
        end.suppressDrops = false;
        tell(player, Component.translatable("wfcore.pipeline.cut", cut));
    }

    /** Server: live run start of {@code player} in {@code level}, or null. */
    @Nullable
    static BlockPos pending(Player player, Level level) {
        Pending p = PENDING.get(player.getUUID());
        return p == null || p.expires < level.getGameTime() || p.dimension != level.dimension() ? null : p.at;
    }

    @Nullable
    static FluidPipeBlock pendingPipe(Player player, Level level) {
        Pending p = PENDING.get(player.getUUID());
        return pending(player, level) == null ? null : p.pipe;
    }

    /** Start, cancel (same end) or finish a run at end {@code pos}. */
    static void lay(Level level, BlockPos pos, FluidPipeBlock pipe, Player player) {
        lay0(level, pos, pipe, player);
        if (player instanceof ServerPlayer sp) {
            Pending p = PENDING.get(player.getUUID());
            PacketDistributor.sendToPlayer(sp, p == null ? PendingRun.NONE
                    : new PendingRun(true, p.at, BuiltInRegistries.BLOCK.getKey(p.pipe), (int) (p.expires - level.getGameTime())));
        }
    }

    private static void lay0(Level level, BlockPos pos, FluidPipeBlock pipe, Player player) {
        long now = level.getGameTime();
        Pending start = PENDING.remove(player.getUUID());
        FluidPipeBlock here = PipeEnd.requiredAt(level, pos);
        if (start == null || start.expires < now || start.dimension != level.dimension()) {
            if (here != null && here != pipe) {
                tell(player, Component.translatable("wfcore.pipeline.pipe_mismatch", here.getName()));
            } else {
                PENDING.put(player.getUUID(), new Pending(level.dimension(), pos, pipe, now + PENDING_TICKS));
                tell(player, Component.translatable("wfcore.pipeline.start", pipe.getName()));
            }
        } else if (start.at.equals(pos)) {
            tell(player, Component.translatable("wfcore.pipeline.cancel"));
        } else if (start.pipe != pipe) {
            PENDING.put(player.getUUID(), start);
            tell(player, Component.translatable("wfcore.pipeline.pipe_mismatch", start.pipe.getName()));
        } else {
            SpanEnds.lease(level, pos);
            SpanEnds.lease(level, start.at);
            if (!SpanEnds.full(level, start.at) || !PipeEnd.endable(level, start.at)) {
                tell(player, Component.translatable("wfcore.pipeline.start_gone"));
            } else {
                Component refusal = connect(level, start.at, pos, pipe, player);
                if (refusal != null) {
                    PENDING.put(player.getUUID(), start);
                    tell(player, refusal);
                }
            }
        }
    }

    /** null => linked. */
    @Nullable
    private static Component connect(Level level, BlockPos a, BlockPos b, FluidPipeBlock pipe, Player player) {
        Component refusal = refusal(level, a, b, pipe);
        if (refusal != null) return refusal;
        int length = length(a, b);
        if (!take(player, pipe.asItem(), length)) {
            return Component.translatable("wfcore.pipeline.need", length, pipe.getName());
        }
        link(level, a, b, pipe);
        tell(player, Component.translatable("wfcore.pipeline.connected", length));
        return null;
    }

    /** Anchor or GT fluid pipe. */
    public static boolean endAt(Level level, BlockPos pos) {
        return PipeEnd.endable(level, pos);
    }

    /** GT-pipe end face of a run {@code a -> b}: the face its centre line leaves {@code a} through. */
    public static Direction face(BlockPos a, BlockPos b) {
        return Direction.getNearest((float) (b.getX() - a.getX()), (float) (b.getY() - a.getY()), (float) (b.getZ() - a.getZ()));
    }

    public static int length(BlockPos a, BlockPos b) {
        return Math.max(1, (int) Math.ceil(PipeSpan.mount(a).distanceTo(PipeSpan.mount(b))));
    }

    /** Either side; client = preview. */
    @Nullable
    public static Component refusal(Level level, BlockPos a, BlockPos b, FluidPipeBlock pipe) {
        for (BlockPos end : new BlockPos[] { a, b }) {
            FluidPipeBlock required = PipeEnd.requiredAt(level, end);
            if (required != null && required != pipe) {
                return Component.translatable("wfcore.pipeline.pipe_mismatch", required.getName());
            }
        }
        PipeEnd existing = PipeEnd.loaded(level, a);
        if (existing != null && existing.spanTo(b) != null) return Component.translatable("wfcore.pipeline.already");
        Component taken = sideTaken(level, a, b);
        if (taken == null) taken = sideTaken(level, b, a);
        if (taken != null) return taken;
        return pathRefusal(level, a, b, pipe.pipeType.getThickness() / 2f);
    }

    /** GT-pipe end: run face already holds a run or faces a pipe / fluid handler. */
    @Nullable
    private static Component sideTaken(Level level, BlockPos end, BlockPos other) {
        if (!(level.getBlockEntity(end) instanceof FluidPipeBlockEntity be)) return null;
        Direction face = face(end, other);
        BlockPos n = end.relative(face);
        GtPipeEnd e = GtPipeEnd.at(be);
        boolean taken = e != null && e.hasRun(face);
        if (!taken && SpanEnds.full(level, n)) {
            taken = level.getBlockState(n).getBlock() instanceof PipeBlock<?, ?, ?>
                    || level.getCapability(Capabilities.FluidHandler.BLOCK, n, face.getOpposite()) != null;
        }
        return taken ? Component.translatable("wfcore.pipeline.side_taken", end.getX(), end.getY(), end.getZ(),
                face.getName()) : null;
    }

    /** Unloaded, obstructed or crossing; spans touching either end exempt. */
    @Nullable
    static Component pathRefusal(Level level, BlockPos pa, BlockPos pb, float radius) {
        BlockPos unloaded = unloaded(level, pa, pb, radius);
        if (unloaded != null) {
            return Component.translatable("wfcore.pipeline.unloaded", unloaded.getX(), unloaded.getY(), unloaded.getZ());
        }
        BlockPos blocked = obstruction(level, pa, pb, radius);
        if (blocked != null) {
            return Component.translatable("wfcore.pipeline.obstructed", blocked.getX(), blocked.getY(), blocked.getZ());
        }
        if (crossesSpan(level, pa, pb, radius)) return Component.translatable("wfcore.pipeline.intersects");
        return null;
    }

    /** Both ends FULL, {@link PipeEnd#endable}. */
    static void link(Level level, BlockPos pa, BlockPos pb, FluidPipeBlock pipe) {
        PipeEnd a = PipeEnd.obtain(level, pa), b = PipeEnd.obtain(level, pb);
        int length = length(pa, pb);
        a.addSpan(pipe, span(pa, pb, length, pipe));
        b.addSpan(pipe, span(pb, pa, length, pipe));
    }

    private static PipeSpan span(BlockPos holder, BlockPos other, int length, FluidPipeBlock pipe) {
        PipeNode[] seg = null;
        if (PipeSpan.owner(holder, other)) {
            seg = new PipeNode[length];
            var props = PipeEnd.properties(pipe);
            for (int k = 0; k < length; k++) seg[k] = new PipeNode(props, k == length - 1);
        }
        return new PipeSpan(other, length, seg);
    }

    /**
     * Cells whose box may meet the thick segment: cubes of half-size {@code radius + step/2} at samples
     * {@code step} apart; exact test in {@link #blocks}.
     */
    private static long[] cells(BlockPos pa, BlockPos pb, float radius) {
        Vec3 a = PipeSpan.mount(pa), b = PipeSpan.mount(pb);
        double step = 0.5, half = radius + step / 2;
        int n = Math.max(1, (int) Math.ceil(a.distanceTo(b) / step));
        LongOpenHashSet out = new LongOpenHashSet();
        long ea = pa.asLong(), eb = pb.asLong();
        for (int i = 0; i <= n; i++) {
            Vec3 p = a.lerp(b, (double) i / n);
            int x0 = (int) Math.floor(p.x - half), x1 = (int) Math.floor(p.x + half);
            int y0 = (int) Math.floor(p.y - half), y1 = (int) Math.floor(p.y + half);
            int z0 = (int) Math.floor(p.z - half), z1 = (int) Math.floor(p.z + half);
            for (int x = x0; x <= x1; x++) {
                for (int y = y0; y <= y1; y++) {
                    for (int z = z0; z <= z1; z++) {
                        long c = BlockPos.asLong(x, y, z);
                        if (c != ea && c != eb) out.add(c);
                    }
                }
            }
        }
        return out.toLongArray();
    }

    @Nullable
    private static BlockPos unloaded(Level level, BlockPos pa, BlockPos pb, float radius) {
        for (long c : cells(pa, pb, radius)) {
            BlockPos p = BlockPos.of(c);
            if (!level.isLoaded(p)) return p;
        }
        return null;
    }

    /** First block (not either anchor) whose collision shape meets the thick segment. Cells must be loaded. */
    @Nullable
    static BlockPos obstruction(Level level, BlockPos pa, BlockPos pb, float radius) {
        Vec3 a = PipeSpan.mount(pa), b = PipeSpan.mount(pb);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (long c : cells(pa, pb, radius)) {
            p.set(c);
            if (blocks(level, p, level.getBlockState(p), a, b, radius)) return p.immutable();
        }
        return null;
    }

    static boolean blocks(Level level, BlockPos p, BlockState state, Vec3 a, Vec3 b, float radius) {
        VoxelShape shape = state.getCollisionShape(level, p);
        if (shape.isEmpty()) return false;
        for (AABB box : shape.toAabbs()) if (PipeSpanIndex.hits(a, b, radius, box.move(p))) return true;
        return false;
    }

    private static boolean crossesSpan(Level level, BlockPos pa, BlockPos pb, float radius) {
        Vec3 a = PipeSpan.mount(pa), b = PipeSpan.mount(pb);
        for (PipeSpanIndex.Entry e : PipeSpanIndex.of(level).near(new AABB(a, b).inflate(1))) {
            if (e.touches(pa) || e.touches(pb)) continue;
            if (PipeSpanIndex.segmentDistance(a, b, e.from(), e.to()) < radius + e.radius()) return true;
        }
        return false;
    }

    /** Nearest span hit by {@code eye + t*look}, {@code 0 <= t <= reach}; either side. */
    @Nullable
    public static Aim aim(Level level, Vec3 eye, Vec3 look, double reach) {
        Vec3 end = eye.add(look.scale(reach));
        Aim best = null;
        for (PipeSpanIndex.Entry e : PipeSpanIndex.of(level).near(new AABB(eye, end).inflate(1))) {
            Vec3 a = e.from(), b = e.to();
            double[] c = Segments.closest(eye, end, a, b);
            if (c[2] > e.radius() + AIM_SLACK) continue;
            double distance = c[0] * reach;
            if (best == null || distance < best.distance) best = new Aim(e.a(), e.b(), a.lerp(b, c[1]), distance);
        }
        return best;
    }

    /** Probe action arg naming span {@code owner -> other}. */
    static int key(BlockPos owner, BlockPos other) {
        return Long.hashCode(owner.asLong() * 31 + other.asLong());
    }

    /** Server: span {@code key} through {@code cell}, aimed at the cell centre; null if none. */
    @Nullable
    static Aim atCell(Level level, BlockPos cell, int key) {
        Vec3 c = Vec3.atCenterOf(cell);
        for (PipeSpanIndex.Entry e : PipeSpanIndex.of(level).near(new AABB(cell))) {
            if (key(e.a(), e.b()) != key) continue;
            if (Segments.closest(c, c, e.from(), e.to())[2] > 0.87 + e.radius()) continue;
            return new Aim(e.a(), e.b(), c, 0);
        }
        return null;
    }

    /** Server; wrench on an aimed span. Contents lost, as breaking a GT pipe. */
    public static void takeDown(Level level, Aim aim, Player player) {
        SpanEnds.lease(level, aim.owner);
        PipeEnd owner = PipeEnd.loaded(level, aim.owner);
        PipeSpan span = owner == null ? null : owner.spanTo(aim.other);
        if (span == null) return;
        FluidPipeBlock pipe = owner.pipe();
        owner.breakSpan(aim.other);
        if (!player.isCreative() && pipe != null) drop(level, aim.point, pipe, span.length);
        tell(player, Component.translatable("wfcore.pipeline.took_down", span.length));
    }

    /** Anchor cell for an insert at {@code aim}. */
    public static BlockPos insertCell(Aim aim) {
        return BlockPos.containing(aim.point);
    }

    /** {@code ceil(|ax|) + ceil(|xb|) - ceil(|ab|) >= 0} by the triangle inequality. */
    static int insertCost(Aim aim, int length) {
        BlockPos x = insertCell(aim);
        return length(aim.owner, x) + length(x, aim.other) - length;
    }

    /**
     * Server; anchor item on an aimed span: A-B -> A-X, X-B. Old segment k (A->B order) -> new segment
     * {@code k*m/n}, m >= n => injective; no fluid lost.
     */
    public static void insertAnchor(Level level, Aim aim, Player player, ItemStack anchorStack) {
        BlockPos pa = aim.owner, pb = aim.other, px = insertCell(aim);
        SpanEnds.lease(level, pa);
        SpanEnds.lease(level, pb);
        PipeEnd a = PipeEnd.loaded(level, pa), b = PipeEnd.loaded(level, pb);
        PipeSpan old = a == null ? null : a.spanTo(pb);
        if (old == null || old.segments == null) return;
        if (b == null) {
            tell(player, Component.translatable("wfcore.pipeline.far_unloaded", pb.getX(), pb.getY(), pb.getZ()));
            return;
        }
        if (px.equals(pa) || px.equals(pb) || !level.getBlockState(px).canBeReplaced()) {
            tell(player, Component.translatable("wfcore.pipeline.obstructed", px.getX(), px.getY(), px.getZ()));
            return;
        }
        FluidPipeBlock pipe = a.pipe();
        float radius = a.radius();
        Component refusal = pathRefusal(level, pa, px, radius);
        if (refusal == null) refusal = pathRefusal(level, px, pb, radius);
        if (refusal != null) {
            tell(player, refusal);
            return;
        }
        int extra = insertCost(aim, old.length);
        if (!player.getAbilities().instabuild) {
            if (PylonWiring.count(player.getInventory(), pipe.asItem()) < extra) {
                tell(player, Component.translatable("wfcore.pipeline.need", extra, pipe.getName()));
                return;
            }
            PylonWiring.consume(player.getInventory(), pipe.asItem(), extra);
            anchorStack.shrink(1);
        }

        FluidStack[][] contents = new FluidStack[old.length][];
        for (int k = 0; k < old.length; k++) contents[k] = old.segments[k].tanks.clone();
        a.removeSpan(pb);
        b.removeSpan(pa);
        level.setBlockAndUpdate(px, Pipelines.ANCHOR.get().defaultBlockState());
        link(level, pa, px, pipe);
        link(level, px, pb, pipe);
        a = PipeEnd.loaded(level, pa);
        PipeEnd x = PipeEnd.loaded(level, px);

        PipeNode[] ax = ordered(a, px), xb = ordered(x, pb);
        int m = ax.length + xb.length, n = contents.length;
        for (int k = 0; k < n; k++) {
            int j = (int) ((long) k * m / n);
            PipeNode to = j < ax.length ? ax[j] : xb[j - ax.length];
            System.arraycopy(contents[k], 0, to.tanks, 0, to.tanks.length);
        }
        a.changed();
        x.changed();
        tell(player, Component.translatable("wfcore.pipeline.inserted", extra));
    }

    /** Segments of span {@code from -> to}, in that order. */
    private static PipeNode[] ordered(PipeEnd from, BlockPos to) {
        PipeSpan s = from.spanTo(to);
        if (s.segments != null) return s.segments;
        PipeNode[] far = PipeEnd.loaded(from.level(), to).spanTo(from.pos()).segments;
        PipeNode[] out = new PipeNode[far.length];
        for (int k = 0; k < far.length; k++) out[k] = far[far.length - 1 - k];
        return out;
    }

    /** Creative => free. false => not enough. */
    private static boolean take(Player player, Item item, int count) {
        if (player.getAbilities().instabuild) return true;
        if (PylonWiring.count(player.getInventory(), item) < count) return false;
        PylonWiring.consume(player.getInventory(), item, count);
        return true;
    }

    static void drop(Level level, Vec3 at, FluidPipeBlock pipe, int count) {
        while (count > 0) {
            ItemStack stack = new ItemStack(pipe.asItem());
            int n = Math.min(count, stack.getMaxStackSize());
            stack.setCount(n);
            count -= n;
            Containers.dropItemStack(level, at.x, at.y, at.z, stack);
        }
    }

    private static void tell(Player player, Component message) {
        player.displayClientMessage(message, true);
    }
}
