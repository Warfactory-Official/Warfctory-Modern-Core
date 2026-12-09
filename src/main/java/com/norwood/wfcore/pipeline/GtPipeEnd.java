package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.common.block.FluidPipeBlock;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;

import com.norwood.wfcore.WFCore;
import org.jetbrains.annotations.Nullable;

/**
 * End inside a GT fluid pipe, attached while it has spans. No hub: each run takes the face toward its far end
 * ({@link PipeLinking#face}) as a GT neighbour via its face node; GT connection, blocked face, covers apply per face.
 */
public final class GtPipeEnd extends PipeEnd {

    static final AttachmentType<GtPipeEnd> TYPE = AttachmentType
            .<GtPipeEnd>builder(h -> new GtPipeEnd((FluidPipeBlockEntity) h))
            .serialize(new Serializer())
            .build();

    private final FluidPipeBlockEntity be;

    private GtPipeEnd(FluidPipeBlockEntity be) {
        this.be = be;
    }

    @Nullable
    static GtPipeEnd existing(FluidPipeBlockEntity be) {
        return be.hasData(TYPE) ? be.getData(TYPE) : null;
    }

    @Nullable
    static GtPipeEnd obtain(FluidPipeBlockEntity be) {
        return hostPipe(be) == null ? null : be.getData(TYPE);
    }

    @Nullable
    static FluidPipeBlock hostPipe(FluidPipeBlockEntity be) {
        return be.getBlockState().getBlock() instanceof FluidPipeBlock p ? p : null;
    }

    @Override
    @Nullable
    Level level() {
        return be.getLevel();
    }

    @Override
    BlockPos pos() {
        return be.getBlockPos();
    }

    @Override
    boolean hostRemoved() {
        return be.isRemoved();
    }

    @Override
    boolean shut() {
        return false;
    }

    @Override
    void removeHost() {
        be.getLevel().removeBlock(be.getBlockPos(), false);
    }

    @Override
    void changed() {
        be.setChanged();
        if (be.getLevel() instanceof ServerLevel level) {
            PacketDistributor.sendToPlayersTrackingChunk(level, new ChunkPos(be.getBlockPos()), sync());
        }
    }

    @Override
    @Nullable
    FluidPipeBlock required() {
        return hostPipe(be);
    }

    @Override
    boolean hub() {
        return false;
    }

    /** Closed / blocked face => run stops at the face. Racy read of GT face bits from the run's thread: benign. */
    @Override
    @Nullable
    IFluidHandler entry(BlockPos from) {
        Direction face = PipeLinking.face(be.getBlockPos(), from);
        return be.isConnected(face) && !be.isBlocked(face) ? super.entry(from) : null;
    }

    /** GT side tank list: blocked face refuses, sets {@code lastReceivedFrom}. Host thread. */
    @Override
    @Nullable
    IFluidHandler hostFace(PipeSpan span) {
        Direction face = PipeLinking.face(be.getBlockPos(), span.other);
        return be.isConnected(face) ? be.getTankList(face) : null;
    }

    @Override
    void spanAdded(PipeSpan span) {
        be.setConnection(PipeLinking.face(be.getBlockPos(), span.other), true, false);
    }

    @Override
    void spanRemoved(PipeSpan span) {
        Direction face = PipeLinking.face(be.getBlockPos(), span.other);
        if (!be.isRemoved() && runOn(face) == null) be.setConnection(face, false, false);
    }

    /** Run attached on {@code face}, else null. */
    @Nullable
    PipeSpan runOn(Direction face) {
        BlockPos pos = be.getBlockPos();
        for (PipeSpan s : spans()) if (PipeLinking.face(pos, s.other) == face) return s;
        return null;
    }

    @Override
    void idle() {
        be.removeData(TYPE);
    }

    private Sync sync() {
        CompoundTag tag = new CompoundTag();
        save(tag, null);
        return new Sync(be.getBlockPos(), tag);
    }

    // Mixin entry points.

    @Nullable
    public static GtPipeEnd at(FluidPipeBlockEntity be) {
        return existing(be);
    }

    public boolean hasRun(Direction face) {
        return runOn(face) != null;
    }

    /** Face node of the run on {@code face}, as filled by GT; null = none. */
    @Nullable
    public IFluidHandler runTarget(Direction face) {
        PipeSpan s = runOn(face);
        return s == null || s.face == null ? null : s.face.handler(0);
    }

