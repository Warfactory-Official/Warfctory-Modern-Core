package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.common.data.GTBlocks;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.function.Supplier;

/**
 * The heating beds, two blocks high. 'C' casing or hatch, 'B' casing, 'F' the part that glows, 'K'
 * the core that carries the heat up.
 */
public enum HeatBed {

    /** The fire pit: 'F' its cover, 'K' the fire, 'A' air. */
    BRICK("heat_bed_brick", 3, false, GTBlocks.CASING_COKE_BRICKS, () -> HeatContent.PIT_COVER.get(), () -> Blocks.CAMPFIRE, "machine_coke_bricks", "fuel"),
    STEEL("heat_bed_steel", 5, true, GTBlocks.CASING_STEEL_SOLID, GTBlocks.FIREBOX_STEEL, GTBlocks.CASING_STEEL_PIPE, "machine_casing_solid_steel_ctm", "fuel"),
    OIL("heat_bed_oil", 5, true, GTBlocks.CASING_INVAR_HEATPROOF, GTBlocks.FIREBOX_STEEL, GTBlocks.CASING_STEEL_PIPE, "machine_casing_heatproof_ctm", "oil"),
    ELECTRIC("heat_bed_electric", 5, true, GTBlocks.CASING_STAINLESS_CLEAN, GTBlocks.COIL_KANTHAL, GTBlocks.CASING_STEEL_PIPE, "machine_casing_clean_stainless_steel_ctm", "power");

    public final String id, sheet;
    /** Lang key part: what it burns. */
    public final String fuel;
    public final int width;
    public final Supplier<? extends Block> casing, glowing, core;
    public final String[][] slices;

    /** @param ring whether all flat sides of the lower layer glow, not only the front's middle */
    HeatBed(String id, int width, boolean ring, Supplier<? extends Block> casing, Supplier<? extends Block> glowing, Supplier<? extends Block> core, String sheet,
            String fuel) {
        this.id = id;
        this.width = width;
        this.casing = casing;
        this.glowing = glowing;
        this.core = core;
        this.sheet = sheet;
        this.fuel = fuel;
        slices = Footprint.slices(width, 2, (side, up, back) -> {
            boolean front = back == 0 && side == width / 2;
            if (Footprint.inside(width, side, back)) return ring || up == 0 ? 'K' : 'A';
            if (Footprint.corner(width, side, back)) return up == 1 ? 'C' : 'B';
            return up == 1 ? front ? 'S' : 'C' : ring || front ? 'F' : 'B';
        });
    }
}
