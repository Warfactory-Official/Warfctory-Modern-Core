package com.norwood.wfcore.radar;

import net.neoforged.neoforge.event.VanillaGameEvent;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.minecraft.core.registries.BuiltInRegistries;

import com.norwood.wfcore.WFCore;
import com.norwood.wfcore.common.machine.CalibratorMachine;
import com.norwood.wfcore.radar.data.RadarRegistryData;

/**
 * Keeps the per-level {@link RadarRegistryData} machine map in sync with the world: whitelisted
 * blocks register their position + richness on placement and deregister on break.
 *
 * <p>
 * The 1.12.2 version mixed into vanilla {@code World#addTileEntity}/{@code removeTileEntity};
 * modern uses block and game events; {@link RadarRegistryData} is
 * persisted {@link net.minecraft.world.level.saveddata.SavedData} (positions survive chunk unloads).
 *
 * <p>
 * The registry update is wrapped so a failure here (radar is a non-critical feature) degrades to a logged
 * warning instead of propagating out of a block place/break and crashing the server tick loop.
 */
public class RadarRegistryHandler {

    private static boolean loggedFailure;

    @SubscribeEvent
    public void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        update(event.getLevel(), event.getPos(), event.getPlacedBlock(), true);
        if (event.getEntity() instanceof ServerPlayer && !(event.getEntity() instanceof FakePlayer) &&
                event.getLevel().getBlockEntity(event.getPos()) instanceof CalibratorMachine calibrator) {
            calibrator.placedByHand();
        }
    }

    @SubscribeEvent
    public void onBlockBreak(BlockEvent.BreakEvent event) {
        update(event.getLevel(), event.getPos(), event.getState(), false);
    }

    /** Construction drones fire no block place or break event. */
    @SubscribeEvent
    public void onGameEvent(VanillaGameEvent event) {
        boolean placed = event.getVanillaEvent().is(GameEvent.BLOCK_PLACE.key());
        if ((placed || event.getVanillaEvent().is(GameEvent.BLOCK_DESTROY.key())) && event.getContext().affectedState() != null) {
            update(event.getLevel(), BlockPos.containing(event.getEventPosition()), event.getContext().affectedState(), placed);
        }
    }

    private static void update(LevelAccessor world, BlockPos pos, BlockState state, boolean placed) {
        if (!(world instanceof ServerLevel level)) {
            return;
        }
        try {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
            if (!RadarConfig.isWhitelisted(id)) {
                return;
            }
            if (placed) {
                RadarRegistryData.get(level).addMachine(pos, RadarConfig.getValue(id));
            } else {
                RadarRegistryData.get(level).removeMachine(pos);
            }
        } catch (Exception | LinkageError t) {
            logRadarFailure(t);
        }
    }

    /** Log the first radar-registry failure (with the cause) and suppress the rest so it can't spam or crash. */
    private static void logRadarFailure(Throwable t) {
        if (!loggedFailure) {
            loggedFailure = true;
            WFCore.LOGGER.warn("[radar] block-registry update failed; radar tracking skipped for this block "
                    + "(further such errors suppressed this session)", t);
        }
    }
}
