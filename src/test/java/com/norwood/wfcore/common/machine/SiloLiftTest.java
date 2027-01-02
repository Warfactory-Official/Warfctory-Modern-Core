package com.norwood.wfcore.common.machine;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.util.Mth;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

class SiloLiftTest {

    /** Length, skin under the magnets, half width of the body: the smallest, a common, the longest and the thickest missile carried. */
    private static final float[][] MISSILES = {{5, 0.45F, 0.53F}, {7, 0.5F, 0.58F}, {11.75F, 0.6F, 0.6F}, {13.5F, 0.99F, 0.99F}, {16.91F, 0.7F, 0.98F}};

    private record Case(SiloLift.Job job, float half) {}

    private static List<Case> cases() {
        List<Case> out = new ArrayList<>();
        for (float[] missile : MISSILES) {
            for (int home = 0; home < 4; home++) {
                for (int bearing = 0; bearing < 360; bearing += 30) {
                    for (int heading = 0; heading < 360; heading += 45) {
                        for (float away : new float[]{6, 8.5F, SiloLift.REACH}) {
                            float a = bearing * Mth.DEG_TO_RAD;
                            out.add(new Case(new SiloLift.Job(new Vector3f(away * (float) Math.sin(a), 1.8F, away * (float) Math.cos(a)),
                                    heading * Mth.DEG_TO_RAD, missile[0], missile[1], home * Mth.HALF_PI), missile[2]));
                        }
                    }
                }
            }
        }
        return out;
    }

    private static void near(Vector3f want, Vector3f is, float by, String what) {
        assertTrue(want.distance(is) < by, () -> what + ": " + is + " instead of " + want);
    }

    @Test
    void takesItWhereItLiesAndStandsItOnThePad() {
        for (Case c : cases()) {
            SiloLift.Job job = c.job;
            Matrix4f taken = SiloLift.at(SiloLift.TAKE, job).missile(job.depth()), set = SiloLift.at(SiloLift.SET, job).missile(job.depth()),
                    stands = SiloLift.standing(job.length(), job.home(), 0);
            near(job.from(), taken.transformPosition(new Vector3f()), 0.01F, "taken, " + job);
            near(new Vector3f((float) Math.sin(job.heading()), 0, (float) Math.cos(job.heading())), taken.transformDirection(new Vector3f(0, 0, 1)), 0.01F,
                    "nose, " + job);
            for (Vector3f p : List.of(new Vector3f(), new Vector3f(0, 0, job.length() / 2), new Vector3f(1, 0, 0))) {
                near(stands.transformPosition(new Vector3f(p)), set.transformPosition(new Vector3f(p)), 0.02F, "set, " + job);
            }
        }
    }

    @Test
    void movesWithoutJumps() {
        for (Case c : cases()) {
            SiloLift.Job job = c.job;
            SiloLift.Crane before = SiloLift.at(0, job);
            SiloLift.Crane rest = SiloLift.parked(job.home());
            for (SiloLift.Crane end : List.of(before, SiloLift.at(SiloLift.END, job))) {
                near(rest.grapple().transformPosition(new Vector3f()), end.grapple().transformPosition(new Vector3f()), 0.02F, "at rest, " + job);
                near(rest.boom().transformDirection(new Vector3f(0, 0, 1)), end.boom().transformDirection(new Vector3f(0, 0, 1)), 0.02F, "boom at rest, " + job);
                assertEquals(rest.girder(), end.girder(), 0.01F);
            }
            for (int tick = 1; tick <= SiloLift.END; tick++) {
                SiloLift.Crane now = SiloLift.at(tick, job);
                for (Vector3f p : List.of(new Vector3f(), new Vector3f(0, 0, 1))) {
                    Vector3f was = before.grapple().transformPosition(new Vector3f(p)), is = now.grapple().transformPosition(new Vector3f(p));
                    int at = tick;
                    assertTrue(was.distance(is) < 1.1F, () -> "jumps by " + was.distance(is) + " at " + at + ", " + job);
                }
                before = now;
            }
        }
    }

    /** The trolley stays on the boom, the grapple under it, the girders within the legs' stroke. */
    @Test
    void staysOnItsRails() {
        for (Case c : cases()) {
            for (int tick = 0; tick <= SiloLift.END; tick++) {
                SiloLift.Crane crane = SiloLift.at(tick, c.job);
                String when = " at " + tick + ", " + c.job;
                assertTrue(crane.trolley() > 0 && crane.trolley() < 11.7F, () -> "trolley " + crane.trolley() + when);
                assertTrue(crane.hinge() <= crane.girder() - SiloLift.HANG + 0.01F, () -> "grapple in the girders" + when);
                assertTrue(crane.girder() - SiloLift.RIM >= SiloLift.LOW - 0.01F && crane.girder() - SiloLift.RIM < 10.8F, () -> "legs " + crane.girder() + when);
            }
        }
    }

    /** From pad to transporter it meets neither the silo nor the crane. */
    @Test
    void missileTouchesNothing() {
        int tried = 0;
        for (Case c : cases()) {
            SiloLift.Job job = c.job;
            // SiloBerths finds these blocked: part of the silo is over the missile.
            boolean under = false;
            for (float y = job.from().y; y < SiloLift.RIM + 1; y += 0.5F) {
                under |= touches(new Matrix4f().translation(job.from().x, y, job.from().z).rotateY(job.heading()), c, null);
            }
            if (under) {
                continue;
            }
            tried++;
            for (int tick = SiloLift.TAKE; tick <= SiloLift.SET; tick++) {
                SiloLift.Crane crane = SiloLift.at(tick, job);
                int at = tick;
assertTrue(!touches(crane.missile(job.depth()), c, crane), () -> "touches at " + at + ", " + job);
            }
        }
        assertTrue(tried > cases().size() / 3, "hardly any case left");
    }

    private static boolean touches(Matrix4f missile, Case c, SiloLift.Crane crane) {
        float length = c.job.length();
        Matrix4f boom = crane == null ? null : crane.boom().invert();
        for (float along = -length / 2; along <= length / 2; along += 0.5F) {
            for (int k = 0; k < 8; k++) {
                float a = k * Mth.PI / 4;
                Vector3f p = missile.transformPosition(new Vector3f(c.half * 0.7F * (float) Math.cos(a), c.half * 0.7F * (float) Math.sin(a), along));
                if (solid(p)) {
                    return true;
                }
                if (boom != null) {
                    Vector3f q = boom.transformPosition(p);
                    float x = Math.abs(q.x);
                    boolean leg = x > 1.9F && x < 2.5F && Math.abs(Math.abs(q.z) - 2.2F) < 0.3F && q.y > SiloLift.RIM && q.y < crane.girder();
                    boolean top = q.y > crane.girder() && q.y < crane.girder() + 0.6F && (x > 2 && x < 2.4F || q.z > 12 || q.z < -2.95F);
                    if (leg || top && q.z > -4 && q.z < 12.4F) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** The structure is the same from all four sides, but for the controller. */
    private static boolean solid(Vector3f p) {
        int x = Mth.floor(p.x + 4.5F), y = Mth.floor(p.y), z = Mth.floor(p.z + 4.5F);
        return y >= 0 && y < SiloLift.RIM && x >= 0 && x < 9 && z >= 0 && z < 9 && MissileLauncherStructure.AISLES[x][y].charAt(z) != ' ';
    }
}
