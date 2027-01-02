package com.norwood.wfcore.client.render.assembly;

import net.minecraft.util.Mth;

import com.norwood.wfcore.common.machine.MissileBuildingStructure;
import com.norwood.wfcore.common.machine.MissileFactoryMachine;
import org.joml.Vector3f;

/**
 * The magnet crane taking a missile off its stands onto a transporter. Hall coordinates.
 *
 * @param magnet its face, and with it the bridge
 * @param load   how far the missile is from its stands
 */
record MissileHoist(Vector3f magnet, Vector3f load) {

    /** Where the bridge waits: past every missile's nose. */
    static final float PARK = MissileBuildingStructure.LENGTH - 2.5F;
    /** Magnet at its highest. */
    static final float HIGH = MissilePlan.RAILS - AssemblyRig.HOOK_TOP;
    /** Over the stands and a transporter's cradles. */
    private static final float OVER = 0.35F;
    /** Ticks by which it is over the missile, on it, up, across, along: in that order past the other crane's arms; then it goes down until it is set. */
    private static final int COME = 35, HOLD = 55, UP = 85, ACROSS = 125, ALONG = 165;
    private static final int LET_GO = MissileFactoryMachine.SET_DOWN + 8, AWAY = LET_GO + 20;

    static MissileHoist parked() {
        return new MissileHoist(home(), new Vector3f());
    }

    private static Vector3f home() {
        return new Vector3f(MissilePlan.MID, HIGH, PARK);
    }

    /**
     * @param tick of {@link MissileFactoryMachine#HAND_OFF}
     * @param top  of the missile on its stands, over its middle
     * @param to   where its middle goes
     */
    static MissileHoist at(float tick, Vector3f top, Vector3f to) {
        Vector3f way = new Vector3f(to.x - top.x, to.y - MissileBuild.HEIGHT, to.z - MissileBuildingStructure.LENGTH / 2F);
        float up = Math.min(Math.max(0, way.y) + OVER, HIGH - top.y);
        Vector3f load = new Vector3f(way.x * part(tick, UP, ACROSS), up * part(tick, HOLD, UP) + (way.y - up) * part(tick, ALONG, MissileFactoryMachine.SET_DOWN),
                way.z * part(tick, ACROSS, ALONG));
        Vector3f magnet = new Vector3f(top).add(load), home = home();
        if (tick < HOLD) {
            float come = part(tick, 0, COME);
            magnet.set(Mth.lerp(come, home.x, top.x), Mth.lerp(part(tick, COME - 5, HOLD), HIGH, top.y), Mth.lerp(come, home.z, top.z));
        } else if (tick > LET_GO) {
            float go = part(tick, AWAY, MissileFactoryMachine.HAND_OFF);
            magnet.set(Mth.lerp(go, magnet.x, home.x), Mth.lerp(part(tick, LET_GO, AWAY), magnet.y, HIGH), Mth.lerp(go, magnet.z, home.z));
        }
        return new MissileHoist(magnet, load);
    }

    private static float part(float tick, float from, float to) {
        float s = Mth.clamp((tick - from) / (to - from), 0, 1);
        return s * s * (3 - 2 * s);
    }
}
