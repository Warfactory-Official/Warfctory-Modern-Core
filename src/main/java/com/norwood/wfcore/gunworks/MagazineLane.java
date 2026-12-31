package com.norwood.wfcore.gunworks;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

/** Client: magazines on the packer's chain, belt boxes on its bench. They come out of the feeders and leave through the outlets only. */
public final class MagazineLane {

    /** Pitches from the head at which nothing of a magazine shows: inside the feeder, inside the outlet. */
    public static final int IN = 5, OUT = 12;
    /** Pitches a tick with no work left. */
    private static final float CLEARING = 0.2F;
    /** Of a can a tick; ticks without a box before a can comes back. */
    private static final float EMPTYING = 1 / 200F, SLIDING = 1 / 12F;
    private static final int RESTING = 20;
    private static final float LIFTING = 0.25F, FEEDING = 0.2F, SINKING = 0.04F;

    /** {@code at}: pitches past the head. */
    public static final class Mag {

        private ItemStack stack;
        private float before, at;

        private Mag(ItemStack stack, float at) {
            this.stack = stack;
            this.at = before = at;
        }

        public ItemStack stack() {
            return stack;
        }

        public float at(float partialTick) {
            return Mth.lerp(partialTick, before, at);
        }
    }

    /** 0..1, moves at a steady rate. */
    public static final class Gauge {

        private float before, now;

        private void to(float goal, float rate) {
            before = now;
            now = Mth.approach(now, goal, rate);
        }

        public float at(float partialTick) {
            float t = Mth.lerp(partialTick, before, now);
            return t * t * (3 - 2 * t);
        }
    }

    private final int swap;
    /** Furthest along first. */
    private final List<Mag> line = new ArrayList<>();
    @Nullable
    private Mag held;
    private float run, runBefore, start, way;
    private int step;
    private boolean ran;

    private ItemStack box = ItemStack.EMPTY, gone = ItemStack.EMPTY;
    private boolean filled;
    /** 0 in the feeder, 1 on the bench, 2 inside the machine. */
    private float can, canBefore, used;
    private int idle;
    private final Gauge boxIn = new Gauge(), boxOut = new Gauge();
    public final Gauge lift = new Gauge(), belt = new Gauge(), pile = new Gauge();

    /** @param swap ticks from one magazine to the next */
    public MagazineLane(int swap) {
        this.swap = swap;
        step = swap;
    }

    /**
     * @param finished {@code last} was filled since the tick before
     * @param waiting  magazines like {@code next} still to come
     */
    public void tick(ItemStack loading, boolean isBox, ItemStack last, boolean finished, ItemStack next, int waiting, boolean rounds, boolean works) {
        idle = isBox && !loading.isEmpty() || !box.isEmpty() ? 0 : idle + 1;
        cans(idle > (isBox ? RESTING : 0), rounds, works);
        boxes(isBox ? loading : ItemStack.EMPTY, last, finished);
        chain(isBox ? ItemStack.EMPTY : loading, last, finished, next, waiting);
        boolean seated = isBox ? boxIn.now >= 1 && !filled : held != null && step >= swap - 3;
        lift.to(seated && !isBox ? 0 : 1, ran ? LIFTING : 1);
        belt.to(rounds && (isBox && seated && !box.isEmpty() || can == 1 && used < 1 && idle > 0) ? 1 : 0, ran ? FEEDING : 1);
        pile.to(rounds ? 1 : 0, ran ? SINKING : 1);
        ran = true;
    }

    private void boxes(ItemStack loading, ItemStack last, boolean finished) {
        boxOut.to(1, 2F / swap);
        if (!box.isEmpty() && (finished || loading.isEmpty())) {
            box = finished ? last : box;
            filled = true;
        } else if (!loading.isEmpty() && !filled) {
            if (box.isEmpty()) {
                boxIn.before = boxIn.now = ran ? 0 : 1;
            }
            box = loading;
        }
        if (boxIn.now < 1) {
            boxIn.to(!box.isEmpty() && can == 0 ? 1 : boxIn.now, 1.25F / swap);
        } else if (filled && boxOut.now >= 1) {
            gone = box;
            boxOut.before = boxOut.now = 0;
            box = ItemStack.EMPTY;
            filled = false;
            boxIn.before = boxIn.now = 0;
        } else {
            boxIn.before = 1;
        }
    }

