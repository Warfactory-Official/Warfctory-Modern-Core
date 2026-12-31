package com.norwood.wfcore.reactor;

import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.multiblock.error.PatternError;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import com.norwood.wfcore.WFCore;

/** Places a reactor for game tests, front to the north. */
public final class ReactorTestRig {

    public static final String ARENA = "powerline_arena_wide";

    private ReactorTestRig() {}

    /**
     * @param base    lowest corner, relative to the test
     * @param palette block per character; characters absent from it stay air
     * @param hatches placed on the first cells of their character instead of the palette block, facing north
     */
    public static <T extends MultiblockControllerMachine> T build(GameTestHelper helper, BlockPos base, Class<T> type, String[][] slices,
                                                      Map<Character, BlockState> palette,
                                                      Map<Character, List<BlockState>> hatches) {
        Map<Character, Iterator<BlockState>> left = new HashMap<>();
        hatches.forEach((c, states) -> left.put(c, states.iterator()));
        BlockPos controller = null;
        Direction right = Direction.NORTH.getClockWise();
        for (int back = 0; back < slices.length; back++) {
            for (int up = 0; up < slices[back].length; up++) {
                for (int side = 0; side < slices[back][up].length(); side++) {
                    char c = slices[back][up].charAt(side);
                    var special = left.get(c);
                    BlockState state = special != null && special.hasNext() ? special.next() : palette.get(c);
                    if (state == null) continue;
                    BlockPos pos = helper.absolutePos(base).relative(right, side).above(up).relative(Direction.SOUTH, back);
                    if (c == 'S') controller = pos;
                    helper.getLevel().setBlockAndUpdate(pos, north(state));
                }
            }
        }
        T machine = type.cast(helper.getLevel().getBlockEntity(controller));
        machine.checkAndFormStructure();
        return machine;
    }

    /** What keeps {@code machine} from forming. */
    public static String faults(MultiblockControllerMachine machine) {
        return machine.checkDefaultStructurePattern().getErrors().stream()
                .map(error -> PatternError.CODEC.encodeStart(NbtOps.INSTANCE, error).getOrThrow().toString())
                .collect(Collectors.joining("; "));
    }

    private static BlockState north(BlockState state) {
        if (state.hasProperty(BlockStateProperties.FACING)) return state.setValue(BlockStateProperties.FACING, Direction.NORTH);
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        }
        return state;
    }

    /** Names of the mod's sounds played within 16 blocks of {@code at} while {@code run} runs. */
    public static List<String> hear(GameTestHelper helper, BlockPos at, Runnable run) {
        List<String> heard = new ArrayList<>();
        Consumer<PlayLevelSoundEvent.AtPosition> ear = event -> {
            if (event.getLevel() != helper.getLevel() || !event.getPosition().closerThan(at.getCenter(), 16)) return;
            ResourceLocation name = event.getSound().value().getLocation();
            if (name.getNamespace().equals(WFCore.MOD_ID)) heard.add(name.getPath());
        };
        NeoForge.EVENT_BUS.addListener(PlayLevelSoundEvent.AtPosition.class, ear);
        run.run();
        NeoForge.EVENT_BUS.unregister(ear);
        return heard;
    }
}
