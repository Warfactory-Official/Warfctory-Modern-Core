package com.norwood.wfcore.powerline;

import com.gregtechceu.gtceu.api.capability.IEnergyContainer;
import com.gregtechceu.gtceu.common.block.CableBlock;
import com.gregtechceu.gtceu.common.data.GTDamageTypes;
import com.gregtechceu.gtceu.common.data.GTMaterialBlocks;
import com.gregtechceu.gtceu.utils.GTUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.api.capability.IACEnergyContainer;
import com.norwood.wfcore.powerline.client.PowerLinesClient;
import com.norwood.wfcore.span.SpanEnds;
import com.wf.wflib.core.api.HitRouter;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class PylonBlockEntity extends BlockEntity {

    private static final int RECONCILE_PERIOD = 100;
    private static final double ZAP_REACH = 0.1;
    /** Strike chance per tick in a thunderstorm: {@code LIGHTNING_RATE * (height/6)^2}. */
    static final float LIGHTNING_RATE = 2e-4f;
    static final int LIGHTNING_HEAT = 700;
    static final int ARRESTER_STRIKES = 3;
    /** AC span at or above this K opens the breaker each tick. */
    static final int AC_TRIP_TEMP = 600;
    static final float ARC_DAMAGE = 4f;
    static final float FLASHOVER_DAMAGE = 12f;

    private volatile List<Span> spans = List.of();
    private volatile Port[] ports;
    private volatile Inlet[] inlets;
    private volatile AcInlet[] acInlets;
    private int heatBucket;
    private int arrester;
    private boolean unloading;
    boolean suppressDrops;

    public record Port(BlockPos cell, Direction face, int nodes) {}

    public PylonBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public PylonKind kind() {
        return block().kind;
    }

    private PowerlineBlock block() {
        return (PowerlineBlock) getBlockState().getBlock();
    }

    /** {@code node == kind().nodes()} is the shield wire attachment. */
    public Vec3 mount(int node) {
        BlockState state = getBlockState();
        return node == kind().nodes() ? kind().shieldMount(worldPosition, block().yaw(state), block().facing(state))
                : mounts()[node];
    }

    public Vec3[] mounts() {
        BlockState state = getBlockState();
        return kind().mounts(worldPosition, block().yaw(state), block().facing(state));
    }

    public List<Span> spans() {
        return spans;
    }

    @Nullable
    public Span span(int node, BlockPos other, int otherNode) {
        for (Span s : spans) if (s.is(node, other, otherNode)) return s;
        return null;
    }

    @Nullable
    public Wire nodeWire(int node) {
        for (Span s : spans) if (s.node == node) return s.wire;
        return null;
    }

    /** {@code wire} on {@code node} would bridge AC and DC through a port. */
    boolean portMix(int node, Wire wire) {
        for (Port p : ports()) {
            if ((p.nodes >> node & 1) == 0) continue;
            for (int n = 0; p.nodes >> n != 0; n++) {
                Wire other = n == node || (p.nodes >> n & 1) == 0 ? null : nodeWire(n);
                if (other != null && other.ac() != wire.ac()) return true;
            }
        }
        return false;
    }

    /** Open the breaker of every AC grid this pylon is on. */
    void tripLine() {
        int nodes = 0;
        for (Span s : spans) if (s.ac()) nodes |= 1 << s.node;
        if (nodes != 0 && level instanceof ServerLevel server) PowerLineNet.of(server).trip(worldPosition, nodes);
    }

    private boolean portAc(Port port) {
        for (Span s : spans) if ((port.nodes >> s.node & 1) != 0) return s.ac();
        return false;
    }

    int aimedNode(Vec3 eye, Vec3 look) {
        return aimedNode(eye, look, false);
    }

    /** Node whose mount lies nearest the ray {@code eye + t*look}, t > 0. */
    public int aimedNode(Vec3 eye, Vec3 look, boolean shield) {
        Vec3[] m = new Vec3[kind().nodes() + (shield ? 1 : 0)];
        for (int i = 0; i < m.length; i++) m[i] = mount(i);
        int best = 0;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < m.length; i++) {
            Vec3 rel = m[i].subtract(eye);
            double t = Math.max(0, rel.dot(look));
            double d = rel.subtract(look.scale(t)).lengthSqr();
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    Port[] ports() {
        Port[] p = ports;
        if (p == null) {
            BlockState state = getBlockState();
            List<PylonKind.PortAt> at = kind().ports(block().yaw(state), block().facing(state));
            p = new Port[at.size()];
            for (int i = 0; i < p.length; i++) {
                PylonKind.PortAt a = at.get(i);
                p[i] = new Port(worldPosition.offset(a.offset()), a.face(), a.nodes());
            }
            ports = p;
        }
        return p;
    }

    @Nullable
    IEnergyContainer inlet(BlockPos cell, @Nullable Direction face) {
        Port[] p = ports();
        Inlet[] in = inlets;
        if (in == null) {
            in = new Inlet[p.length];
            for (int i = 0; i < p.length; i++) in[i] = new Inlet(p[i]);
            inlets = in;
        }
        for (int i = 0; i < p.length; i++) {
            if (p[i].face == face && p[i].cell.equals(cell)) return in[i];
        }
        return null;
    }

    @Nullable
    IACEnergyContainer acInlet(BlockPos cell, @Nullable Direction face) {
        Port[] p = ports();
        AcInlet[] in = acInlets;
        if (in == null) {
            in = new AcInlet[p.length];
            for (int i = 0; i < p.length; i++) in[i] = new AcInlet(p[i]);
            acInlets = in;
        }
        for (int i = 0; i < p.length; i++) {
            if (p[i].face == face && p[i].cell.equals(cell)) return in[i];
        }
        return null;
    }

    /** {@code op} on the loaded pylon at {@code pos}, on the thread ticking it. */
    static void atEnd(Level level, BlockPos pos, Consumer<PylonBlockEntity> op) {
        SpanEnds.atOwner(level, pos, () -> {
            PylonBlockEntity p = loaded(level, pos);
            if (p != null) op.accept(p);
        });
    }

    static PylonBlockEntity loaded(Level level, BlockPos pos) {
        if (!SpanEnds.full(level, pos)) return null;
        return level.getBlockEntity(pos) instanceof PylonBlockEntity p ? p : null;
    }

    void addSpan(Span span) {
        List<Span> next = new ArrayList<>(spans);
        next.add(span);
        setSpans(next);
        changed();
    }

    @Nullable
    Span removeSpan(int node, BlockPos other, int otherNode) {
        Span removed = null;
        List<Span> next = new ArrayList<>(spans.size());
        for (Span s : spans) {
            if (removed == null && s.is(node, other, otherNode)) removed = s;
            else next.add(s);
        }
        if (removed == null) return null;
        if (removed.state != null) removed.state.removed = true;
        setSpans(next);
        changed();
        return removed;
    }

    private void replaceSpan(Span old, Span now) {
        List<Span> next = new ArrayList<>(spans);
        next.set(next.indexOf(old), now);
        setSpans(next);
        changed();
    }

    int disconnectAll() {
        return disconnect(s -> true);
    }

    int disconnectNode(int node) {
        return disconnect(s -> s.node == node);
    }

    private int disconnect(Predicate<Span> cut) {
        List<Span> keep = new ArrayList<>(spans.size());
        int n = 0;
        for (Span s : spans) {
            if (!cut.test(s)) {
                keep.add(s);
                continue;
            }
            n++;
            BlockPos self = worldPosition;
            atEnd(level, s.other, far -> far.removeSpan(s.otherNode, self, s.node));
            if (s.state != null) s.state.removed = true;
            if (!suppressDrops) dropWire(s);
        }
        setSpans(keep);
        changed();
        return n;
    }

    private void dropWire(Span s) {
        int count = s.length;
        while (count > 0) {
            ItemStack stack = new ItemStack(s.wire.item());
            int n = Math.min(count, stack.getMaxStackSize());
            stack.setCount(n);
            count -= n;
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                    worldPosition.getZ() + 0.5, stack);
        }
    }

    private void changed() {
        sync();
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, PylonBlockEntity be) {
        if ((level.getGameTime() + pos.hashCode()) % RECONCILE_PERIOD == 0) be.reconcile();
        int bucket = 0;
        for (Span span : be.spans) {
            SpanState st = span.state;
            if (st == null) continue;
            if (st.hot()) be.updateHeat(span, st);
            if (!st.removed && !span.insulated() && span.lossPerBlock > 0) be.zap(span, st);
            if (span.ac()) {
                if (st.acLive(level) > 0) be.arc(span, ARC_DAMAGE + 2f * ((ACConductor) span.wire).tier());
                if (st.temperature >= AC_TRIP_TEMP) be.tripLine();
            }
            bucket = Math.max(bucket, st.temperature / 100);
        }
        if (level.isThundering() && !be.spans.isEmpty() && level.random.nextFloat() < be.strikeChance()) be.strike();
        if (bucket != be.heatBucket) {
            be.heatBucket = bucket;
            be.sync();
        }
    }

    private void reconcile() {
        for (Span s : spans) {
            if (!SpanEnds.full(level, s.other)) continue;
            PylonBlockEntity far = loaded(level, s.other);
            if (far == null || far.span(s.otherNode, worldPosition, s.node) == null) {
                removeSpan(s.node, s.other, s.otherNode);
            }
        }
    }

    private void updateHeat(Span span, SpanState st) {
        if (st.heatQueue > 0) st.temperature += st.heatQueue;
        if (st.temperature >= SpanState.MELT_TEMP) {
            burn(span);
            return;
        }
        if (st.temperature <= SpanState.DEFAULT_TEMP) return;
        if (span.insulated() && st.temperature >= SpanState.INSULATION_MELT_TEMP && level.random.nextFloat() < 0.1f) {
            st.heatQueue = 0;
            uninsulate(span);
            return;
        }
        if (st.heatQueue <= 0) {
            st.temperature = (int) (st.temperature - Math.pow(st.temperature - SpanState.DEFAULT_TEMP, 0.35f));
        }
        st.heatQueue = 0;
    }

    private void burn(Span span) {
        removeSpan(span.node, span.other, span.otherNode);
        BlockPos self = worldPosition;
        atEnd(level, span.other, far -> far.removeSpan(span.otherNode, self, span.node));
        if (level instanceof ServerLevel server) {
            for (int i = 1; i < 8; i++) {
                Vec3 p = span.point(worldPosition, i / 8f);
                server.sendParticles(ParticleTypes.LARGE_SMOKE, p.x, p.y, p.z, 2, 0.1, 0.1, 0.1, 0.02);
            }
            Vec3 mid = span.point(worldPosition, 0.5f);
            server.playSound(null, mid.x, mid.y, mid.z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1f, 1f);
        }
    }

    private void uninsulate(Span span) {
        CableBlock cable = ((Wire.Dc) span.wire).cable();
        Wire bare = new Wire.Dc(GTMaterialBlocks.CABLE_BLOCKS
                .get(cable.pipeType.getUninsulated().getTagPrefix().value(), cable.material).get());
        replaceSpan(span, span.withWire(bare));
        BlockPos self = worldPosition;
        atEnd(level, span.other, far -> {
            Span back = far.span(span.otherNode, self, span.node);
            if (back != null) far.replaceSpan(back, back.withWire(bare));
        });
    }

    /** GT {@code CableBlock#entityInside}, hit-tested against the span curve. */
    private void zap(Span span, SpanState st) {
        long voltage = st.liveVoltage(level);
        if (voltage <= 0) return;
        double amperage = st.averageAmperage.getAverage(level);
        if (amperage <= 0) return;
        float damage = (float) ((GTUtil.getTierByVoltage(voltage) + 1) * amperage * 4);
        arcEntities(span, ZAP_REACH, damage);
    }

    /** Arc damage to entities within {@code reach} of the curve. */
    private void arcEntities(Span span, double reach, float damage) {
        int segments = Math.max(4, span.length);
        Vec3 a = span.point(worldPosition, 0), b = span.point(worldPosition, 1);
        AABB box = new AABB(a, b).expandTowards(0, -span.sag, 0).inflate(reach + 0.5);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
            AABB hit = e.getBoundingBox().inflate(reach);
            Vec3 prev = a;
            for (int i = 1; i <= segments; i++) {
                Vec3 next = span.point(worldPosition, (float) i / segments);
                if (hit.contains(prev) || hit.clip(prev, next).isPresent()) {
                    HitRouter.apply(level, e,
                            () -> e.hurt(level.damageSources().source(GTDamageTypes.ELECTRIC), damage));
                    break;
                }
                prev = next;
            }
        }
    }

    /** Live AC line: entities inside clearance take arc damage. */
    private void arc(Span span, float damage) {
        arcEntities(span, span.wire.clearance(), damage);
    }

    /** A block entered the clearance of {@code span}: line trips, arc to everything inside clearance. */
    void flashover(Span span) {
        tripLine();
        arcEntities(span, span.wire.clearance(), FLASHOVER_DAMAGE);
        if (level instanceof ServerLevel server) {
            Vec3 mid = span.point(worldPosition, 0.5f);
            server.sendParticles(ParticleTypes.ELECTRIC_SPARK, mid.x, mid.y, mid.z, 12, 0.3, 0.3, 0.3, 0.1);
            server.playSound(null, mid.x, mid.y, mid.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 0.6f, 2f);
        }
    }

    /** Both ends cut, no wire returned. */
    static void sever(Level level, BlockPos holder, Span span) {
        atEnd(level, holder, p -> p.removeSpan(span.node, span.other, span.otherNode));
        atEnd(level, span.other, far -> far.removeSpan(span.otherNode, holder, span.node));
    }

    void heatSpan(int node, BlockPos other, int otherNode, int amount) {
        Span s = span(node, other, otherNode);
        if (s != null && s.state != null) s.state.applyHeat(amount);
    }

    int arrester() {
        return arrester;
    }

    void fitArrester() {
        arrester = ARRESTER_STRIKES;
        sync();
    }

    boolean shielded() {
        for (Span s : spans) if (s.wire instanceof ShieldWire) return true;
        return false;
    }

    float strikeChance() {
        float h = (float) kind().height() / 6f;
        return LIGHTNING_RATE * h * h;
    }

    /** Arrester charge, else shield wire, else the AC lines here trip and heat. */
    void strike() {
        if (level instanceof ServerLevel server) {
            LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(server);
            if (bolt != null) {
                Vec3 top = mount(kind().nodes());
                bolt.moveTo(top);
                bolt.setVisualOnly(true);
                server.addFreshEntity(bolt);
            }
        }
        if (arrester > 0) {
            arrester--;
            sync();
            return;
        }
        if (shielded()) return;
        tripLine();
        BlockPos self = worldPosition;
        for (Span s : spans) {
            if (!s.ac()) continue;
            if (s.state != null) s.state.applyHeat(LIGHTNING_HEAT);
            else atEnd(level, s.other, far -> far.heatSpan(s.otherNode, self, s.node, LIGHTNING_HEAT));
        }
    }

    /** Index follows {@link #spans} on both sides; re-adding is idempotent. */
    private void setSpans(List<Span> next) {
        List<Span> before = spans;
        spans = List.copyOf(next);
        if (level == null || isRemoved()) return;
        WireSpanIndex index = WireSpanIndex.of(level);
        for (Span s : before) if (!spans.contains(s)) index.remove(worldPosition, s);
        for (Span s : spans) if (Span.owner(worldPosition, s.other)) index.add(worldPosition, s);
        if (level instanceof ServerLevel server) PowerLineGraph.of(server).put(worldPosition, ports(), spans);
    }

    private void unindex() {
        if (level == null) return;
        for (Span s : spans) WireSpanIndex.of(level).remove(worldPosition, s);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        setSpans(spans);
    }

    /** NeoForge chunk unload: {@link #onChunkUnloaded} then this; graph entry kept. */
    @Override
    public void setRemoved() {
        super.setRemoved();
        unindex();
        if (!unloading && level instanceof ServerLevel server) PowerLineGraph.of(server).remove(worldPosition);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        unloading = true;
        unindex();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (Span s : spans) list.add(s.save());
        tag.put("spans", list);
        tag.putInt("arrester", arrester);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ListTag list = tag.getList("spans", Tag.TAG_COMPOUND);
        List<Span> loaded = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            Span s = Span.load(t, worldPosition,
                    span(t.getInt("node"), BlockPos.of(t.getLong("other")), t.getInt("otherNode")));
            if (s != null) loaded.add(s);
        }
        arrester = tag.getInt("arrester");
        setSpans(loaded);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveAdditional(tag, registries);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection net, ClientboundBlockEntityDataPacket pkt, HolderLookup.Provider registries) {
        super.onDataPacket(net, pkt, registries);
        if (level != null && level.isClientSide) PowerLinesClient.refresh(this);
    }

    @Override
    public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
        super.handleUpdateTag(tag, registries);
        if (level != null && level.isClientSide) PowerLinesClient.refresh(this);
    }

    private long inputVoltage(int nodes) {
        long v = 0;
        for (Span s : spans) if ((nodes >> s.node & 1) != 0) v = Math.max(v, s.voltage);
        return v;
    }

    private long inputAmperage(int nodes) {
        long a = 0;
        for (Span s : spans) if ((nodes >> s.node & 1) != 0) a = Math.max(a, s.amperage);
        return a;
    }

    private final class AcInlet implements IACEnergyContainer {

        private final Port port;

        private AcInlet(Port port) {
            this.port = port;
        }

        @Override
        public long acceptEnergy(Direction side, long amount, boolean simulate) {
            if (!(level instanceof ServerLevel server) || !portAc(port)) return 0;
            return PowerLineNet.of(server).transferAc(worldPosition, port, amount, simulate);
        }

        @Override
        public boolean tripped(Direction side) {
            return level instanceof ServerLevel server && portAc(port) && PowerLineNet.of(server).tripped(worldPosition, port);
        }

        @Override
        public void resetTrip(Direction side) {
            if (level instanceof ServerLevel server && portAc(port)) PowerLineNet.of(server).reset(worldPosition, port);
        }

        @Override
        public long getThroughput() {
            long t = 0;
            for (Span s : spans) if ((port.nodes >> s.node & 1) != 0) t = Math.max(t, s.throughput);
            return t;
        }

        @Override
        public boolean hasDestination(Direction side) {
            return level instanceof ServerLevel server && portAc(port)
                    && PowerLineNet.of(server).hasAcDestination(worldPosition, port);
        }

        @Override
        public boolean inputsAC(Direction side) {
            return portAc(port);
        }

        @Override
        public boolean outputsAC(Direction side) {
            return portAc(port);
        }
    }

    private final class Inlet implements IEnergyContainer {

        private final Port port;

        private Inlet(Port port) {
            this.port = port;
        }

        @Override
        public long acceptEnergyFromNetwork(@Nullable Direction side, long voltage, long amperage) {
            if (!(level instanceof ServerLevel server)) return 0;
            return PowerLineNet.of(server).transfer(worldPosition, port, voltage, amperage);
        }

        @Override
        public boolean inputsEnergy(Direction side) {
            return !portAc(port);
        }

        @Override
        public boolean outputsEnergy(Direction side) {
            return !portAc(port);
        }

        @Override
        public long changeEnergy(long energyToAdd) {
            long v = getInputVoltage(), a = getInputAmperage();
            if (v == 0 || a == 0) return 0;
            return acceptEnergyFromNetwork(null, energyToAdd / a, energyToAdd / v) * v;
        }

        @Override
        public long getEnergyCanBeInserted() {
            return getEnergyCapacity();
        }

        @Override
        public long getEnergyStored() {
            return 0;
        }

        @Override
        public long getEnergyCapacity() {
            return getInputVoltage() * getInputAmperage();
        }

        @Override
        public long getInputAmperage() {
            return inputAmperage(port.nodes);
        }

        @Override
        public long getInputVoltage() {
            return inputVoltage(port.nodes);
        }

        @Override
        public boolean isOneProbeHidden() {
            return true;
        }
    }
}
