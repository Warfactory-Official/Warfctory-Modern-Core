package com.norwood.wfcore.integration.combinedassault.rocket.hall;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

import org.joml.Quaternionf;

/** Hall coordinates (column, row, slice; row 1 = floor top) of a formed hall in the world. Car and rocket face along. */
record HallFrame(BlockPos controller, Direction along) {

    static HallFrame of(RocketHallMachine hall) {
        return new HallFrame(hall.getBlockPos(), hall.along());
    }

    Vec3 world(Vec3 at) {
        Direction side = along.getClockWise();
        double across = RocketHall.WIDTH - 0.5 - at.x, ahead = at.z - 0.5;
        return new Vec3(controller.getX() + 0.5 + along.getStepX() * ahead + side.getStepX() * across, controller.getY() - 1 + at.y,
                controller.getZ() + 0.5 + along.getStepZ() * ahead + side.getStepZ() * across);
    }

    Vec3 hall(Vec3 world) {
        Direction side = along.getClockWise();
        double x = world.x - controller.getX() - 0.5, z = world.z - controller.getZ() - 0.5;
        return new Vec3(RocketHall.WIDTH - 0.5 - (x * side.getStepX() + z * side.getStepZ()), world.y - controller.getY() + 1,
                x * along.getStepX() + z * along.getStepZ() + 0.5);
    }

    Quaternionf world(Quaternionf turn) {
        return new Quaternionf().rotationY((float) Math.toRadians(-along.toYRot())).mul(turn);
    }
}
