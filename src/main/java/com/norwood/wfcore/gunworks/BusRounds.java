package com.norwood.wfcore.gunworks;

import java.util.function.Predicate;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.items.IItemHandler;

import com.wf.wflib.ammo.api.AmmoItems;
import com.wf.wflib.ammo.api.AmmoVariant;
import com.wf.wflib.magazine.api.RoundStore;

import org.jetbrains.annotations.Nullable;

/** Rounds in {@code items}, at most {@code most} at once. */
record BusRounds(IItemHandler items, int most) implements RoundStore {

    @Nullable
    @Override
    public ResourceLocation first(Predicate<AmmoVariant> ok) {
        for (int slot = 0; slot < items.getSlots(); slot++) {
            AmmoVariant held = AmmoItems.variantOf(items.getStackInSlot(slot));
            if (held != null && ok.test(held)) {
                return held.id();
            }
        }
        return null;
    }

    private boolean holds(int slot, ResourceLocation round) {
        AmmoVariant held = AmmoItems.variantOf(items.getStackInSlot(slot));
        return held != null && held.id().equals(round);
    }

    @Override
    public int count(ResourceLocation round) {
        int found = 0;
        for (int slot = 0; slot < items.getSlots() && found < most; slot++) {
            if (holds(slot, round)) {
                found += items.getStackInSlot(slot).getCount();
            }
        }
        return Math.min(found, most);
    }

    @Override
    public int take(ResourceLocation round, int n) {
        int left = n;
        for (int slot = 0; slot < items.getSlots() && left > 0; slot++) {
            if (holds(slot, round)) {
                left -= items.extractItem(slot, left, false).getCount();
            }
        }
        return n - left;
    }

    @Override
    public void give(ResourceLocation round, int n) {
        throw new UnsupportedOperationException();
    }
}