    /** Ammunition cans feed the hopper while no box wants the bench. */
    private void cans(boolean wanted, boolean rounds, boolean works) {
        canBefore = can;
        if (!ran) {
            can = canBefore = wanted ? 1 : 0;
        }
        if (can == 1) {
            used = !rounds ? Mth.approach(used, 1, SINKING) : works ? Math.min(1, used + EMPTYING) : used;
            if (belt.now == 0 && belt.before == 0 && (!wanted || used == 1 && rounds)) {
                can += SLIDING;
            }
        } else if (can > 1) {
            can = can < 2 ? Math.min(2, can + SLIDING) : 0;
            if (can == 0) {
                canBefore = used = 0;
            }
        } else if (can > 0 || wanted) {
            can = Math.min(1, can + SLIDING);
        }
    }

    private void chain(ItemStack loading, ItemStack last, boolean finished, ItemStack next, int waiting) {
        if (held != null && (finished || loading.isEmpty())) {
            if (finished) {
                held.stack = last;
            }
            held = null;
        }
        if (!loading.isEmpty()) {
            if (held == null) {
                held = line.stream().filter(mag -> mag.at < 0).findFirst().orElse(null);
                if (held == null) {
                    line.add(held = new Mag(loading, ran ? inside() : 0));
                }
                start = run;
                way = -held.at;
                step = 0;
            }
            held.stack = loading;
        }
        runBefore = run;
        if (held != null && step == swap) {
            // Float: a run without end loses the pitch.
            run = runBefore = start = way = 0;
            line.forEach(mag -> mag.at = Math.round(mag.at));
        }
        if (held != null) {
            step = Math.min(step + 1, swap);
            float t = step / (float) swap;
            run = start + way * t * t * (3 - 2 * t);
        } else if (line.stream().anyMatch(mag -> mag.at >= 0 || waiting == 0)) {
            float most = waiting == 0 ? CLEARING : (float) line.stream().filter(mag -> mag.at < 0).mapToDouble(mag -> Math.max(0, -1 - mag.at)).min().orElse(CLEARING);
            run += Math.min(CLEARING, most);
        }
        for (Mag mag : line) {
            mag.before = mag.at;
            mag.at += run - runBefore;
        }
        line.removeIf(mag -> mag.at >= OUT);
        long coming = line.stream().filter(mag -> mag != held && mag.at < 0).count();
        while (coming > waiting && line.getLast() != held && line.getLast().at <= 1 - IN) {
            line.removeLast();
            coming--;
        }
        while (coming < waiting && !next.isEmpty()) {
            float at = line.isEmpty() ? inside() : Math.min(line.getLast().at - 1, inside());
            if (at < -IN - 1) {
                break;
            }
            line.add(new Mag(next, at));
            coming++;
        }
    }

    /** Carrier nearest the feeder's mouth that is out of sight. */
    private float inside() {
        float phase = run - Mth.floor(run);
        return phase + Mth.floor(-IN - phase);
    }

    public List<Mag> line() {
        return line;
    }

    /** Of the chain, 0..1 pitch. */
    public float phase(float partialTick) {
        return Mth.frac(Mth.lerp(partialTick, runBefore, run));
    }

    /** 0 in the feeder, 1 on the bench, 2 inside the machine. */
    public float can(float partialTick) {
        float at = Mth.lerp(partialTick, canBefore, can), whole = Mth.floor(at), t = at - whole;
        return whole + t * t * (3 - 2 * t);
    }

    public float canLeft() {
        return 1 - used;
    }

    public ItemStack box() {
        return box;
    }

    /** Finished box on its way out. */
    public ItemStack gone() {
        return boxOut.before < 1 ? gone : ItemStack.EMPTY;
    }

    public float boxIn(float partialTick) {
        return boxIn.at(partialTick);
    }

    public float boxOut(float partialTick) {
        return boxOut.at(partialTick);
    }
}
