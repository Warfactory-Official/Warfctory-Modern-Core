package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.chemical.material.properties.FluidPipeProperties;
import com.gregtechceu.gtceu.api.fluids.FluidConstants;
import com.gregtechceu.gtceu.api.fluids.FluidState;
import com.gregtechceu.gtceu.api.fluids.GTFluid;
import com.gregtechceu.gtceu.api.fluids.attribute.FluidAttribute;
import com.gregtechceu.gtceu.common.blockentity.FluidPipeBlockEntity;
import com.gregtechceu.gtceu.utils.EntityDamageUtil;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

import com.norwood.wfcore.span.SpanEnds;
import com.wf.wflib.core.api.HitRouter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * One GT fluid pipe block's tanks + {@code FluidPipeBlockEntity#update} over abstract neighbour slots.
 * Slot bits replace GT's 6 face bits; reset-on-all-received only when {@code slots >= 6}.
 * {@link #shared}: filled across a span boundary, possibly from another region thread => tank writes under its
 * monitor, never held while filling a target. Divergence: GT {@code checkAndDestroy} on fill -> next own tick.
 */
final class PipeNode {

    interface Site {

        Level level();

        int slots();

        @Nullable
        IFluidHandler target(int slot);

        boolean shut();

        Vec3 at();

        /** GT {@code removeBlock(pipe)}. */
        void remove();
    }

    final FluidPipeProperties props;
    final FluidStack[] tanks;
    private long received, oldReceived;
    private long timer;
    private final int offset = GTValues.RNG.nextInt(20);
    @Nullable
    private Site site;
    volatile boolean removed;
    private boolean dirty;
    private final boolean shared;
    private int hazard;

    PipeNode(FluidPipeProperties props, boolean shared) {
        this.props = props;
        this.shared = shared;
        this.tanks = new FluidStack[props.getChannels()];
        Arrays.fill(tanks, FluidStack.EMPTY);
    }

    int capacity() {
        return props.getThroughput() * 20;
    }

    void bind(Site site) {
        this.site = site;
    }

    long offsetTimer() {
        return timer + offset;
    }

    void tick(Level level) {
        timer++;
        int h = takeHazard();
        for (int c = 0; h != 0 && !removed; c++, h >>>= 1) if ((h & 1) != 0) checkAndDestroy(c);
        if (offsetTimer() % FluidPipeBlockEntity.FREQUENCY != 0 || site == null || site.shut()) return;
        int slots = site.slots();
        if (slots >= 6 && Long.bitCount(received) == slots) received = 0;
        boolean distribute = oldReceived == received;
        for (int i = 0, j = GTValues.RNG.nextInt(tanks.length); i < tanks.length && !removed; i++) {
            int index = (i + j) % tanks.length;
            FluidStack fluid = tanks[index];
            if (fluid.isEmpty()) continue;
            if (fluid.getAmount() <= 0) {
                take(index, 0);
                continue;
            }
            if (distribute) {
                distribute(index, fluid, slots);
                received = 0;
            }
        }
        oldReceived = received;
    }

    /** GT {@code distributeFluid}; covers N/A. */
    private void distribute(int channel, FluidStack fluid, int slots) {
        List<Transaction> txs = new ArrayList<>();
        int amount = fluid.getAmount();
        FluidStack max = fluid.copy();
        double available = 0;
        for (int i = 0, j = GTValues.RNG.nextInt(slots); i < slots; i++) {
            int slot = (i + j) % slots;
            if ((received & (1L << slot)) != 0) continue;
            IFluidHandler target = site.target(slot);
            if (target == null) continue;
            int drainable = Math.min(tanks[channel].getAmount(), max.getAmount());
            if (drainable <= 0) continue;
            int filled = Math.min(target.fill(max, IFluidHandler.FluidAction.SIMULATE), drainable);
            if (filled > 0) {
                txs.add(new Transaction(target, filled));
                available += filled;
            }
            max.setAmount(amount);
        }
        if (available <= 0) return;
        double maxAmount = Math.min(capacity() / 2, fluid.getAmount());
        for (Transaction tx : txs) {
            if (available > maxAmount) tx.amount = Mth.floor(tx.amount * maxAmount / available);
            if (tx.amount == 0) {
                if (tanks[channel].getAmount() <= 0) break;
                tx.amount = 1;
            } else if (tx.amount < 0) continue;
            FluidStack insert = fluid.copyWithAmount(tx.amount);
            if (insert.isEmpty()) continue;
            int inserted = tx.target.fill(insert, IFluidHandler.FluidAction.EXECUTE);
            if (inserted > 0) take(channel, inserted);
        }
    }

    private void take(int channel, int amount) {
        if (shared) {
            synchronized (this) {
                take0(channel, amount);
            }
        } else {
            take0(channel, amount);
        }
    }

    private void take0(int channel, int amount) {
        dirty = true;
        FluidStack t = tanks[channel];
        int left = t.getAmount() - amount;
        tanks[channel] = left <= 0 ? FluidStack.EMPTY : t.copyWithAmount(left);
    }

    private int takeHazard() {
        if (!shared) {
            int h = hazard;
            hazard = 0;
            return h;
        }
        synchronized (this) {
            int h = hazard;
            hazard = 0;
            return h;
        }
    }

    private IFluidHandler[] handlers = new IFluidHandler[0];

    IFluidHandler handler(int fromSlot) {
        IFluidHandler[] h = handlers;
        if (fromSlot >= h.length) {
            h = Arrays.copyOf(h, fromSlot + 1);
            handlers = h;
        }
        if (h[fromSlot] == null) h[fromSlot] = new Handler(fromSlot);
        return h[fromSlot];
    }

    /** Contents changed since last call. */
    boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    /** GT {@code PipeTankList}. */
    private final class Handler implements IFluidHandler {

        private final int from;

        Handler(int from) {
            this.from = from;
        }

        private boolean closed() {
            return removed || site == null || site.shut();
        }

        @Override
        public int getTanks() {
            return tanks.length;
        }

        @Override
        public @NotNull FluidStack getFluidInTank(int tank) {
            return tanks[tank];
        }

        @Override
        public int getTankCapacity(int tank) {
            return capacity();
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
            return true;
        }

        private int findChannel(FluidStack stack) {
            int empty = -1;
            for (int i = tanks.length - 1; i >= 0; i--) {
                if (tanks[i].isEmpty()) empty = i;
                else if (FluidStack.isSameFluidSameComponents(tanks[i], stack)) return i;
            }
            return empty;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            if (!shared) return fill0(resource, action);
            synchronized (PipeNode.this) {
                return fill0(resource, action);
            }
        }

        private int fill0(FluidStack resource, FluidAction action) {
            int channel;
            if (closed() || resource.isEmpty() || (channel = findChannel(resource)) < 0) return 0;
            FluidStack current = tanks[channel];
            if (current.isEmpty()) {
                FluidStack fresh = resource.copyWithAmount(Math.min(capacity(), resource.getAmount()));
                if (action.execute()) {
                    dirty = true;
                    tanks[channel] = fresh;
                    received |= 1L << from;
                    hazard |= 1 << channel;
                }
                return fresh.getAmount();
            }
            int add = Math.min(capacity() - current.getAmount(), resource.getAmount());
            if (add <= 0) return 0;
            if (action.execute()) {
                dirty = true;
                tanks[channel] = current.copyWithAmount(current.getAmount() + add);
                received |= 1L << from;
                hazard |= 1 << channel;
            }
            return add;
        }

        @Override
        public @NotNull FluidStack drain(int maxDrain, FluidAction action) {
            if (!shared) return drain0(maxDrain, action);
            synchronized (PipeNode.this) {
                return drain0(maxDrain, action);
            }
        }

        private FluidStack drain0(int maxDrain, FluidAction action) {
            if (closed() || maxDrain <= 0) return FluidStack.EMPTY;
            for (int i = 0; i < tanks.length; i++) {
                if (tanks[i].isEmpty()) continue;
                FluidStack out = tanks[i].copyWithAmount(Math.min(maxDrain, tanks[i].getAmount()));
                if (action.execute()) take0(i, out.getAmount());
                return out;
            }
            return FluidStack.EMPTY;
        }

        @Override
        public @NotNull FluidStack drain(FluidStack resource, FluidAction action) {
            if (!shared) return drain0(resource, action);
            synchronized (PipeNode.this) {
                return drain0(resource, action);
            }
        }

        private FluidStack drain0(FluidStack resource, FluidAction action) {
            if (closed() || resource.isEmpty()) return FluidStack.EMPTY;
            for (int i = 0; i < tanks.length; i++) {
                if (!FluidStack.isSameFluidSameComponents(tanks[i], resource)) continue;
                FluidStack out = tanks[i].copyWithAmount(Math.min(resource.getAmount(), tanks[i].getAmount()));
                if (action.execute()) take0(i, out.getAmount());
                return out;
            }
            return FluidStack.EMPTY;
        }
    }

    /** GT {@code checkAndDestroy}. */
    private void checkAndDestroy(int channel) {
        FluidStack stack = tanks[channel];
        if (stack.isEmpty()) return;
        Fluid fluid = stack.getFluid();
        int temperature = fluid.getFluidType().getTemperature(stack);
        boolean burning = props.getMaxFluidTemperature() < temperature;
        boolean leaking = !props.isGasProof() && fluid.getFluidType().getDensity(stack) < 0;
        boolean shattering = !props.isCryoProof() && temperature < FluidConstants.CRYOGENIC_FLUID_THRESHOLD;
        boolean corroding = false, melting = false;
        if (fluid instanceof GTFluid attributed) {
            FluidState state = attributed.getState();
            if (!props.canContain(state)) {
                leaking = state == FluidState.GAS;
                melting = state == FluidState.PLASMA;
            }
            if (burning && state == FluidState.PLASMA && props.canContain(FluidState.PLASMA)) burning = false;
            for (FluidAttribute attribute : attributed.getAttributes()) {
                if (!props.canContain(attribute)) corroding = true;
            }
        }
        if (site != null && (burning || leaking || corroding || shattering || melting)) {
            destroy(channel, temperature, burning, leaking, corroding, shattering, melting);
        }
    }

    /** GT {@code destroyPipe}; block removal => {@link Site#remove}, positions at {@link Site#at}. */
    private void destroy(int channel, int temperature, boolean burning, boolean leaking, boolean corroding,
                         boolean shattering, boolean melting) {
        if (!(site.level() instanceof ServerLevel level)) return;
        Vec3 at = site.at();
        BlockPos pos = BlockPos.containing(at);
        boolean loaded = SpanEnds.full(level, pos);
        if (offsetTimer() % 10 == 0) {
            level.playSound(null, at.x, at.y, at.z, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
        }
        if (leaking) {
            particles(level, at, ParticleTypes.SMOKE, 7 + GTValues.RNG.nextInt(2));
            scale(channel, 9, 10);
            if (loaded && offsetTimer() % 20 == 0) temperatureDamage(level, at, 2, temperature);
            if (GTValues.RNG.nextInt(burning ? 3 : 7) == 0) {
                explode(level, at, 1.0f + GTValues.RNG.nextFloat(), loaded);
                return;
            }
        }
        if (corroding) {
            particles(level, at, ParticleTypes.CRIT, 3 + GTValues.RNG.nextInt(2));
            scale(channel, 3, 4);
            if (loaded && offsetTimer() % 20 == 0) {
                SpanEnds.atOwner(level, pos, () -> {
                    for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(1))) {
                        HitRouter.apply(level, e, () -> EntityDamageUtil.applyChemicalDamage(e, 2));
                    }
                });
            }
            if (GTValues.RNG.nextInt(10) == 0) {
                take(channel, Integer.MAX_VALUE);
                remove();
                return;
            }
        }
        if (burning || melting) {
            particles(level, at, ParticleTypes.FLAME, (melting ? 7 : 3) + GTValues.RNG.nextInt(2));
            scale(channel, 1, 4);
            if (loaded && GTValues.RNG.nextInt(4) == 0) {
                SpanEnds.atOwner(level, pos, () -> FluidPipeBlockEntity.setNeighboursToFire(level, pos));
            }
            if (loaded && melting && offsetTimer() % 20 == 0) temperatureDamage(level, at, 2, temperature);
            if (GTValues.RNG.nextInt(10) == 0) {
                take(channel, Integer.MAX_VALUE);
                remove();
                if (loaded) SpanEnds.atOwner(level, pos, () -> {
                    if (level.isEmptyBlock(pos)) level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
                });
                return;
            }
        }
        if (shattering) {
            particles(level, at, ParticleTypes.CLOUD, 3 + GTValues.RNG.nextInt(2));
            scale(channel, 1, 4);
            if (loaded && offsetTimer() % 20 == 0) temperatureDamage(level, at, 2, temperature);
            if (GTValues.RNG.nextInt(10) == 0) {
                take(channel, Integer.MAX_VALUE);
                remove();
            }
        }
    }

    private void remove() {
        if (removed) return;
        removed = true;
        site.remove();
    }

    private void scale(int channel, int num, int den) {
        FluidStack t = tanks[channel];
        take(channel, t.getAmount() - Math.max(0, t.getAmount() * num / den));
    }

    /** Segment cells lie along the span: world effects on the cell's owner, none in unloaded chunks. */
    private void explode(ServerLevel level, Vec3 at, float power, boolean loaded) {
        remove();
        level.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y, at.z, 10, 0.2, 0.2, 0.2, 0.0);
        if (loaded) SpanEnds.atOwner(level, BlockPos.containing(at),
                () -> level.explode(null, at.x, at.y, at.z, power, Level.ExplosionInteraction.NONE));
    }

    private static void temperatureDamage(ServerLevel level, Vec3 at, double reach, int temperature) {
        BlockPos pos = BlockPos.containing(at);
        SpanEnds.atOwner(level, pos, () -> {
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(reach))) {
                HitRouter.apply(level, e, () -> EntityDamageUtil.applyTemperatureDamage(e, temperature, 2.0F, 10));
            }
        });
    }

    /** GT {@code FluidPipeBlockEntity#spawnParticles} with UP direction. */
    private static void particles(ServerLevel level, Vec3 at, ParticleOptions type, int count) {
        level.sendParticles(type, at.x, at.y, at.z, count,
                GTValues.RNG.nextDouble() * 0.1, 0.2 + GTValues.RNG.nextDouble() * 0.1,
                GTValues.RNG.nextDouble() * 0.1, 0.1);
    }

    private static final class Transaction {

        final IFluidHandler target;
        int amount;

        Transaction(IFluidHandler target, int amount) {
            this.target = target;
            this.amount = amount;
        }
    }

    ListTag save(HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (FluidStack t : tanks) list.add(t.isEmpty() ? new CompoundTag() : t.save(registries));
        return list;
    }

    void load(ListTag list, HolderLookup.Provider registries) {
        for (int i = 0; i < tanks.length && i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            tanks[i] = t.isEmpty() ? FluidStack.EMPTY : FluidStack.parseOptional(registries, t);
        }
    }

    static ListTag saveAll(PipeNode[] nodes, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (PipeNode n : nodes) list.add(n.save(registries));
        return list;
    }

    static void loadAll(PipeNode[] nodes, ListTag list, HolderLookup.Provider registries) {
        for (int i = 0; i < nodes.length && i < list.size(); i++) nodes[i].load(list.getList(i), registries);
    }
}
