package com.norwood.wfcore.power.storage;

import net.minecraft.world.item.ItemStack;

import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.capability.GTCapabilityHelper;
import com.gregtechceu.gtceu.api.item.capability.ElectricItem;
import com.gregtechceu.gtceu.common.data.item.GTDataComponents;

import java.util.ArrayList;
import java.util.List;

/**
 * The batteries of one buffer as a single charge. Members are the batteries the buffer may both charge and discharge;
 * everything else in the slots stays with GT's per item handling ({@link #others()}).
 */
public final class BatteryPool {

    private static final double REBUILD_WEAR = 0.005;

    private record Member(ItemStack stack, ElectricItem item, long start, long max, long nominal, double rate) {}

    private final List<Member> members = new ArrayList<>();
    private final List<ItemStack> others = new ArrayList<>();
    private final long total;
    private final long usable;
    private final long dischargeLimit;
    private final long chargeLimit;
    private final double chargeFactor;
    private final double heat;
    private long stored;
    private double weighted;

    BatteryPool(List<ItemStack> stacks, int tier, long inputAmpsPerItem, double temperature) {
        long sum = 0, max = 0, out = 0, in = 0;
        for (ItemStack stack : stacks) {
            if (stack.isEmpty() || Cells.dead(stack)) continue;
            if (GTCapabilityHelper.getElectricItem(stack) instanceof ElectricItem item && pooled(stack, item, tier)) {
                long raw = stack.get(GTDataComponents.ENERGY_CONTENT).maxCharge();
                Member member = new Member(stack, item, item.getCharge(), item.getMaxCharge(),
                        Cells.nominal(stack, raw, item.getTier(), true), StorageTuning.wearRate(stack));
                members.add(member);
                sum += member.start;
                max += member.max;
                out += GTValues.V[item.getTier()];
                in += GTValues.V[item.getTier()] * inputAmpsPerItem;
            } else {
                others.add(stack);
            }
        }
        stored = sum;
        total = max;
        usable = (long) (max * StorageTuning.coldCapacity(temperature));
        dischargeLimit = out;
        chargeLimit = in;
        chargeFactor = StorageTuning.coldCharge(temperature);
        heat = StorageTuning.heatWear(temperature);
    }

    private static boolean pooled(ItemStack stack, ElectricItem item, int tier) {
        var content = stack.get(GTDataComponents.ENERGY_CONTENT);
        return content != null && !content.infinite() && item.chargeable() && item.canProvideChargeExternally() &&
                item.getTier() <= tier && item.getMaxCharge() < Long.MAX_VALUE / 64;
    }

    public int size() {
        return members.size();
    }

    /** Slots outside the pool: tools, FE items, batteries of a higher tier. */
    public List<ItemStack> others() {
        return others;
    }

    public long stored() {
        return stored;
    }

    /** Usable capacity: worn, and less in the cold. */
    public long capacity() {
        return usable;
    }

    /** Share of the normal charging amperage, below 1 in the cold. */
    public double chargeFactor() {
        return chargeFactor;
    }

    /** Takes up to {@code amount} EU in; returns what went in. */
    public long charge(long amount) {
        long taken = Math.max(0, Math.min(Math.min(amount, chargeLimit), usable - stored));
        stored += taken;
        return taken;
    }

    /** Gives up to {@code amount} EU out; returns what came out, and counts its wear. */
    public long discharge(long amount) {
        long given = Math.max(0, Math.min(Math.min(amount, dischargeLimit), stored));
        if (given > 0) {
            weighted += given * StorageTuning.stress((double) stored / total);
            stored -= given;
        }
        return given;
    }

    /** True once the pool has worn enough for the items, and so the capacity, to need updating. */
    public boolean worn() {
        return weighted > total * StorageTuning.LIFE.get() * REBUILD_WEAR;
    }

    void write() {
        if (members.isEmpty()) return;
        long delta = stored;
        for (Member member : members) delta -= member.start;
        if (delta != 0) {
            long[] room = new long[members.size()];
            for (int i = 0; i < room.length; i++) {
                Member member = members.get(i);
                room[i] = delta > 0 ? member.max - member.start : member.start;
            }
            long[] share = Wear.split(Math.abs(delta), room);
            for (int i = 0; i < share.length; i++) {
                Member member = members.get(i);
                if (share[i] != 0) member.item.setCharge(member.start + (delta > 0 ? share[i] : -share[i]));
            }
        }
        if (weighted > 0) {
            for (Member member : members) {
                double part = weighted * ((double) member.max / total) * heat;
                double added = Wear.added(part, member.rate, member.nominal, StorageTuning.LIFE.get());
                member.stack.set(StorageContent.WEAR.get(), Cells.wear(member.stack).plus(added));
            }
            weighted = 0;
        }
    }
}
