package com.norwood.wfcore.integration.combinedassault.drone.automation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.block.property.GTBlockStateProperties;
import com.gregtechceu.gtceu.api.blockentity.PipeBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.common.blockentity.CableBlockEntity;
import com.gregtechceu.gtceu.common.blockentity.LaserPipeBlockEntity;
import com.wf.wflib.build.api.Blueprint;
import com.wf.wflib.build.api.BlockSettings;
import com.wf.wflib.build.api.BlueprintFormat.BlueprintException;

/**
 * Covers, settings and connections of a blueprint whose blocks stand: power last, and only past {@link PowerCheck}.
 * Safe to run again from the start: what is fitted is not paid for twice.
 */
public final class AutomationFitting {

    private static final int PER_TICK = 32;

    private final Map<BlockPos, PowerCheck.Planned> plan;
    private final List<BlockPos> order;
    private int set;
    private int wired;
    private boolean checked;
    /** Why it stands still. */
    @Nullable
    private String waiting;

    private AutomationFitting(Map<BlockPos, PowerCheck.Planned> plan) {
        this.plan = plan;
        this.order = new ArrayList<>(plan.keySet());
    }

    public static void register() {
        BlockSettings.register((level, at, block) -> MachineSettings.read(block));
        BlockSettings.correct(AutomationFitting::upright);
    }

    /** Front and top on one axis: GregTech's tank and chest renderers throw. */
    private static BlockState upright(BlockState state) {
        if (!(state.getBlock() instanceof MetaMachineBlock block) || !state.hasProperty(GTBlockStateProperties.UPWARDS_FACING)) {
            return state;
        }
        Direction.Axis front = state.getValue(block.getRotationState().property).getAxis();
        return state.getValue(GTBlockStateProperties.UPWARDS_FACING).getAxis() != front ? state :
                state.setValue(GTBlockStateProperties.UPWARDS_FACING, front == Direction.Axis.Y ? Direction.NORTH : Direction.UP);
    }

    /** {@code blueprint}: turned by {@code turn} already. */
    public static AutomationFitting of(Blueprint blueprint, Rotation turn, BlockPos corner) throws BlueprintException {
        Map<String, MachineSettings> known = new HashMap<>();
        Map<BlockPos, PowerCheck.Planned> plan = new LinkedHashMap<>();
        int width = blueprint.size().getX(), depth = blueprint.size().getZ();
        for (int cell : blueprint.settings().keySet().intStream().sorted().toArray()) {
            String text = blueprint.settings().get(cell);
            MachineSettings settings = known.get(text);
            if (settings == null) {
                settings = MachineSettings.parse(text).turned(turn);
                known.put(text, settings);
            }
            plan.put(corner.offset(cell % width, cell / width / depth, cell / width % depth),
                    new PowerCheck.Planned(blueprint.palette().get(blueprint.cells()[cell]), settings));
        }
        return new AutomationFitting(plan);
    }

    /** Null: nothing would explode or burn. */
    @Nullable
    public String danger(ServerLevel level) {
        return new PowerCheck(level, plan, false).danger;
    }

    @Nullable
    public String warning(ServerLevel level) {
        return new PowerCheck(level, plan, false).warning;
    }

    @Nullable
    public String waiting() {
        return waiting;
    }

    public int done() {
        return Math.min(set, order.size());
    }

    public int size() {
        return order.size();
    }

    /** True: finished. {@code take}: pay for a cover, or say no. */
    public boolean step(ServerLevel level, @Nullable UUID owner, Predicate<List<Item>> take) {
        waiting = null;
        for (int i = 0; i < PER_TICK && set < order.size(); i++, set++) {
            BlockPos at = order.get(set);
            if (!level.isLoaded(at)) {
                waiting = "site is not loaded";
                return false;
            }
            BlockEntity block = standing(level, at);
            if (block == null) {
                continue;
            }
            if (block instanceof MetaMachine machine && machine.getOwnerUUID() == null && owner != null) {
                machine.setOwnerUUID(owner);
            }
            MachineSettings settings = plan.get(at).settings();
            List<Item> missing = new ArrayList<>();
            if (!settings.apply(block, cost -> take.test(cost) || !missing.addAll(cost))) {
                waiting = "needs " + String.join(", ", missing.stream().map(item -> item.getDescription().getString()).toList());
                return false;
            }
            if (block instanceof PipeBlockEntity<?, ?> pipe && !power(pipe)) {
                settings.connect(pipe);
            }
        }
        if (set < order.size()) {
            return false;
        }
        if (!checked) {
            waiting = new PowerCheck(level, plan, true).danger;
            if (waiting != null) {
                return false;
            }
            checked = true;
        }
        for (int i = 0; i < PER_TICK && wired < order.size(); wired++) {
            BlockPos at = order.get(wired);
            if (level.isLoaded(at) && standing(level, at) instanceof PipeBlockEntity<?, ?> pipe && power(pipe)) {
                plan.get(at).settings().connect(pipe);
                i++;
            }
        }
        return wired == order.size();
    }

    private static boolean power(PipeBlockEntity<?, ?> pipe) {
        return pipe instanceof CableBlockEntity || pipe instanceof LaserPipeBlockEntity;
    }

    /** Null: the drones could not put it there. */
    @Nullable
    private BlockEntity standing(ServerLevel level, BlockPos at) {
        return level.getBlockState(at).is(plan.get(at).state().getBlock()) ? level.getBlockEntity(at) : null;
    }
}
