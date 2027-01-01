package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.Blocks;
import com.tterrag.registrate.util.entry.BlockEntry;
import java.util.Arrays;

import net.minecraft.network.chat.Component;

import net.neoforged.neoforge.common.NeoForge;

import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.multiblock.MultiPredicate;
import com.gregtechceu.gtceu.api.multiblock.pattern.BasicSliceStrategy;
import com.gregtechceu.gtceu.api.multiblock.pattern.IBlockPattern;
import com.gregtechceu.gtceu.api.multiblock.pattern.MultiblockPatternBuilder;
import com.gregtechceu.gtceu.api.multiblock.pattern.PatternState;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.registry.registrate.entry.MachineEntry;
import com.gregtechceu.gtceu.common.data.GTBlocks;
import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.data.WFBlocks;
import com.norwood.wfcore.common.data.WFMaterials;

import static com.gregtechceu.gtceu.api.multiblock.Predicates.abilities;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.air;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.any;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.blocks;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.controller;
import static com.gregtechceu.gtceu.api.multiblock.Predicates.frames;
import static com.norwood.wfcore.WFCore.WF_MACHINES;

/** Rocket assembly hall: bays along a track that runs through both ends. */
public final class RocketHall {

    static final int SOYUZ_BAYS = 6, MOST_BAYS = 8, BAY = 10;
    static final int WIDTH = 19, HEIGHT = 16, PLINTH_TOP = 3;

    public static MachineEntry<MultiblockMachineDefinition> HALL;
    static BlockEntry<HallFootingBlock> FOOTING;

    /** Chars of {@link #slices}. */
    static final char OPEN = ' ', CRANE_PATH = '#', FLOOR = 'F', APRON = 'H', COLUMN = 'C', BEAM = 'B', PLINTH = 'P', WALL = 'W', ROOF = 'R', DECK = 'D', CONTROLLER = 'S';

    private RocketHall() {}

    public static void init() {
        NeoForge.EVENT_BUS.addListener(RocketHallCommands::register);
        FOOTING = WF_MACHINES.block("rocket_hall_footing", HallFootingBlock::new)
                .initialProperties(() -> Blocks.IRON_BLOCK)
                .properties(p -> BlockBehaviour.Properties.of().noOcclusion().dynamicShape().replaceable().noLootTable()
                        .isSuffocating((s, l, at) -> false).isViewBlocking((s, l, at) -> false))
                .register();
        HALL = WF_MACHINES.multiblock("rocket_hall", RocketHallMachine::new)
                .langValue("Rocket Assembly Hall")
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .hasBER(false)
                .appearanceBlock(() -> WFBlocks.REINFORCED_STAINLESS_CASING.get())
                .tooltips(Component.translatable("wfcore.machine.rocket_hall.tooltip"))
                .pattern(definition -> pattern(definition, air(), any()))
                .workableCasingModel(WFCore.id("block/casings/reinforced_stainless_casing"),
                        WFCore.id("block/multiblock/rocket_hall"))
                .register();
    }

    static IBlockPattern pattern(MultiblockMachineDefinition definition, MultiPredicate cranePath, MultiPredicate open) {
        var builder = MultiblockPatternBuilder.start(RelativeDirection.BACK, RelativeDirection.UP, RelativeDirection.RIGHT);
        String[][] slices = slices(MOST_BAYS);
        int always = 1 + SOYUZ_BAYS * BAY;
        for (int z = 0; z < always + BAY; z++) {
            // 0, 0: absent from previews and auto-build; Bays counts them
            int repeats = z < always ? 1 : 0;
            builder.sliceRepeatable(repeats, repeats, slices[z]);
        }
        return builder.sliceStrategy(new Bays(always))
                .where(CONTROLLER, controller(blocks(definition.getBlock())))
                .where(APRON, blocks(WFBlocks.CONCRETE_BASE.get())
                        .or(abilities(PartAbility.INPUT_ENERGY).setMaxGlobalLimited(2))
                        .or(abilities(PartAbility.IMPORT_ITEMS).setMaxGlobalLimited(4))
                        .or(abilities(PartAbility.IMPORT_FLUIDS).setMaxGlobalLimited(4)))
                .where(FLOOR, blocks(WFBlocks.CONCRETE_BASE.get()))
                .where(COLUMN, blocks(WFBlocks.REINFORCED_STAINLESS_CASING.get()))
                .where(BEAM, blocks(WFBlocks.GALVANIZED_STEEL_CASING.get()))
                .where(PLINTH, blocks(WFBlocks.GALVANIZED_STEEL_CASING.get()))
                .where(WALL, blocks(WFBlocks.ALUMINIUM_SHEET_CASING.get()))
                .where(ROOF, frames(WFMaterials.GalvanizedSteel))
                .where(DECK, blocks(GTBlocks.CASING_GRATE.get()))
                .where(CRANE_PATH, cranePath)
                .where(OPEN, open)
                .build();
    }

    /** {@code [slice][row from the floor]}, controller in slice 0. */
    static String[][] slices(int bays) {
        String[][] slices = new String[1 + bays * BAY][];
        for (int z = 0; z < slices.length; z++) {
            boolean frame = z % BAY == 0;
            char[][] rows = new char[HEIGHT][WIDTH];
            for (int y = 0; y < HEIGHT; y++) {
                Arrays.fill(rows[y], OPEN);
            }
            Arrays.fill(rows[0], z == 0 ? APRON : FLOOR);
            for (int y = 10; y < HEIGHT - 1; y++) {
                Arrays.fill(rows[y], 2, WIDTH - 2, CRANE_PATH);
            }
            for (int y = 1; y < HEIGHT - 1; y++) {
                rows[y][WIDTH - 1] = frame ? COLUMN : y <= PLINTH_TOP ? PLINTH : WALL;
                if (frame) {
                    rows[y][0] = COLUMN;
                }
            }
            if (frame) {
                Arrays.fill(rows[HEIGHT - 1], ROOF);
            }
            rows[HEIGHT - 1][0] = rows[HEIGHT - 1][WIDTH - 1] = BEAM;
            rows[4][WIDTH - 3] = rows[4][WIDTH - 2] = DECK;
            rows[12][1] = rows[12][WIDTH - 2] = BEAM;
            if (z == 0) {
                rows[1][WIDTH - 1] = CONTROLLER;
            }
            slices[z] = Arrays.stream(rows).map(String::new).toArray(String[]::new);
        }
        return slices;
    }

    static final class Bays extends BasicSliceStrategy {

        private final int always;

        Bays(int always) {
            this.always = always;
            multiSlice(0, MOST_BAYS - SOYUZ_BAYS, always, always + BAY);
        }

        @Override
        protected int checkRepeatSlice(PatternState state, int index, int offset, boolean flip) {
            if (index < always) {
                return super.checkRepeatSlice(state, index, offset, flip);
            }
            state.getContext().pushSlice();
            if (!checkSlice(state, index, offset, flip)) {
                return -1;
            }
            state.getContext().clearErrors();
            return 1;
        }
    }
}
