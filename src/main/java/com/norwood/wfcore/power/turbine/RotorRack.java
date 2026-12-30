package com.norwood.wfcore.power.turbine;

import com.gregtechceu.gtceu.api.machine.trait.notifiable.NotifiableItemStackHandler;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.sound.WFSounds;
import org.jetbrains.annotations.Nullable;

/** The rotors on one shaft. Clients see each as an int: metal index above the low byte, percent worn in it. */
public final class RotorRack {

    private static final int WEAR_BITS = 8, WEAR_MASK = (1 << WEAR_BITS) - 1;

    public final NotifiableItemStackHandler slots;
    public final boolean small;
    private final double[] owed;

    public RotorRack(NotifiableItemStackHandler slots, boolean small) {
        this.slots = slots;
        this.small = small;
        owed = new double[slots.getSlots()];
    }

    public int size() {
        return owed.length;
    }

    public boolean fits(ItemStack stack) {
        return (small ? TurbineRotors.isSmall(stack) : TurbineRotors.isLarge(stack)) && TurbineRotors.metal(stack) != null;
    }

    @Nullable
    public TurbineRotors.Metal metal(int slot) {
        ItemStack stack = slots.getStackInSlot(slot);
        return fits(stack) ? TurbineRotors.metal(stack) : null;
    }

    /** Fills {@code data}; true when that changed it. */
    public boolean read(int[] data) {
        boolean changed = false;
        for (int i = 0; i < data.length; i++) {
            TurbineRotors.Metal metal = metal(i);
            ItemStack stack = slots.getStackInSlot(i);
            int next = metal == null ? 0 : metal.index() << WEAR_BITS | 100 * stack.getDamageValue() / Math.max(1, stack.getMaxDamage());
            changed |= data[i] != next;
            data[i] = next;
        }
        return changed;
    }

    @Nullable
    public static TurbineRotors.Metal metal(int[] data, int slot) {
        return TurbineRotors.metal(data[slot] >> WEAR_BITS);
    }

    /** Percent. */
    public static int worn(int[] data, int slot) {
        return data[slot] & WEAR_MASK;
    }

    /** Material ARGB, 0 = empty slot. */
    public static int color(int[] data, int slot) {
        TurbineRotors.Metal metal = metal(data, slot);
        return metal == null ? 0 : metal.color();
    }

    public static boolean isWearingOut(int[] data) {
        for (int one : data) {
            if ((one & WEAR_MASK) >= TurbineRotors.WORN_WARNING.get() * 100) return true;
        }
        return false;
    }

    /** Adds {@code points} of damage; true when the rotor has reached its end. */
    public boolean wear(int slot, double points) {
        TurbineRotors.Metal metal = metal(slot);
        if (metal == null) return false;
        owed[slot] += points * metal.wear();
        int whole = (int) owed[slot];
        if (whole == 0) return false;
        owed[slot] -= whole;
        ItemStack stack = slots.getStackInSlot(slot).copy();
        stack.setDamageValue(Math.min(stack.getMaxDamage(), stack.getDamageValue() + whole));
        slots.setStackInSlot(slot, stack);
        return stack.getDamageValue() >= stack.getMaxDamage();
    }

    /** Empties {@code slot}; the rotor flies off the shaft, or breaks up. */
    public void launch(ServerLevel level, int slot, Vec3 from, Vec3 shaft, boolean spent) {
        TurbineRotors.Metal metal = metal(slot);
        if (metal == null) return;
        ItemStack stack = slots.getStackInSlot(slot);
        slots.setStackInSlot(slot, ItemStack.EMPTY);
        owed[slot] = 0;
        if (metal.shatters()) ThrownRotorEntity.shatter(level, from, stack, small);
        else ThrownRotorEntity.launch(level, from, shaft, stack, small, spent);
    }

    /** The end of a rotor in service: it goes, the turbine stays. */
    public void spend(ServerLevel level, int slot, Vec3 from, Vec3 shaft) {
        level.playSound(null, BlockPos.containing(from), WFSounds.TURBINE_BURST.get(), SoundSource.BLOCKS, 3, 1.2F);
        level.explode(null, from.x, from.y + (small ? 1 : 2), from.z, (float) (TurbineRotors.SPENT_BLAST.get() * (small ? 0.7 : 1)),
                Level.ExplosionInteraction.NONE);
        launch(level, slot, from, shaft, true);
    }
}
