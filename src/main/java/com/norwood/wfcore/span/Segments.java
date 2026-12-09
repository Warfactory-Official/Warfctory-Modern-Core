package com.norwood.wfcore.span;

import net.minecraft.world.phys.Vec3;

public final class Segments {

    private Segments() {}

    /** Closest points of segments pq, rs: {@code {s on pq, t on rs, distance}}. */
    public static double[] closest(Vec3 p, Vec3 q, Vec3 r, Vec3 s) {
        Vec3 d1 = q.subtract(p), d2 = s.subtract(r), w = p.subtract(r);
        double a = d1.dot(d1), e = d2.dot(d2), f = d2.dot(w);
        double sc, tc;
        if (a <= 1e-9 && e <= 1e-9) {
            sc = 0;
            tc = 0;
        } else if (a <= 1e-9) {
            sc = 0;
            tc = clamp(f / e);
        } else {
            double c = d1.dot(w);
            if (e <= 1e-9) {
                tc = 0;
                sc = clamp(-c / a);
            } else {
                double b = d1.dot(d2), denom = a * e - b * b;
                sc = denom > 1e-9 ? clamp((b * f - c * e) / denom) : 0;
                tc = (b * sc + f) / e;
                if (tc < 0) {
                    tc = 0;
                    sc = clamp(-c / a);
                } else if (tc > 1) {
                    tc = 1;
                    sc = clamp((b - c) / a);
                }
            }
        }
        return new double[] { sc, tc, p.add(d1.scale(sc)).distanceTo(r.add(d2.scale(tc))) };
    }

    private static double clamp(double v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }
}
