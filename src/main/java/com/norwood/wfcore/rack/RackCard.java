package com.norwood.wfcore.rack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.GTValues;

/** What a shelf holds. {@code compute}: CWU/t, {@code memory}: CWU/t it lets through, {@code cooling}: heat it carries off at {@link ServerRackMachine#RATED_RISE}. */
public record RackCard(Kind kind, int tier, int compute, int memory, int cooling, int heat, int power) {

    public enum Kind {
        CPU("Processor Card"),
        RAM("Memory Card"),
        FAN("Fan Card"),
        AI("AI Accelerator Card");

        public final String label;

        Kind(String label) {
            this.label = label;
        }
    }

    /** CWU/t of an MV processor; doubles each tier. */
    private static final int BASE = 16;

    public static final List<RackCard> ALL = new ArrayList<>();

    static {
        for (int tier = GTValues.MV; tier <= GTValues.IV; tier++) {
            int cpu = BASE << (tier - GTValues.MV);
            ALL.add(new RackCard(Kind.CPU, tier, cpu, 0, 0, cpu, cpu * 2));
            ALL.add(new RackCard(Kind.RAM, tier, 0, cpu * 4, 0, 0, cpu / 4));
            ALL.add(new RackCard(Kind.FAN, tier, 0, 0, cpu * 4, 0, cpu / 4));
            if (tier >= GTValues.EV) {
                ALL.add(new RackCard(Kind.AI, tier, cpu * 5 / 2, 0, 0, cpu * 5, cpu * 15 / 2));
            }
        }
    }

    /** As the models, textures and items are named. */
    public String id() {
        return kind.name().toLowerCase(Locale.ROOT) + "_" + GTValues.VN[tier].toLowerCase(Locale.ROOT);
    }

    @Nullable
    public static RackCard of(ItemStack stack) {
        return stack.getItem() instanceof RackCardItem item ? item.card : null;
    }

    /** 0 = empty. */
    static int code(ItemStack stack) {
        return ALL.indexOf(of(stack)) + 1;
    }
}
