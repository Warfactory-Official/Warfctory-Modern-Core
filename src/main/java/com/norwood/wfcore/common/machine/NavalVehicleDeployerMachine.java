package com.norwood.wfcore.common.machine;

import com.gregtechceu.gtceu.api.blockentity.BlockEntityCreationInfo;
import com.gregtechceu.gtceu.api.multiblock.util.RelativeDirection;
import com.gregtechceu.gtceu.api.recipe.GTRecipe;
import com.gregtechceu.gtceu.api.recipe.RecipeHelper;


import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.norwood.wfcore.common.item.PackagedVehicleItem;
import com.norwood.wfcore.integration.combinedassault.Shipyard;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Boat-dock deployer. Reuses {@link LightGroundVehicleFactoryMachine#deploy} but launches the vehicle
 * into the water instead of onto a light-concrete bed.
 *
 * <p>Geometry (from {@code boat_dock.litematic}): the controller sits in the landward wall and the harbour
 * slip — a 5-wide (right -2..2) open water channel — extends <em>behind</em> the controller in the
 * {@code -front} direction, opening to the sea at its far end. Boats that are not ships deploy in the
 * centre of the slip, ships outside its mouth ({@link #berth}), both facing out.
 */
public class NavalVehicleDeployerMachine extends LightGroundVehicleFactoryMachine {


    /** How far behind the controller (into the slip, {@code -front}) the boat spawns — the slip's centre. */
    private static final int SLIP_DEPTH = 6;
    /** Vertical band (relative to the controller) searched for the water surface in that column. */
    private static final int SLIP_SCAN_UP = 2;
    private static final int SLIP_SCAN_DOWN = -3;

    // Slip footprint relative to the controller, used for the "keep clear" overlay.
    private static final int SLIP_BACK_NEAR = 2;
    private static final int SLIP_BACK_FAR = 10;
    private static final int SLIP_HALF_WIDTH = 2;
    private static final int SLIP_DOWN = -1;
    private static final int SLIP_TOP = 2;

    private static final double WATER = 8 / 9.0;
    private static final int RECHECK = 20;

    private @Nullable Shipyard.Berth berth;
    private BlockPos berthed = BlockPos.ZERO;
    private boolean blocked;

    public NavalVehicleDeployerMachine(BlockEntityCreationInfo info) {
        super(info);
    }

    /** Ships lie outside the slip, stern to its mouth: any length fits. Null = not a ship. Same on both sides. */
    @Nullable
    public Shipyard.Berth berth(@Nullable ResourceLocation vehicle) {
        if (vehicle == null) {
            return null;
        }
        if (berth == null || !berth.ship().equals(vehicle) || berth.yaw() != getSpawnYaw() || !berthed.equals(getSpawnPos())) {
            berthed = getSpawnPos();
            Vec3 mouth = Vec3.atCenterOf(getBlockPos()).relative(getFrontFacing().getOpposite(), SLIP_BACK_FAR + 0.5);
            berth = Shipyard.berth(vehicle, mouth, getSpawnYaw(), berthed.getY() - 1 + WATER);
        }
        return berth;
    }

    /** Vehicle in the works, finished but held back included. Client: synced. */
    @Nullable
    public ResourceLocation making() {
        return getRecipeLogic().isIdle() ? null : product(getRecipeLogic().getLastUnrolledRecipe());
    }

    @Nullable
    private static ResourceLocation product(@Nullable GTRecipe recipe) {
        return recipe == null ? null : RecipeHelper.getOutputItems(recipe).stream().map(PackagedVehicleItem::getVehicleId)
                .filter(Objects::nonNull).findFirst().orElse(null);
    }

    @Override
    public BlockPos getSpawnPos(@Nullable ResourceLocation vehicleId) {
        Shipyard.Berth own = berth(vehicleId);
        return own == null ? super.getSpawnPos(vehicleId) : BlockPos.containing(own.origin());
    }

    @Override
    public boolean isDeployBlocked(@Nullable GTRecipe recipe) {
        Shipyard.Berth own = berth(product(recipe));
        if (own == null) {
            return super.isDeployBlocked(recipe);
        }
        if (!blocked || getOffsetTimer() % RECHECK == 0) {
            blocked = !Shipyard.clear(own, getLevel());
        }
        return blocked;
    }

    @Override
    protected boolean deploy(ServerLevel level, BlockPos pos, ItemStack vehicleItem) {
        Shipyard.Berth own = berth(PackagedVehicleItem.getVehicleId(vehicleItem));
        return own == null ? super.deploy(level, pos, vehicleItem) : Shipyard.clear(own, level) && Shipyard.launch(own, level);
    }

    /** Face the boat out of the harbour (toward the open sea at the far {@code -front} end of the slip). */
    @Override
    public float getSpawnYaw() {
        return getFrontFacing().getOpposite().toYRot();
    }

    @Override
    @Nullable
    protected BlockPos computeSpawnPos() {
        Level level = getLevel();
        if (level == null) {
            return null;
        }
        Direction back = getFrontFacing().getOpposite();
        // Centre column of the slip: behind the controller, on its centre line.
        BlockPos centre = getBlockPos().relative(back, SLIP_DEPTH);
        // Prefer sitting on the actual water surface if the slip has been flooded.
        for (int dy = SLIP_SCAN_UP; dy >= SLIP_SCAN_DOWN; dy--) {
            BlockPos p = centre.offset(0, dy, 0);
            if (level.getFluidState(p).is(FluidTags.WATER)
                    && !level.getFluidState(p.above()).is(FluidTags.WATER)) {
                return p.above();
            }
        }
        // No water located (slip not flooded yet) — still deploy in the slip centre.
        return centre;
    }

    /** The slip is only {@value #SLIP_TOP} blocks of open air above the waterline. */
    @Override
    protected int getClearanceHeight() {
        return SLIP_TOP;
    }

    /** The harbour slip volume behind the controller — drawn as the client "keep clear" overlay. */
    @Override
    public AABB getClearanceBox() {
        Shipyard.Berth own = berth(making());
        if (own != null) {
            return own.hull().expandTowards(0, SLIP_TOP, 0);
        }
        BlockPos near = slipCorner(SLIP_BACK_NEAR, -SLIP_HALF_WIDTH, SLIP_DOWN);
        BlockPos far = slipCorner(SLIP_BACK_FAR, SLIP_HALF_WIDTH, SLIP_TOP);
        return new AABB(
                Math.min(near.getX(), far.getX()), Math.min(near.getY(), far.getY()), Math.min(near.getZ(), far.getZ()),
                Math.max(near.getX(), far.getX()) + 1, Math.max(near.getY(), far.getY()) + 1, Math.max(near.getZ(), far.getZ()) + 1);
    }

    /** Controller-relative offset: {@code back} into the slip, {@code right} across it, {@code up} vertically. */
    private BlockPos slipCorner(int back, int right, int up) {
        Direction backDir = getFrontFacing().getOpposite();
        Direction rightDir = RelativeDirection.RIGHT.getRelativeFacing(getFrontFacing(), getUpwardsFacing(), isFlipped());
        return getBlockPos().relative(backDir, back).relative(rightDir, right).above(up);
    }
}
