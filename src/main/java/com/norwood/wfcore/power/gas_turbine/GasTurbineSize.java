package com.norwood.wfcore.power.gas_turbine;

import com.gregtechceu.gtceu.common.data.GTBlocks;

import net.minecraft.world.level.block.Block;

import com.tterrag.registrate.util.entry.BlockEntry;

/**
 * The two gas turbines; the shaft runs back from the exhaust over the controller to the air intake. Slices: 'C' casing
 * or hatch, 'H' casing under the model, 'A' air for the rotors, ' ' anything.
 */
public enum GasTurbineSize {

    SMALL(GTBlocks.CASING_STEEL_SOLID, new String[][] {
            { "CSC", "HHH", "HHH" }, { "CCC", "HHH", "HHH" }, { "CCC", "HAH", " A " }, { "CCC", " H ", " H " },
            { "CCC", "HAH", " A " }, { "CCC", "HAH", " A " } },
            1, 1.92F, 4.4F, 2.1F, 0.84F, 2.95F, 0.34F),
    LARGE(GTBlocks.CASING_STAINLESS_TURBINE, large(), 2, 3, 9.7F, 5, 2, 4.95F, 1.3F);

    public final BlockEntry<Block> casing;
    public final String[][] slices;
    /** Column of the shaft. */
    public final int middle;
    /** Height of the shaft over the lowest layer. */
    public final float axis;
    /** Along the shaft from the controller's face: middle of the rotors, then of the exhaust. */
    final float compressor, turbine;
    public final float exhaust;
    /** Height and half width of the exhaust's mouth. */
    public final float mouth, reach;

    GasTurbineSize(BlockEntry<Block> casing, String[][] slices, int middle, float axis, float compressor, float turbine,
                   float exhaust, float mouth, float reach) {
        this.casing = casing;
        this.slices = slices;
        this.middle = middle;
        this.axis = axis;
        this.compressor = compressor;
        this.turbine = turbine;
        this.exhaust = exhaust;
        this.mouth = mouth;
        this.reach = reach;
    }

    private static String[][] large() {
        String[][] slices = new String[12][];
        for (int back = 0; back < slices.length; back++) {
            slices[back] = switch (back) {
                case 0 -> new String[] { "CCSCC", "HHHHH", "HHHHH", "HHHHH", "HHHHH" };
                case 3 -> new String[] { "CCCCC", "HHHHH", "HHHHH", "HHHHH", "HHHHH" };
                case 1, 2 -> new String[] { "CCCCC", "HHHHH", "HAAAH", "HAAAH", "HHHHH" };
                default -> new String[] { "CCCCC", "  H  ", "HAAAH", "HAAAH", " HHH " };
            };
        }
        return slices;
    }

    /** Fuel and power against the large one with the same rotors. */
    private double share() {
        return this == LARGE ? 1 : GasTurbineContent.SMALL_SHARE.get();
    }

    /** Most fuel a compressor of that power feeds with air, EU/t. */
    public double air(int powerPercent, double flowFactor) {
        return GasTurbineContent.AIR.get() * share() * powerPercent / 100 * flowFactor;
    }

    /** Power of a turbine rotor at its matched flow, EU/t. */
    public double power(int powerPercent, double flowFactor) {
        return GasTurbineContent.POWER.get() * share() * powerPercent / 100 * flowFactor;
    }

    /** Hottest flame a turbine rotor stands, °C. */
    public static double flameLimit(double blastKelvin, double extra) {
        return GasTurbineContent.LIMIT_BASE.get() + GasTurbineContent.LIMIT_PER_BLAST.get() *
                (blastKelvin <= 0 ? GasTurbineContent.NO_BLAST.get() : blastKelvin) + extra;
    }

    /** Blast when it goes, against the large one. */
    double violence() {
        return this == LARGE ? 1 : 0.6;
    }
}