    /** GT {@code update} tail, server. */
    public static void tick(FluidPipeBlockEntity be) {
        GtPipeEnd e = existing(be);
        if (e == null) return;
        e.tick(be.getLevel());
    }

    public static void loaded(FluidPipeBlockEntity be) {
        GtPipeEnd e = existing(be);
        if (e != null) e.index();
    }

    public static void unloaded(FluidPipeBlockEntity be) {
        GtPipeEnd e = existing(be);
        if (e != null) e.unindex();
    }

    /** GT pipe block replaced: spans come down, pipe returned unless creative. */
    public static void removed(BlockState state, Level level, BlockPos pos, BlockState next) {
        if (level.isClientSide || state.is(next.getBlock())) return;
        if (level.getBlockEntity(pos) instanceof FluidPipeBlockEntity be) {
            GtPipeEnd e = existing(be);
            if (e != null) e.disconnectAll();
        }
    }

    private static final class Serializer implements IAttachmentSerializer<CompoundTag, GtPipeEnd> {

        @Override
        public GtPipeEnd read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider registries) {
            GtPipeEnd e = new GtPipeEnd((FluidPipeBlockEntity) holder);
            e.load(tag, registries);
            return e;
        }

        @Override
        @Nullable
        public CompoundTag write(GtPipeEnd e, HolderLookup.Provider registries) {
            if (e.spanCount() == 0) return null;
            CompoundTag tag = new CompoundTag();
            e.save(tag, registries);
            return tag;
        }
    }

    /** Server -> client: span list of the GT pipe at {@code pos}. */
    public record Sync(BlockPos pos, CompoundTag tag) implements CustomPacketPayload {

        public static final Type<Sync> TYPE = new Type<>(WFCore.id("pipe_end"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> STREAM_CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Sync::pos, ByteBufCodecs.COMPOUND_TAG, Sync::tag, Sync::new);

        @Override
        public Type<Sync> type() {
            return TYPE;
        }

        public static void handle(Sync msg, IPayloadContext ctx) {
            Level level = ctx.player().level();
            if (!(level.getBlockEntity(msg.pos) instanceof FluidPipeBlockEntity be)) return;
            boolean empty = msg.tag.getList("spans", CompoundTag.TAG_COMPOUND).isEmpty();
            if (empty && !be.hasData(GtPipeEnd.TYPE)) return;
            GtPipeEnd e = be.getData(GtPipeEnd.TYPE);
            e.load(msg.tag, level.registryAccess());
            if (empty) be.removeData(GtPipeEnd.TYPE);
        }
    }

    @EventBusSubscriber(modid = WFCore.MOD_ID)
    public static final class Events {

        @SubscribeEvent
        public static void register(RegisterEvent event) {
            event.register(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, WFCore.id("pipe_end"), () -> TYPE);
        }

        @SubscribeEvent
        public static void onChunkSent(ChunkWatchEvent.Sent event) {
            for (BlockEntity be : event.getChunk().getBlockEntities().values()) {
                if (be instanceof FluidPipeBlockEntity p) {
                    GtPipeEnd e = existing(p);
                    if (e != null) PacketDistributor.sendToPlayer(event.getPlayer(), e.sync());
                }
            }
        }

        @SubscribeEvent
        public static void onBreak(BlockEvent.BreakEvent event) {
            if (event.getPlayer().isCreative() && event.getLevel().getBlockEntity(event.getPos()) instanceof FluidPipeBlockEntity p) {
                GtPipeEnd e = existing(p);
                if (e != null) e.suppressDrops = true;
            }
        }

        /** Sneak-use with a GT fluid pipe on a GT fluid pipe: start / finish a run there. */
        @SubscribeEvent
        public static void onUse(PlayerInteractEvent.RightClickBlock event) {
            Player player = event.getEntity();
            if (!player.isSecondaryUseActive()) return;
            FluidPipeBlock pipe = PipeLinking.pipe(event.getItemStack());
            Level level = event.getLevel();
            if (pipe == null || !(level.getBlockEntity(event.getPos()) instanceof FluidPipeBlockEntity be)
                    || hostPipe(be) == null) return;
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            if (!level.isClientSide) PipeLinking.lay(level, event.getPos(), pipe, player);
        }
    }
}
