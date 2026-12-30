package com.norwood.wfcore.power.heat;

import com.gregtechceu.gtceu.common.data.GTBlocks;

import net.minecraft.world.level.block.Block;

import com.norwood.wfcore.reactor.ReactorTuning;
import com.norwood.wfcore.reactor.SteamGrade;

import java.util.function.Supplier;

/** What stands on a heating bed: a drum with a round top. 'C' casing or hatch, 'D' and 'H' casing the model replaces, 'P' riser pipe, 'A' air. */
public enum BoilerKind {

    SMALL("boiler_small", 3, 4, 1, 96, SteamGrade.LOW, GTBlocks.CASING_BRONZE_BRICKS, GTBlocks.CASING_BRONZE_PIPE, "machine_casing_bronze_plated_bricks", "bronze", 0xE09A4A),
    BRONZE("boiler_bronze", 5, 6, 2, 400, SteamGrade.LOW, GTBlocks.CASING_BRONZE_BRICKS, GTBlocks.CASING_BRONZE_PIPE, "machine_casing_bronze_plated_bricks", "bronze", 0xE09A4A),
    STEEL("boiler_steel", 5, 6, 2, 900, SteamGrade.HIGH_PRESSURE, GTBlocks.CASING_STEEL_SOLID, GTBlocks.CASING_STEEL_PIPE, "machine_casing_solid_steel", "steel", 0x8A8882),
    TITANIUM("boiler_titanium", 5, 6, 2, 1_600, SteamGrade.HIGH_PRESSURE, GTBlocks.CASING_TITANIUM_STABLE, GTBlocks.CASING_TITANIUM_PIPE, "machine_casing_stable_titanium", "titanium", 0xD9A6D9),
    TUNGSTENSTEEL("boiler_tungstensteel", 5, 6, 2, 3_200, SteamGrade.SUPERHEATED, GTBlocks.CASING_TUNGSTENSTEEL_ROBUST, GTBlocks.CASING_TUNGSTENSTEEL_PIPE, "machine_casing_robust_tungstensteel", "tungstensteel", 0x8C9CC8),
    /** High pressure steam to superheated instead of water to steam. */
    SUPERHEATER("heat_superheater", 5, 6, 2, 900, SteamGrade.SUPERHEATED, GTBlocks.CASING_INVAR_HEATPROOF, GTBlocks.CASING_STEEL_PIPE, "machine_casing_heatproof", "steel", 0x9CC79A);

    public final String id, sheet, pipeSheet;
    public final int width, height;
    /** Layers of the round top, and of the wall below the controller. */
    public final int cap;
    /** Of the plates between the ribs. */
    public final int colour;
    public final Supplier<? extends Block> casing, pipe;
    public final String[][] slices;
    public final SteamGrade strongest;
    /** Most heat it turns into steam, EU/t. */
    final ReactorTuning.Setting rate;

    BoilerKind(String id, int width, int height, int cap, double rate, SteamGrade strongest, Supplier<? extends Block> casing, Supplier<? extends Block> pipe, String sheet,
               String pipeSheet, int colour) {
        this.id = id;
        this.width = width;
        this.height = height;
        this.cap = cap;
        this.colour = colour;
        this.strongest = strongest;
        this.casing = casing;
        this.pipe = pipe;
        this.sheet = sheet;
        this.pipeSheet = pipeSheet;
        this.rate = HeatContent.TUNING.setting(id + "_max_heat_per_tick", rate);
        slices = Footprint.slices(width, height, (side, up, back) -> {
            int middle = width / 2, off = up - (height - 1 - cap);
            boolean inside = Footprint.inside(width, side, back), last = up == height - 1;
            if (side == middle && back == middle) return last ? 'H' : 'P';
            if (inside) return last || up == 0 ? 'H' : 'A';
            if (off > 1) return ' ';
            if (Footprint.corner(width, side, back)) return off == 1 ? ' ' : 'D';
            return off == 1 ? 'H' : up == cap && back == 0 && side == middle ? 'S' : 'C';
        });
    }
}
