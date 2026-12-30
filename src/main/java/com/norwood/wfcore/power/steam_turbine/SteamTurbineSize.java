package com.norwood.wfcore.power.steam_turbine;

import com.gregtechceu.gtceu.common.data.GTBlocks;

import net.minecraft.world.level.block.Block;

import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.SteamGrade;
import com.tterrag.registrate.util.entry.BlockEntry;

/**
 * The two steam turbines. Slices: 'C' casing or hatch, 'H' casing under the model, 'A' air for the rotors, ' ' anything.
 * The small one's shaft runs back from the controller, the large one's to the side.
 */
public enum SteamTurbineSize {

    SMALL(GTBlocks.CASING_BRONZE_BRICKS, new String[][] {
            { "CSC", "HHH", "HHH" }, { "CCC", "HAH", " A " }, { "CCC", "HAH", " A " }, { "CCC", "HAH", " A " }, { "CCC", " H ", " H " } },
            false, 1, 0, 0.5F, 1.98F, 1.92F, 2.89F),
    LARGE(GTBlocks.CASING_STEEL_TURBINE, large(), true, 7, 2, 0, 2.5F, -2.5F, -0.5F, 2, 5.4F);

    public final BlockEntry<Block> casing;
    public final String[][] slices;
    /** Shaft parallel to the controller's face. */
    public final boolean lengthwise;
    /** Cell the model stands on, and how far before its middle the model's origin lies along the shaft. */
    final int side, back;
    public final float before;
    /** Height of the shaft over the lowest layer. */
    public final float axis;
    /** Middle of each stage's rotor along the shaft, from the model's origin. */
    public final float[] along;
    public final int stages;

    SteamTurbineSize(BlockEntry<Block> casing, String[][] slices, boolean lengthwise, int side, int back, float before, float axis, float... along) {
        this.casing = casing;
        this.slices = slices;
        this.lengthwise = lengthwise;
        this.side = side;
        this.back = back;
        this.before = before;
        this.axis = axis;
        this.along = along;
        stages = along.length;
    }

    private static String[][] large() {
        String[] middle = { "CCCCCCCCCCCCCCC", "HHHHHHHHHHHHHHH", "HHHHAAAAAAAAAAH", "HHHHAAAAAAAAAAH", "        AAAAAAH" };
        String[] side = { "CCCCCCCCCCCCCCC", "HHHHHHHHHHHHHHH", "HHHHHHHHAAAAAAH", "HHHHAAAAAAAAAAH", "        AAAAAAH" };
        String[] back = { "CCCCCCCCCCCCCCC", "        HHHHHHH", "        HHHHHHH", "        AAAAAAH", "               " };
        String[] front = back.clone();
        front[0] = "CCCCCCCSCCCCCCC";
        return new String[][] { front, side, middle, side, back };
    }

    /** Stage 0 takes the best steam the turbine is made for, the last one plain steam. */
    public SteamGrade grade(int stage) {
        return SteamGrade.values()[stages - 1 - stage];
    }

    private ReactorTuning.Setting flow(int stage) {
        return this == LARGE ? SteamTurbineContent.STAGE_FLOW[stage] : SteamTurbineContent.SMALL_FLOW[stage];
    }

    private double exponent() {
        return this == LARGE ? SteamTurbineContent.SIZE_EXPONENT.get() : SteamTurbineContent.SMALL_EXPONENT.get();
    }

    /** Bulk of a rotor against one of 100 % power. */
    double bulk(int powerPercent) {
        return SteamTurbineSim.size(powerPercent, exponent());
    }

    /** Flow that suits a rotor of that power in {@code stage}, mB/t. */
    public double optimal(int stage, int powerPercent, double flowFactor) {
        return bulk(powerPercent) * flow(stage).get() * flowFactor;
    }

    /** EU a matched mB does on the shaft. */
    public static double work(SteamGrade grade, int efficiencyPercent) {
        return grade.euPerMb / 4 * SteamTurbineSim.efficiency(efficiencyPercent, SteamTurbineContent.ROTOR_LOSS.get());
    }

    double inertia() {
        return SteamTurbineContent.INERTIA.get() * (this == LARGE ? 1 : SteamTurbineContent.SMALL_INERTIA.get());
    }

    /** Blast and debris when it goes, against the large one. */
    double violence() {
        return this == LARGE ? 1 : 0.5;
    }
}
