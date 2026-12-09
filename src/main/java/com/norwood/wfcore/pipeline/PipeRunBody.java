package com.norwood.wfcore.pipeline;

import com.gregtechceu.gtceu.utils.EntityDamageUtil;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import com.norwood.wfcore.WFCore;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Runs as solid bodies: entity collision (cubes of side = thickness every half thickness along the axis, fixed grid:
 * query-relative cubes slide with the entity => it starts inside them => vanilla ignores them)
 * + GT {@code FluidPipeBlock#entityInside} temperature damage on contact.
 * Gap: raycasts (projectiles, block picking) pass through.
 */
@EventBusSubscriber(modid = WFCore.MOD_ID)
public final class PipeRunBody {

    /** Contact reach for burn: collision keeps entities just outside the body. */
    private static final double SKIN = 0.05;
    private static final int MAX_CUBES = 256;
    private static final int BURN_PERIOD = 10;

    private PipeRunBody() {}

    /** Shapes of runs crossing {@code box}. */
    public static List<VoxelShape> shapes(Level level, AABB box) {
        PipeSpanIndex index = PipeSpanIndex.of(level);
        if (index.isEmpty()) return List.of();
        List<VoxelShape> out = new ArrayList<>();
        for (PipeSpanIndex.Entry e : index.near(box)) {
            float r = e.radius();
            Vec3 a = e.from(), d = e.to().subtract(a);
            double[] t = clip(a, d, box.inflate(r));
            if (t == null) continue;
            double step = r / d.length();
            int k0 = (int) Math.floor(t[0] / step), k1 = Math.min(k0 + MAX_CUBES, (int) Math.ceil(t[1] / step));
            for (int k = k0; k <= k1; k++) {
                Vec3 p = a.add(d.scale(Math.min(k * step, 1)));
                out.add(Shapes.create(p.x - r, p.y - r, p.z - r, p.x + r, p.y + r, p.z + r));
            }
        }
        return out;
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity living) || living.level().isClientSide
                || living.tickCount % BURN_PERIOD != 0) return;
        PipeSpanIndex index = PipeSpanIndex.of(living.level());
        if (index.isEmpty()) return;
        AABB box = living.getBoundingBox().inflate(SKIN);
        for (PipeSpanIndex.Entry e : index.near(box)) {
            float r = e.radius();
            Vec3 a = e.from(), d = e.to().subtract(a);
            double[] t = clip(a, d, box.inflate(r));
            if (t == null) continue;
            PipeNode[] segs = e.segments();
            int k = Math.min(segs.length - 1, (int) ((t[0] + t[1]) / 2 * segs.length));
            burn(living, segs[k].tanks);
        }
    }

    /** = GT {@code FluidPipeBlock#entityInside}: hottest + coldest tank, multi-channel or not. */
    private static void burn(LivingEntity entity, FluidStack[] tanks) {
        int max = Integer.MIN_VALUE, min = Integer.MAX_VALUE;
        for (FluidStack stack : tanks) {
            if (stack.isEmpty()) continue;
            int temperature = stack.getFluid().getFluidType().getTemperature(stack);
            max = Math.max(max, temperature);
            min = Math.min(min, temperature);
        }
        if (max == Integer.MIN_VALUE) return;
        EntityDamageUtil.applyTemperatureDamage(entity, max, 1.0F, 20);
        if (tanks.length > 1) EntityDamageUtil.applyTemperatureDamage(entity, min, 1.0F, 20);
    }

    /** Parameter range of {@code a + t*d}, t in [0,1], inside {@code box}; slab method. */
    @Nullable
    static double[] clip(Vec3 a, Vec3 d, AABB box) {
        double t0 = 0, t1 = 1;
        double[] o = { a.x, a.y, a.z }, v = { d.x, d.y, d.z };
        double[] lo = { box.minX, box.minY, box.minZ }, hi = { box.maxX, box.maxY, box.maxZ };
        for (int i = 0; i < 3; i++) {
            if (Math.abs(v[i]) < 1e-12) {
                if (o[i] < lo[i] || o[i] > hi[i]) return null;
                continue;
            }
            double p = (lo[i] - o[i]) / v[i], q = (hi[i] - o[i]) / v[i];
            t0 = Math.max(t0, Math.min(p, q));
            t1 = Math.min(t1, Math.max(p, q));
            if (t0 > t1) return null;
        }
        return new double[] { t0, t1 };
    }
}
