package com.norwood.wfcore.reactor;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.wf.wflib.hazard.api.ContaminationUtil;
import com.wf.wflib.hazard.api.ContaminationUtil.ContaminationType;
import com.wf.wflib.hazard.api.ContaminationUtil.HazardType;

import java.util.List;

/** What an open core does to whoever is above it. */
public final class OpenCore {

    /** Ticks between two calls of {@link #radiate}. */
    public static final int PERIOD = 20;
    private static final double REACH = 12;

    /** @param rad RAD/s within a block of {@code mouth} */
    public record Opening(Vec3 mouth, double rad) {}

    private OpenCore() {}

    public static void radiate(ServerLevel level, List<Opening> openings) {
        if (openings.isEmpty()) return;
        AABB above = null;
        for (Opening each : openings) {
            Vec3 at = each.mouth;
            AABB one = new AABB(at.x - REACH, at.y, at.z - REACH, at.x + REACH, at.y + REACH, at.z + REACH);
            above = above == null ? one : above.minmax(one);
        }
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, above)) {
            double dose = 0;
            for (Opening each : openings) {
                double far = entity.distanceToSqr(each.mouth);
                if (far < REACH * REACH && entity.getY() > each.mouth.y - 0.1) dose += each.rad / Math.max(1, far);
            }
            if (dose > 0) ContaminationUtil.contaminate(entity, HazardType.RADIATION, ContaminationType.CREATIVE, dose * PERIOD / 20);
        }
    }
}
