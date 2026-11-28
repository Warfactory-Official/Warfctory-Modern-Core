package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.common.block.FluidPipeBlock;
import com.gregtechceu.gtceu.common.data.item.GTItemAbilities;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.norwood.wfcore.powerline.PylonWiring;
import org.jetbrains.annotations.Nullable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Right-click two anchors with a GT fluid pipe: consumes {@code ceil(distance)} of it. */
public final class PipeLinking {

    /** NTM {@code TileEntityPipeAnchor#getMaxPipeLength}. */
    static final int MAX_LENGTH = 10;
    private static final long PENDING_TICKS = 1200;
    private static final Map<UUID, Pending> PENDING = new ConcurrentHashMap<>();

    private record Pending(ResourceKey<Level> dimension, BlockPos anchor, FluidPipeBlock pipe, long expires) {}

    private PipeLinking() {}

    @Nullable
    static FluidPipeBlock pipe(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof FluidPipeBlock p ? p : null;
    }

    static ItemInteractionResult use(ItemStack stack, Level level, BlockPos pos, BlockState state, Player player) {
        FluidPipeBlock pipe = pipe(stack);
        boolean mallet = pipe == null && stack.canPerformAction(GTItemAbilities.MALLET_PAUSE);
        boolean wrench = pipe == null && !mallet && stack.canPerformAction(GTItemAbilities.WRENCH_CONNECT);
        if (pipe == null && !mallet && !wrench) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof PipeAnchorBlockEntity anchor)) return ItemInteractionResult.FAIL;

        if (mallet) {
            boolean shut = !state.getValue(PipeAnchorBlock.SHUT);
            level.setBlockAndUpdate(pos, state.setValue(PipeAnchorBlock.SHUT, shut));
            tell(player, Component.translatable(shut ? "wfcore.pipeline.shut" : "wfcore.pipeline.open"));
            return ItemInteractionResult.SUCCESS;
        }
        if (wrench) {
            anchor.suppressDrops = player.isCreative();
            int cut = anchor.disconnectAll();
            anchor.suppressDrops = false;
            tell(player, Component.translatable("wfcore.pipeline.cut", cut));
            return ItemInteractionResult.SUCCESS;
        }

        long now = level.getGameTime();
        Pending start = PENDING.remove(player.getUUID());
        if (start == null || start.expires < now || start.dimension != level.dimension()) {
            if (anchor.pipe() != null && anchor.pipe() != pipe) {
                tell(player, Component.translatable("wfcore.pipeline.pipe_mismatch", anchor.pipe().getName()));
            } else {
                PENDING.put(player.getUUID(), new Pending(level.dimension(), pos, pipe, now + PENDING_TICKS));
                tell(player, Component.translatable("wfcore.pipeline.start", stack.getHoverName()));
            }
        } else if (start.anchor.equals(pos)) {
            tell(player, Component.translatable("wfcore.pipeline.cancel"));
        } else if (start.pipe != pipe) {
            PENDING.put(player.getUUID(), start);
            tell(player, Component.translatable("wfcore.pipeline.pipe_mismatch", start.pipe.getName()));
        } else {
            PipeAnchorBlockEntity from = PipeAnchorBlockEntity.loaded(level, start.anchor);
            if (from == null) {
                tell(player, Component.translatable("wfcore.pipeline.start_gone"));
            } else {
                Component refusal = connect(from, anchor, pipe, player);
                if (refusal != null) {
                    PENDING.put(player.getUUID(), start);
                    tell(player, refusal);
                }
            }
        }
        return ItemInteractionResult.SUCCESS;
    }

    /** null => linked. */
    @Nullable
    private static Component connect(PipeAnchorBlockEntity a, PipeAnchorBlockEntity b, FluidPipeBlock pipe,
                                     Player player) {
        Component refusal = refusal(a, b, pipe);
        if (refusal != null) return refusal;
        int length = length(a.getBlockPos(), b.getBlockPos());
        if (!player.getAbilities().instabuild) {
            if (PylonWiring.count(player.getInventory(), pipe.asItem()) < length) {
                return Component.translatable("wfcore.pipeline.need", length, pipe.getName());
            }
            PylonWiring.consume(player.getInventory(), pipe.asItem(), length);
        }
        link(a, b, pipe);
        tell(player, Component.translatable("wfcore.pipeline.connected", length));
        return null;
    }

    static int length(BlockPos a, BlockPos b) {
        return Math.max(1, (int) Math.ceil(PipeSpan.mount(a).distanceTo(PipeSpan.mount(b))));
    }

    @Nullable
    static Component refusal(PipeAnchorBlockEntity a, PipeAnchorBlockEntity b, FluidPipeBlock pipe) {
        BlockPos pa = a.getBlockPos(), pb = b.getBlockPos();
        for (PipeAnchorBlockEntity end : new PipeAnchorBlockEntity[] { a, b }) {
            if (end.pipe() != null && end.pipe() != pipe) {
                return Component.translatable("wfcore.pipeline.pipe_mismatch", end.pipe().getName());
            }
        }
        if (a.spanTo(pb) != null) return Component.translatable("wfcore.pipeline.already");
        double distance = PipeSpan.mount(pa).distanceTo(PipeSpan.mount(pb));
        if (distance > MAX_LENGTH) {
            return Component.translatable("wfcore.pipeline.too_far", (int) Math.ceil(distance), MAX_LENGTH);
        }
        float radius = pipe.pipeType.getThickness() / 2f;
        BlockPos blocked = obstruction(a.getLevel(), pa, pb, radius);
        if (blocked != null) {
            return Component.translatable("wfcore.pipeline.obstructed", blocked.getX(), blocked.getY(), blocked.getZ());
        }
        if (a.getLevel() instanceof ServerLevel server && crossesSpan(server, pa, pb, radius)) {
            return Component.translatable("wfcore.pipeline.intersects");
        }
        return null;
    }

    static void link(PipeAnchorBlockEntity a, PipeAnchorBlockEntity b, FluidPipeBlock pipe) {
        BlockPos pa = a.getBlockPos(), pb = b.getBlockPos();
        int length = length(pa, pb);
        a.addSpan(pipe, span(pa, pb, length, pipe));
        b.addSpan(pipe, span(pb, pa, length, pipe));
    }

    private static PipeSpan span(BlockPos holder, BlockPos other, int length, FluidPipeBlock pipe) {
        PipeNode[] seg = null;
        if (PipeSpan.owner(holder, other)) {
            seg = new PipeNode[length];
            var props = PipeAnchorBlockEntity.properties(pipe);
            for (int k = 0; k < length; k++) seg[k] = new PipeNode(props);
        }
        return new PipeSpan(other, length, seg);
    }

    /** First block (not either anchor) whose collision shape meets the thick segment. */
    @Nullable
    static BlockPos obstruction(Level level, BlockPos pa, BlockPos pb, float radius) {
        Vec3 a = PipeSpan.mount(pa), b = PipeSpan.mount(pb);
        AABB box = new AABB(a, b).inflate(radius);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = (int) Math.floor(box.minX); x <= (int) Math.floor(box.maxX); x++) {
            for (int y = (int) Math.floor(box.minY); y <= (int) Math.floor(box.maxY); y++) {
                for (int z = (int) Math.floor(box.minZ); z <= (int) Math.floor(box.maxZ); z++) {
                    p.set(x, y, z);
                    if (p.equals(pa) || p.equals(pb)) continue;
                    if (blocks(level, p, level.getBlockState(p), a, b, radius)) return p.immutable();
                }
            }
        }
        return null;
    }

    static boolean blocks(Level level, BlockPos p, BlockState state, Vec3 a, Vec3 b, float radius) {
        VoxelShape shape = state.getCollisionShape(level, p);
        if (shape.isEmpty()) return false;
        for (AABB box : shape.toAabbs()) if (PipeSpanIndex.hits(a, b, radius, box.move(p))) return true;
        return false;
    }

    private static boolean crossesSpan(ServerLevel level, BlockPos pa, BlockPos pb, float radius) {
        Vec3 a = PipeSpan.mount(pa), b = PipeSpan.mount(pb);
        for (PipeSpanIndex.Entry e : PipeSpanIndex.of(level).near(new AABB(a, b).inflate(1))) {
            if (e.touches(pa) || e.touches(pb)) continue;
            if (PipeSpanIndex.segmentDistance(a, b, e.from(), e.to()) < radius + e.radius()) return true;
        }
        return false;
    }

    private static void tell(Player player, Component message) {
        player.displayClientMessage(message, true);
    }
}
