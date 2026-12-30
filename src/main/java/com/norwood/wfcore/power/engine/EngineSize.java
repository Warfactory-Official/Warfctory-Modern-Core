package com.norwood.wfcore.power.engine;

import com.gregtechceu.gtceu.common.data.GTBlocks;

import net.minecraft.world.level.block.Block;

import com.tterrag.registrate.util.entry.BlockEntry;

import java.util.Arrays;

/**
 * The two engine blocks. Slices: 'C' casing or hatch, 'E' casing under the model, 'P' exhaust, 'A' air for the works,
 * ' ' anything.
 */
public enum EngineSize {

    SMALL(GTBlocks.CASING_STEEL_SOLID, GTBlocks.CASING_STEEL_PIPE, "solid_steel", 4, 0, 30, 1.5, 2.95, new String[] { " CSC ", " EEE ", "EEEEE", "E P E" }, new String[] { " CCC ", " AAA ", " AAA ", "E P E" },
            new String[] { " CCC ", " EEE ", "EEEEE", "E P E" }),
    LARGE(GTBlocks.CASING_TITANIUM_STABLE, GTBlocks.CASING_TITANIUM_PIPE, "stable_titanium", 8, 1, 200, 5 / 3.0, 3.93, new String[] { " CCSCC ", "  EEE  ", " EEEEE ", "EEE EEE", "EE P EE" },
            new String[] { " CCCCC ", " AAAAA ", " AAAAA ", " AAAAA ", "EE P EE" },
            new String[] { " CCCCC ", "  EEE  ", " EEEEE ", "EEE EEE", "EE P EE" });

    public static final int LEAST_ROWS = 2;

    /** Of the block; mends a blown slot. */
    public final BlockEntry<Block> casing;
    final BlockEntry<Block> exhaust;
    final String sheet;
    /** Most pairs of cylinders. */
    public final int rows;
    /** Column of the crankshaft, and the layer of heads and exhaust. */
    public final int middle, top;
    final int inset, firstCharge;
    /** Height of the crankshaft, and from there along a bank to its cover. */
    public final double axis;
    final double cover;
    final String[] front, bay, rear;

    EngineSize(BlockEntry<Block> casing, BlockEntry<Block> exhaust, String sheet, int rows, int inset, int firstCharge, double axis, double cover, String[] front, String[] bay, String[] rear) {
        this.casing = casing;
        this.exhaust = exhaust;
        this.sheet = sheet;
        this.rows = rows;
        this.inset = inset;
        this.firstCharge = firstCharge;
        this.axis = axis;
        this.cover = cover;
        this.front = front;
        this.bay = bay;
        this.rear = rear;
        middle = front[0].length() / 2;
        top = front.length - 1;
    }

    public int cylinders() {
        return rows * 2;
    }

    /** An engine of {@code rows} pairs of cylinders; the flywheel takes one more bay. */
    public String[][] slices(int rows) {
        String[][] slices = new String[rows + 4][];
        Arrays.fill(slices, bay);
        slices[0] = front;
        slices[rows + 2] = slices[rows + 3] = rear;
        return slices;
    }

    /** Displacement of one cylinder; a portable engine's is 1. */
    public double bore() {
        return (this == LARGE ? EngineContent.LARGE_BORE : EngineContent.SMALL_BORE).get();
    }

    /** What the block withstands, EU per stroke and unit of displacement, however strong the cylinder. */
    public double pressureLimit() {
        return this == LARGE ? Double.MAX_VALUE : EngineContent.SMALL_PRESSURE.get();
    }
}
